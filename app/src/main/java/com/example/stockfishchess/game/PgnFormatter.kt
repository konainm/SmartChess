package com.example.stockfishchess.game

import androidx.compose.runtime.Immutable
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Immutable
data class MoveRecord(
    val move: Move,
    val piece: Piece,
    val san: String,
    val isCapture: Boolean,
    val capturedPiece: Piece = Piece.NONE,
    val isCheck: Boolean = false,
    val isCheckmate: Boolean = false
) {
    val isPromotion: Boolean
        get() = move.promotion != Piece.NONE || san.contains('=')
}

object PgnFormatter {
    fun startsWithBlack(initialFen: String?): Boolean {
        val fen = initialFen?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return fen.split(" ").getOrNull(1) == "b"
    }

    /**
     * Converts a half-move (ply) count to standard full-move numbering where 1 full move
     * represents a move by White and Black's reply:
     * - White starts: 0 -> 0, 1 -> 1, 2 -> 1, 3 -> 2, 4 -> 2, ...
     * - Black starts: 0 -> 0, 1 -> 1, 2 -> 2, 3 -> 2, 4 -> 3, ...
     */
    fun fullMoveCount(plyCount: Int, initialFen: String? = null): Int {
        if (plyCount <= 0) return 0
        return if (startsWithBlack(initialFen)) {
            (plyCount / 2) + 1
        } else {
            (plyCount + 1) / 2
        }
    }

    fun formatMoveCount(plyCount: Int, initialFen: String? = null): String {
        val count = fullMoveCount(plyCount, initialFen)
        return if (count == 1) "1 move" else "$count moves"
    }

    fun formatMove(
        boardBeforeMove: Board,
        move: Move,
        legalMovesBeforeMove: List<Move>,
        boardAfterMove: Board
    ): MoveRecord {
        val movingPiece = boardBeforeMove.getPiece(move.from)
        val fromCoord = move.from.name.lowercase()
        val toCoord = move.to.name.lowercase()

        val targetPiece = boardBeforeMove.getPiece(move.to)
        val isEnPassant = movingPiece.pieceType == PieceType.PAWN &&
            move.from.file != move.to.file &&
            targetPiece == Piece.NONE
        val isCapture = targetPiece != Piece.NONE || isEnPassant
        val capturedPiece = when {
            targetPiece != Piece.NONE -> targetPiece
            isEnPassant -> if (movingPiece.pieceSide == Side.WHITE) Piece.BLACK_PAWN else Piece.WHITE_PAWN
            else -> Piece.NONE
        }

        val isCastling = movingPiece.pieceType == PieceType.KING &&
            abs(move.from.file.ordinal - move.to.file.ordinal) == 2

        val baseSan = buildString {
            if (isCastling) {
                if (move.to.file.ordinal > move.from.file.ordinal) {
                    append("O-O")
                } else {
                    append("O-O-O")
                }
            } else if (movingPiece.pieceType == PieceType.PAWN) {
                if (isCapture) {
                    append(fromCoord[0])
                    append('x')
                }
                append(toCoord)
            } else {
                append(pieceLetter(movingPiece.pieceType))

                val ambiguousPeers = legalMovesBeforeMove.filter { other ->
                    other.from != move.from &&
                        other.to == move.to &&
                        boardBeforeMove.getPiece(other.from) == movingPiece
                }
                if (ambiguousPeers.isNotEmpty()) {
                    val sameFileExists = ambiguousPeers.any { it.from.file == move.from.file }
                    val sameRankExists = ambiguousPeers.any { it.from.rank == move.from.rank }
                    when {
                        !sameFileExists -> append(fromCoord[0])
                        !sameRankExists -> append(fromCoord[1])
                        else -> append(fromCoord)
                    }
                }

                if (isCapture) {
                    append('x')
                }
                append(toCoord)
            }

            if (move.promotion != Piece.NONE) {
                append('=')
                append(pieceLetter(move.promotion.pieceType))
            }
        }

        val isCheckmate = boardAfterMove.isMated
        val isCheck = !isCheckmate &&
            boardAfterMove.getKingSquare(boardAfterMove.sideToMove) != Square.NONE &&
            boardAfterMove.isKingAttacked

        val finalSan = when {
            isCheckmate -> "$baseSan#"
            isCheck -> "$baseSan+"
            else -> baseSan
        }

        return MoveRecord(
            move = move,
            piece = movingPiece,
            san = finalSan,
            isCapture = isCapture,
            capturedPiece = capturedPiece,
            isCheck = isCheck,
            isCheckmate = isCheckmate
        )
    }

