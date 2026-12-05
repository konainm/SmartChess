package com.example.stockfishchess.game

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import kotlin.math.abs

/**
 * Strict FEN validator shared across PGN import, custom board setup, saved games,
 * and native Stockfish calls so malformed or illegal positions are safely rejected
 * before reaching chesslib or JNI.
 */
object FenValidator {
    private const val MAX_FEN_LENGTH = 128
    private const val VALID_PIECES = "PNBRQKpnbrqk"
    private const val VALID_CASTLING = "KQkq"

    /**
     * Fast zero-Board structural check used on hot internal paths (e.g. Stockfish JNI calls)
     * where Stockfish's own C++ `Position::set` also validates move/attack legality.
     */
    fun validateStructure(fen: String): String? {
        if (fen.isEmpty() || fen.length > MAX_FEN_LENGTH) {
            return "FEN length is invalid."
        }
        if (fen.any { it.code !in 0x20..0x7E }) {
            return "FEN contains invalid characters."
        }

        val parts = fen.split(' ')
        if (parts.size != 6) {
            return "FEN must have 6 space-separated fields."
        }

        val placement = parts[0]
        val activeColor = parts[1]
        val castling = parts[2]
        val enPassant = parts[3]
        val halfMove = parts[4].toIntOrNull()
        val fullMove = parts[5].toIntOrNull()

        if (activeColor != "w" && activeColor != "b") {
            return "FEN has an invalid side to move."
        }
        if (castling != "-") {
            if (castling.isEmpty() || castling.length > 4) return "FEN has invalid castling rights."
            val seen = mutableSetOf<Char>()
            for (ch in castling) {
                if (ch !in VALID_CASTLING || !seen.add(ch)) {
                    return "FEN has invalid castling rights."
                }
            }
        }
        if (enPassant != "-") {
            if (enPassant.length != 2 || enPassant[0] !in 'a'..'h' || (enPassant[1] != '3' && enPassant[1] != '6')) {
                return "FEN has an invalid en passant square."
            }
        }
        if (halfMove == null || halfMove !in 0..500) {
            return "FEN has an invalid half-move clock."
        }
        if (fullMove == null || fullMove !in 0..10_000) {
            return "FEN has an invalid full-move number."
        }

        val ranks = placement.split('/')
        if (ranks.size != 8) {
            return "FEN board must have 8 ranks."
        }

        var whiteKings = 0
        var blackKings = 0
        var wkFile = -1
        var wkRank = -1
        var bkFile = -1
        var bkRank = -1
        var whitePawns = 0
        var blackPawns = 0
        var whitePieces = 0
        var blackPieces = 0

        for ((rankIdx, rankStr) in ranks.withIndex()) {
            var file = 0
            for (ch in rankStr) {
                if (ch in '1'..'8') {
                    file += (ch - '0')
                } else if (ch in VALID_PIECES) {
                    if ((ch == 'P' || ch == 'p') && (rankIdx == 0 || rankIdx == 7)) {
                        return "Pawns cannot be placed on the 1st or 8th rank."
                    }
                    when (ch) {
                        'K' -> {
                            whiteKings++
                            wkFile = file
                            wkRank = rankIdx
                            whitePieces++
                        }
                        'k' -> {
                            blackKings++
                            bkFile = file
                            bkRank = rankIdx
                            blackPieces++
                        }
                        'P' -> {
                            whitePawns++
                            whitePieces++
                        }
                        'p' -> {
                            blackPawns++
                            blackPieces++
                        }
                        in "NBRQ" -> whitePieces++
                        in "nbrq" -> blackPieces++
                    }
                    file++
                } else {
                    return "FEN contains an unknown piece symbol."
                }
                if (file > 8) {
                    return "FEN rank exceeds 8 files."
                }
            }
            if (file != 8) {
                return "Each FEN rank must contain exactly 8 squares."
            }
        }

        if (whiteKings != 1 || blackKings != 1) {
            return "Both sides must have exactly one King on the board."
        }
        if (abs(wkFile - bkFile) <= 1 && abs(wkRank - bkRank) <= 1) {
            return "White and Black Kings cannot be adjacent."
        }
        if (whitePawns > 8 || blackPawns > 8) {
            return "A side cannot have more than 8 pawns."
        }
        if (whitePieces > 16 || blackPieces > 16) {
            return "A side cannot have more than 16 pieces."
        }
        return null
    }

    /**
     * Returns `null` if [fen] is structurally valid and represents a legal chess position,
     * or a user-facing error message explaining why it was rejected.
     */
    fun validate(fen: String): String? {
        validateStructure(fen)?.let { return it }

        val board = runCatching {
            Board().apply { loadFromFen(fen) }
        }.getOrNull() ?: return "FEN position could not be parsed."

        val opponentSide = if (board.sideToMove == Side.WHITE) Side.BLACK else Side.WHITE
        val opponentKingSq = board.getKingSquare(opponentSide)
        if (opponentKingSq == Square.NONE || board.isSquareAttackedBy(listOf(opponentKingSq), board.sideToMove)) {
            return "The side not to move cannot already be in check."
        }

        return null
    }

    fun isStructurallyValid(fen: String): Boolean = validateStructure(fen) == null

    fun isValid(fen: String): Boolean = validate(fen) == null
}
