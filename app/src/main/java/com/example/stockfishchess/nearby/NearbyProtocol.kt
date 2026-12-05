package com.example.stockfishchess.nearby

import com.example.stockfishchess.utils.PipeCodec
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import java.nio.charset.StandardCharsets

sealed interface NearbyMessage {
    data class StartGame(
        val timeMinutes: Int,
        val guestColor: Side,
        val hostName: String,
        val allowHints: Boolean = false,
        val timeIncrementSeconds: Int = 0
    ) : NearbyMessage

    data class MoveMade(
        val uci: String,
        val moveNumber: Int,
        val whiteTimeMs: Long,
        val blackTimeMs: Long
    ) : NearbyMessage

    data object Resign : NearbyMessage
    data object OfferDraw : NearbyMessage
    data object AcceptDraw : NearbyMessage
    data object DeclineDraw : NearbyMessage
    data object RequestRematch : NearbyMessage
    data class AcceptRematch(
        val guestColor: Side,
        val timeMinutes: Int,
        val allowHints: Boolean = false,
        val timeIncrementSeconds: Int = 0
    ) : NearbyMessage
    data object DeclineRematch : NearbyMessage
    data object Leave : NearbyMessage
}

object NearbyProtocol {
    private const val PROTOCOL_VERSION = "V1"
    const val MAX_PAYLOAD_BYTES = 1024
    const val MAX_DISPLAY_NAME_LENGTH = 24
    const val MAX_TIME_MINUTES = 180
    const val MAX_INCREMENT_SECONDS = 180
    private const val MAX_TIME_MS = (MAX_TIME_MINUTES.toLong() + 180L) * 60_000L

    fun sanitizePeerName(raw: String, fallback: String = "Opponent"): String =
        PipeCodec.sanitizeLabel(raw, MAX_DISPLAY_NAME_LENGTH, fallback)

    fun encode(message: NearbyMessage): ByteArray {
        val raw = when (message) {
            is NearbyMessage.StartGame -> listOf(
                PROTOCOL_VERSION,
                "START",
                message.timeMinutes.coerceIn(0, MAX_TIME_MINUTES).toString(),
                message.guestColor.name,
                PipeCodec.escape(sanitizePeerName(message.hostName, "Host")),
                if (message.allowHints) "1" else "0",
                message.timeIncrementSeconds.coerceIn(0, MAX_INCREMENT_SECONDS).toString()
            ).joinToString("|")

            is NearbyMessage.MoveMade -> listOf(
                PROTOCOL_VERSION,
                "MOVE",
                message.uci.lowercase(),
                message.moveNumber.toString(),
                message.whiteTimeMs.coerceIn(0L, MAX_TIME_MS).toString(),
                message.blackTimeMs.coerceIn(0L, MAX_TIME_MS).toString()
            ).joinToString("|")

            NearbyMessage.Resign -> "$PROTOCOL_VERSION|RESIGN"
            NearbyMessage.OfferDraw -> "$PROTOCOL_VERSION|OFFER_DRAW"
            NearbyMessage.AcceptDraw -> "$PROTOCOL_VERSION|ACCEPT_DRAW"
            NearbyMessage.DeclineDraw -> "$PROTOCOL_VERSION|DECLINE_DRAW"
            NearbyMessage.RequestRematch -> "$PROTOCOL_VERSION|REQUEST_REMATCH"
            is NearbyMessage.AcceptRematch -> listOf(
                PROTOCOL_VERSION,
                "ACCEPT_REMATCH",
                message.guestColor.name,
                message.timeMinutes.coerceIn(0, MAX_TIME_MINUTES).toString(),
                if (message.allowHints) "1" else "0",
                message.timeIncrementSeconds.coerceIn(0, MAX_INCREMENT_SECONDS).toString()
            ).joinToString("|")
            NearbyMessage.DeclineRematch -> "$PROTOCOL_VERSION|DECLINE_REMATCH"
            NearbyMessage.Leave -> "$PROTOCOL_VERSION|LEAVE"
        }
        return raw.toByteArray(StandardCharsets.UTF_8)
    }

