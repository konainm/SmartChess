package com.example.stockfishchess.game

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.File
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Rank
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlin.math.abs
import kotlin.math.sign

/**
 * Strict FEN validator shared across PGN import, custom board setup, saved games,
 * and native Stockfish calls so malformed or illegal positions are safely rejected
 * before reaching chesslib or JNI.
 */
object FenValidator {
    private const val MAX_FEN_LENGTH = 128
    private const val VALID_PIECES = "PNBRQKpnbrqk"
    private const val VALID_CASTLING = "KQkq"

    private val KNIGHT_OFFSETS = arrayOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )
    private val ORTHOGONAL_DIRS = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private val DIAGONAL_DIRS = arrayOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)

    /**
     * Fast zero-Board structural check used on hot internal paths (e.g. Stockfish JNI calls)
     * where Stockfish's own C++ `Position::set` also validates move/attack legality.
     */
    fun validateStructure(fen: String): String? = validateStructureAll(fen).firstOrNull()

    /**
     * Collects all structural / piece-count / king-placement errors for [fen].
     */
    fun validateStructureAll(fen: String): List<String> {
        if (fen.isEmpty() || fen.length > MAX_FEN_LENGTH) {
            return listOf("FEN length is invalid.")
        }
        if (fen.any { it.code !in 0x20..0x7E }) {
            return listOf("FEN contains invalid characters.")
        }

        val parts = fen.split(' ')
        if (parts.size != 6) {
            return listOf("FEN must have 6 space-separated fields.")
        }

        val placement = parts[0]
        val activeColor = parts[1]
        val castling = parts[2]
        val enPassant = parts[3]
        val halfMove = parts[4].toIntOrNull()
        val fullMove = parts[5].toIntOrNull()

        if (activeColor != "w" && activeColor != "b") {
            return listOf("FEN has an invalid side to move.")
        }
        if (castling != "-") {
            if (castling.isEmpty() || castling.length > 4) return listOf("FEN has invalid castling rights.")
            val seen = mutableSetOf<Char>()
            for (ch in castling) {
                if (ch !in VALID_CASTLING || !seen.add(ch)) {
                    return listOf("FEN has invalid castling rights.")
                }
            }
        }
        if (enPassant != "-") {
            if (enPassant.length != 2 || enPassant[0] !in 'a'..'h' || (enPassant[1] != '3' && enPassant[1] != '6')) {
                return listOf("FEN has an invalid en passant square.")
            }
        }
        if (halfMove == null || halfMove !in 0..500) {
            return listOf("FEN has an invalid half-move clock.")
        }
        if (fullMove == null || fullMove !in 0..10_000) {
            return listOf("FEN has an invalid full-move number.")
        }

        val ranks = placement.split('/')
        if (ranks.size != 8) {
            return listOf("FEN board must have 8 ranks.")
        }

        val whiteKingCoords = mutableListOf<Pair<Int, Int>>()
        val blackKingCoords = mutableListOf<Pair<Int, Int>>()
        var hasPawnOnEdgeRank = false
        var whitePawns = 0
        var blackPawns = 0
        var whiteQueens = 0
        var blackQueens = 0
        var whiteRooks = 0
        var blackRooks = 0
        var whiteLightBishops = 0
        var whiteDarkBishops = 0
        var blackLightBishops = 0
        var blackDarkBishops = 0
        var whiteKnights = 0
        var blackKnights = 0
        var whitePieces = 0
        var blackPieces = 0

        for ((rankIdx, rankStr) in ranks.withIndex()) {
            var file = 0
            for (ch in rankStr) {
                if (ch in '1'..'8') {
                    file += (ch - '0')
                } else if (ch in VALID_PIECES) {
                    if ((ch == 'P' || ch == 'p') && (rankIdx == 0 || rankIdx == 7)) {
                        hasPawnOnEdgeRank = true
                    }
                    val isLightSquare = (rankIdx + file) % 2 == 0
                    when (ch) {
                        'K' -> {
                            whiteKingCoords.add(file to rankIdx)
                            whitePieces++
                        }
                        'k' -> {
                            blackKingCoords.add(file to rankIdx)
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
                        'Q' -> {
                            whiteQueens++
                            whitePieces++
                        }
                        'q' -> {
                            blackQueens++
                            blackPieces++
                        }
                        'R' -> {
                            whiteRooks++
                            whitePieces++
                        }
                        'r' -> {
                            blackRooks++
                            blackPieces++
                        }
                        'B' -> {
                            if (isLightSquare) whiteLightBishops++ else whiteDarkBishops++
                            whitePieces++
                        }
                        'b' -> {
                            if (isLightSquare) blackLightBishops++ else blackDarkBishops++
                            blackPieces++
                        }
                        'N' -> {
                            whiteKnights++
                            whitePieces++
                        }
                        'n' -> {
                            blackKnights++
                            blackPieces++
                        }
                    }
                    file++
                } else {
                    return listOf("FEN contains an unknown piece symbol.")
                }
                if (file > 8) {
                    return listOf("FEN rank exceeds 8 files.")
                }
            }
            if (file != 8) {
                return listOf("Each FEN rank must contain exactly 8 squares.")
            }
        }

        val errors = mutableListOf<String>()

        when {
            whiteKingCoords.isEmpty() -> errors.add("Add a White King to the board.")
            whiteKingCoords.size > 1 -> errors.add("Only one White King is allowed on the board (currently ${whiteKingCoords.size}).")
        }
        when {
            blackKingCoords.isEmpty() -> errors.add("Add a Black King to the board.")
            blackKingCoords.size > 1 -> errors.add("Only one Black King is allowed on the board (currently ${blackKingCoords.size}).")
        }

        val hasAdjacentKings = whiteKingCoords.any { (wf, wr) ->
            blackKingCoords.any { (bf, br) -> abs(wf - bf) <= 1 && abs(wr - br) <= 1 }
        }
        if (hasAdjacentKings) {
            errors.add("White and Black Kings cannot be placed adjacent to each other.")
        }

        if (hasPawnOnEdgeRank) {
            errors.add("Pawns cannot be placed on the 1st or 8th rank.")
        }
        if (whitePawns > 8) {
            errors.add("White cannot have more than 8 pawns (currently $whitePawns).")
        }
        if (blackPawns > 8) {
            errors.add("Black cannot have more than 8 pawns (currently $blackPawns).")
        }
        if (whitePieces > 16) {
            errors.add("White cannot have more than 16 pieces (currently $whitePieces).")
        }
        if (blackPieces > 16) {
            errors.add("Black cannot have more than 16 pieces (currently $blackPieces).")
        }

        if (whitePawns <= 8) {
            val whitePromotionsNeeded = (whiteQueens - 1).coerceAtLeast(0) +
                (whiteRooks - 2).coerceAtLeast(0) +
                (whiteLightBishops - 1).coerceAtLeast(0) +
                (whiteDarkBishops - 1).coerceAtLeast(0) +
                (whiteKnights - 2).coerceAtLeast(0)
            if (whitePromotionsNeeded > 8 - whitePawns) {
                errors.add("White has too many promoted pieces for the number of pawns remaining on the board.")
            }
        }

        if (blackPawns <= 8) {
            val blackPromotionsNeeded = (blackQueens - 1).coerceAtLeast(0) +
                (blackRooks - 2).coerceAtLeast(0) +
                (blackLightBishops - 1).coerceAtLeast(0) +
                (blackDarkBishops - 1).coerceAtLeast(0) +
                (blackKnights - 2).coerceAtLeast(0)
            if (blackPromotionsNeeded > 8 - blackPawns) {
                errors.add("Black has too many promoted pieces for the number of pawns remaining on the board.")
            }
        }

        return errors
    }

    /**
     * Returns `null` if [fen] is structurally valid and represents a legal chess position
     * (including terminal positions such as checkmate/stalemate for PGN replay),
     * or a user-facing error message explaining why it was rejected.
     */
    fun validate(fen: String): String? {
        validateStructure(fen)?.let { return it }

        val board = runCatching {
            Board().apply { loadFromFen(fen) }
        }.getOrNull() ?: return "FEN position could not be parsed."

        return validateBoardLegalityAll(board).firstOrNull()
    }

    /**
     * Strict validation for starting a playable game from a Custom Board setup.
     * Rejects all illegal positions plus positions where the game is already over
     * (checkmate, stalemate, insufficient material, or zero legal moves).
     */
    fun validatePlayableStartPosition(fen: String): String? =
        validatePlayableStartPositionAll(fen).firstOrNull()

    /**
     * Collects ALL illegalities and unplayable-position errors for a Custom Board setup
     * so every issue can be listed together in the error dialog when the user taps Start.
     */
    fun validatePlayableStartPositionAll(fen: String): List<String> {
        val errors = validateStructureAll(fen).toMutableList()
        val parts = fen.split(' ')
        if (parts.size != 6) return errors

        val placement = parts[0]
        val activeSide = when (parts[1]) {
            "w" -> Side.WHITE
            "b" -> Side.BLACK
            else -> return errors
        }

        // Only evaluate king-attack geometry when both sides have exactly one king
        val whiteKingCount = placement.count { it == 'K' }
        val blackKingCount = placement.count { it == 'k' }
        if (whiteKingCount != 1 || blackKingCount != 1) {
            return errors
        }

        val board = buildBoardFromPlacement(placement, activeSide) ?: return errors
        val legalityErrors = validateBoardLegalityAll(board)
        errors.addAll(legalityErrors)

        // Checkmate / stalemate / insufficient material are only meaningful once structural
        // and check-legality errors are absent.
        if (errors.isEmpty()) {
            val activeName = if (activeSide == Side.WHITE) "White" else "Black"
            if (board.isMated) {
                errors.add("$activeName is already in checkmate. Adjust the position so the game can be played.")
            } else if (board.isStaleMate) {
                errors.add("$activeName is already in stalemate with no legal moves. Adjust the position before starting.")
            } else if (board.isInsufficientMaterial || board.isDraw) {
                errors.add("This position is already a draw due to insufficient material. Add more pieces to play.")
            } else {
                val legalMoves = runCatching { MoveGenerator.generateLegalMoves(board) }.getOrDefault(emptyList())
                if (legalMoves.isEmpty()) {
                    errors.add("$activeName has no legal moves in this position. Adjust the board before starting.")
                }
            }
        }

        return errors
    }

    private fun buildBoardFromPlacement(placement: String, sideToMove: Side): Board? {
        val active = if (sideToMove == Side.WHITE) "w" else "b"
        val loaded = runCatching {
            Board().apply { loadFromFen("$placement $active - - 0 1") }
        }.getOrNull()
        if (loaded != null) return loaded

        // Fallback manual placement if chesslib's FEN loader rejects a pawn on rank 1/8
        val ranks = placement.split('/')
        if (ranks.size != 8) return null
        val board = Board().apply { clear() }
        board.sideToMove = sideToMove
        for ((rankIdx, rankStr) in ranks.withIndex()) {
            val boardRank = 7 - rankIdx
            var file = 0
            for (ch in rankStr) {
                if (ch in '1'..'8') {
                    file += (ch - '0')
                } else {
                    val piece = charToPiece(ch) ?: return null
                    val sq = squareAt(file, boardRank) ?: return null
                    board.setPiece(piece, sq)
                    file++
                }
            }
        }
        return board
    }

    private fun charToPiece(ch: Char): Piece? = when (ch) {
        'P' -> Piece.WHITE_PAWN
        'N' -> Piece.WHITE_KNIGHT
        'B' -> Piece.WHITE_BISHOP
        'R' -> Piece.WHITE_ROOK
        'Q' -> Piece.WHITE_QUEEN
        'K' -> Piece.WHITE_KING
        'p' -> Piece.BLACK_PAWN
        'n' -> Piece.BLACK_KNIGHT
        'b' -> Piece.BLACK_BISHOP
        'r' -> Piece.BLACK_ROOK
        'q' -> Piece.BLACK_QUEEN
        'k' -> Piece.BLACK_KING
        else -> null
    }

    private fun validateBoardLegalityAll(board: Board): List<String> {
        val errors = mutableListOf<String>()
        val activeSide = board.sideToMove
        val opponentSide = activeSide.flip()
        val activeName = if (activeSide == Side.WHITE) "White" else "Black"
        val opponentName = if (opponentSide == Side.WHITE) "White" else "Black"

        val opponentKingSq = board.getKingSquare(opponentSide)
        if (opponentKingSq != Square.NONE &&
            findKingAttackers(board, opponentKingSq, activeSide).isNotEmpty()
        ) {
            errors.add("$opponentName's King cannot already be in check when it is $activeName's turn to move.")
        }

        val activeKingSq = board.getKingSquare(activeSide)
        if (activeKingSq != Square.NONE) {
            val attackers = findKingAttackers(board, activeKingSq, opponentSide)
            if (attackers.size >= 3) {
                errors.add("$activeName's King cannot be in check from 3 or more pieces at the same time.")
            } else if (attackers.size == 2) {
                val (sq1, type1) = attackers[0]
                val (sq2, type2) = attackers[1]
                if (!isSlidingPiece(type1) && !isSlidingPiece(type2)) {
                    errors.add("Double check against $activeName's King requires at least one sliding piece (Queen, Rook, or Bishop).")
                } else if (type1 != PieceType.KNIGHT && type2 != PieceType.KNIGHT) {
                    val df1 = (sq1.file.ordinal - activeKingSq.file.ordinal).sign
                    val dr1 = (sq1.rank.ordinal - activeKingSq.rank.ordinal).sign
                    val df2 = (sq2.file.ordinal - activeKingSq.file.ordinal).sign
                    val dr2 = (sq2.rank.ordinal - activeKingSq.rank.ordinal).sign
                    if (df1 == -df2 && dr1 == -dr2) {
                        errors.add("$activeName's King cannot be simultaneously checked from opposite sides along the same line.")
                    }
                }
            }
        }

        return errors
    }

    private fun isSlidingPiece(type: PieceType): Boolean =
        type == PieceType.QUEEN || type == PieceType.ROOK || type == PieceType.BISHOP

    private fun squareAt(fileIdx: Int, rankIdx: Int): Square? {
        if (fileIdx !in 0..7 || rankIdx !in 0..7) return null
        return Square.encode(Rank.entries[rankIdx], File.entries[fileIdx])
    }

    private fun findKingAttackers(
        board: Board,
        kingSq: Square,
        attackerSide: Side
    ): List<Pair<Square, PieceType>> {
        val kf = kingSq.file.ordinal
        val kr = kingSq.rank.ordinal
        val attackers = mutableListOf<Pair<Square, PieceType>>()

        // 1. Enemy pawns attacking the king
        val pawnSourceRank = if (attackerSide == Side.WHITE) kr - 1 else kr + 1
        val enemyPawn = if (attackerSide == Side.WHITE) Piece.WHITE_PAWN else Piece.BLACK_PAWN
        for (df in intArrayOf(-1, 1)) {
            val sq = squareAt(kf + df, pawnSourceRank) ?: continue
            if (board.getPiece(sq) == enemyPawn) {
                attackers.add(sq to PieceType.PAWN)
            }
        }

        // 2. Enemy knights attacking the king
        val enemyKnight = if (attackerSide == Side.WHITE) Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
        for ((df, dr) in KNIGHT_OFFSETS) {
            val sq = squareAt(kf + df, kr + dr) ?: continue
            if (board.getPiece(sq) == enemyKnight) {
                attackers.add(sq to PieceType.KNIGHT)
            }
        }

        // 3. Orthogonal sliders (Rook / Queen)
        val enemyRook = if (attackerSide == Side.WHITE) Piece.WHITE_ROOK else Piece.BLACK_ROOK
        val enemyQueen = if (attackerSide == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
        for ((df, dr) in ORTHOGONAL_DIRS) {
            var f = kf + df
            var r = kr + dr
            while (f in 0..7 && r in 0..7) {
                val sq = squareAt(f, r) ?: break
                val piece = board.getPiece(sq)
                if (piece != Piece.NONE) {
                    if (piece == enemyRook || piece == enemyQueen) {
                        attackers.add(sq to piece.pieceType)
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        // 4. Diagonal sliders (Bishop / Queen)
        val enemyBishop = if (attackerSide == Side.WHITE) Piece.WHITE_BISHOP else Piece.BLACK_BISHOP
        for ((df, dr) in DIAGONAL_DIRS) {
            var f = kf + df
            var r = kr + dr
            while (f in 0..7 && r in 0..7) {
                val sq = squareAt(f, r) ?: break
                val piece = board.getPiece(sq)
                if (piece != Piece.NONE) {
                    if (piece == enemyBishop || piece == enemyQueen) {
                        attackers.add(sq to piece.pieceType)
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        return attackers
    }

    fun isStructurallyValid(fen: String): Boolean = validateStructure(fen) == null

    fun isValid(fen: String): Boolean = validate(fen) == null
}