    private fun pieceLetter(type: PieceType?): String = when (type) {
        PieceType.KING -> "K"
        PieceType.QUEEN -> "Q"
        PieceType.ROOK -> "R"
        PieceType.BISHOP -> "B"
        PieceType.KNIGHT -> "N"
        else -> ""
    }

    fun buildStandardPgn(
        records: List<MoveRecord>,
        whiteName: String,
        blackName: String,
        resultTag: String,
        eventName: String = "SmartChess Game",
        siteName: String = "SmartChess",
        dateMs: Long = System.currentTimeMillis(),
        initialFen: String? = null
    ): String {
        val dateStr = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date(dateMs))
        val normalizedInitialFen = initialFen?.trim()?.takeIf { it.isNotEmpty() }
        val isCustomStart = normalizedInitialFen != null &&
            normalizedInitialFen != Constants.startStandardFENPosition

        val sb = StringBuilder()
        sb.append("[Event \"").append(escapeTag(eventName)).append("\"]\n")
        sb.append("[Site \"").append(escapeTag(siteName)).append("\"]\n")
        sb.append("[Date \"").append(dateStr).append("\"]\n")
        sb.append("[Round \"-\"]\n")
        sb.append("[White \"").append(escapeTag(whiteName.ifBlank { "White" })).append("\"]\n")
        sb.append("[Black \"").append(escapeTag(blackName.ifBlank { "Black" })).append("\"]\n")
        sb.append("[Result \"").append(resultTag).append("\"]\n")
        if (isCustomStart) {
            sb.append("[SetUp \"1\"]\n")
            sb.append("[FEN \"").append(escapeTag(normalizedInitialFen)).append("\"]\n")
        }
        sb.append("\n")

        val tokens = mutableListOf<String>()
        val startFenParts = (normalizedInitialFen ?: Constants.startStandardFENPosition).split(" ")
        var blackToMove = startFenParts.getOrNull(1) == "b"
        var fullMoveNumber = startFenParts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1

        records.forEachIndexed { idx, record ->
            if (!blackToMove) {
                tokens.add("$fullMoveNumber.")
                tokens.add(record.san)
                blackToMove = true
            } else {
                if (idx == 0) {
                    tokens.add("$fullMoveNumber...")
                }
                tokens.add(record.san)
                blackToMove = false
                fullMoveNumber++
            }
        }
        tokens.add(resultTag)

        // Wrap movetext cleanly at 80 characters per PGN specification
        var lineLength = 0
        tokens.forEach { token ->
            if (lineLength == 0) {
                sb.append(token)
                lineLength = token.length
            } else if (lineLength + 1 + token.length > 80) {
                sb.append('\n').append(token)
                lineLength = token.length
            } else {
                sb.append(' ').append(token)
                lineLength += 1 + token.length
            }
        }
        sb.append('\n')
        return sb.toString()
    }

    /**
     * Converts a sequence of UCI engine PV moves starting from [fen] into compact SAN text
     * with standard move numbering (e.g. `"21. Bxf7+ Kxf7 22. Qh5+"` or `"21... Nf6 22. d4"`).
     */
    fun formatUciLineToSan(
        fen: String,
        uciMoves: List<String>,
        maxPlies: Int = 8
    ): String {
        if (uciMoves.isEmpty()) return ""
        val board = Board()
        if (runCatching { board.loadFromFen(fen) }.isFailure) return ""

        val fenParts = fen.trim().split(" ")
        var blackToMove = fenParts.getOrNull(1) == "b"
        var fullMoveNumber = fenParts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1

        val sb = StringBuilder()
        val limit = maxPlies.coerceAtMost(uciMoves.size)
        for (i in 0 until limit) {
            val uci = uciMoves[i]
            val move = NearbyProtocol.parseUciMove(uci, board.sideToMove) ?: break
            val legal = runCatching { MoveGenerator.generateLegalMoves(board) }.getOrDefault(emptyList())
            if (move !in legal) break
            val before = board.clone()
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) break
            val san = formatMove(before, move, legal, board).san
            if (sb.isNotEmpty()) sb.append(' ')
            if (!blackToMove) {
                sb.append(fullMoveNumber).append(". ").append(san)
                blackToMove = true
            } else {
                if (i == 0) {
                    sb.append(fullMoveNumber).append("... ").append(san)
                } else {
                    sb.append(san)
                }
                blackToMove = false
                fullMoveNumber++
            }
        }
        return sb.toString()
    }

    private fun escapeTag(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ")
}