    fun decode(bytes: ByteArray): NearbyMessage? {
        if (bytes.isEmpty() || bytes.size > MAX_PAYLOAD_BYTES) return null
        val raw = String(bytes, StandardCharsets.UTF_8).trim()
        if (raw.isEmpty()) return null
        val parts = PipeCodec.splitEscaped(raw)
        if (parts.size < 2 || parts[0] != PROTOCOL_VERSION) return null

        return when (parts[1]) {
            "START" -> {
                if (parts.size < 5) return null
                val timeMinutes = parts[2].toIntOrNull()?.coerceIn(0, MAX_TIME_MINUTES) ?: return null
                val guestColor = parseSide(parts[3]) ?: return null
                val hostName = sanitizePeerName(PipeCodec.unescape(parts[4]), "Opponent")
                val allowHints = parts.getOrNull(5) == "1"
                val incrementSeconds = (parts.getOrNull(6)?.toIntOrNull() ?: 0).coerceIn(0, MAX_INCREMENT_SECONDS)
                NearbyMessage.StartGame(timeMinutes, guestColor, hostName, allowHints, incrementSeconds)
            }

            "MOVE" -> {
                if (parts.size < 6) return null
                val uci = parts[2].lowercase()
                if (uci.length !in 4..5) return null
                val moveNumber = parts[3].toIntOrNull()?.takeIf { it in 1..2000 } ?: return null
                val whiteTimeMs = parts[4].toLongOrNull()?.coerceIn(0L, MAX_TIME_MS) ?: return null
                val blackTimeMs = parts[5].toLongOrNull()?.coerceIn(0L, MAX_TIME_MS) ?: return null
                NearbyMessage.MoveMade(uci, moveNumber, whiteTimeMs, blackTimeMs)
            }

            "RESIGN" -> NearbyMessage.Resign
            "OFFER_DRAW" -> NearbyMessage.OfferDraw
            "ACCEPT_DRAW" -> NearbyMessage.AcceptDraw
            "DECLINE_DRAW" -> NearbyMessage.DeclineDraw
            "REQUEST_REMATCH" -> NearbyMessage.RequestRematch
            "ACCEPT_REMATCH" -> {
                if (parts.size < 4) return null
                val guestColor = parseSide(parts[2]) ?: return null
                val timeMinutes = parts[3].toIntOrNull()?.coerceIn(0, MAX_TIME_MINUTES) ?: return null
                val allowHints = parts.getOrNull(4) == "1"
                val incrementSeconds = (parts.getOrNull(5)?.toIntOrNull() ?: 0).coerceIn(0, MAX_INCREMENT_SECONDS)
                NearbyMessage.AcceptRematch(guestColor, timeMinutes, allowHints, incrementSeconds)
            }
            "DECLINE_REMATCH" -> NearbyMessage.DeclineRematch
            "LEAVE" -> NearbyMessage.Leave
            else -> null
        }
    }

    fun parseUciMove(uci: String, side: Side): Move? {
        if (uci.length !in 4..5) return null
        val fromSq = runCatching { Square.valueOf(uci.substring(0, 2).uppercase()) }.getOrNull() ?: return null
        val toSq = runCatching { Square.valueOf(uci.substring(2, 4).uppercase()) }.getOrNull() ?: return null
        if (uci.length == 5) {
            val promo = when (uci[4].lowercaseChar()) {
                'q' -> if (side == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
                'r' -> if (side == Side.WHITE) Piece.WHITE_ROOK else Piece.BLACK_ROOK
                'b' -> if (side == Side.WHITE) Piece.WHITE_BISHOP else Piece.BLACK_BISHOP
                'n' -> if (side == Side.WHITE) Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
                else -> return null
            }
            return Move(fromSq, toSq, promo)
        }
        return Move(fromSq, toSq)
    }

    fun toUci(move: Move): String = move.toString().lowercase()

    private fun parseSide(value: String): Side? = when (value.uppercase()) {
        "WHITE" -> Side.WHITE
        "BLACK" -> Side.BLACK
        else -> null
    }
}
