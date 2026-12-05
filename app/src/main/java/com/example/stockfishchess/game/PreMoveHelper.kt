package com.example.stockfishchess.game

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.CastleRight
import com.github.bhlangonijr.chesslib.File
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Rank
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator

/**
 * Generates candidate pre-move destination squares for a friendly piece while waiting
 * on the opponent's turn (in 1P vs Engine and 2P Nearby modes).
 *
 * Follows standard chess pre-move rules (like Chess.com / Lichess):
 * - Sliding pieces can target any square on their rays (opponent may vacate or capture blockers).
 * - Pawns can target forward push squares and forward diagonal capture squares (for recaptures).
 * - Kings can target adjacent squares and castling squares when castling rights remain.
 * - Full strict FIDE legality is verified when the opponent's move arrives; illegal pre-moves
 *   are silently cancelled.
 */
object PreMoveHelper {
    private val KNIGHT_OFFSETS = arrayOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )
    private val KING_OFFSETS = arrayOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1, 0 to 1,
        1 to -1, 1 to 0, 1 to 1
    )
    private val ORTHOGONAL_DIRS = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private val DIAGONAL_DIRS = arrayOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)

    fun getPreMoveTargets(board: Board, from: Square, side: Side): Set<Square> {
        if (from == Square.NONE) return emptySet()
        val piece = board.getPiece(from)
        if (piece == Piece.NONE || piece.pieceSide != side) return emptySet()

        val f = from.file.ordinal
        val r = from.rank.ordinal
        val targets = mutableSetOf<Square>()

        when (piece.pieceType) {
            PieceType.PAWN -> {
                val dir = if (side == Side.WHITE) 1 else -1
                val startRank = if (side == Side.WHITE) 1 else 6
                squareAt(f, r + dir)?.let { targets.add(it) }
                if (r == startRank) {
                    squareAt(f, r + 2 * dir)?.let { targets.add(it) }
                }
                squareAt(f - 1, r + dir)?.let { targets.add(it) }
                squareAt(f + 1, r + dir)?.let { targets.add(it) }
            }

            PieceType.KNIGHT -> {
                for ((df, dr) in KNIGHT_OFFSETS) {
                    squareAt(f + df, r + dr)?.let { targets.add(it) }
                }
            }

            PieceType.BISHOP -> addRays(f, r, DIAGONAL_DIRS, targets)

            PieceType.ROOK -> addRays(f, r, ORTHOGONAL_DIRS, targets)

            PieceType.QUEEN -> {
                addRays(f, r, ORTHOGONAL_DIRS, targets)
                addRays(f, r, DIAGONAL_DIRS, targets)
            }

            PieceType.KING -> {
                for ((df, dr) in KING_OFFSETS) {
                    squareAt(f + df, r + dr)?.let { targets.add(it) }
                }
                val right = board.getCastleRight(side)
                if (side == Side.WHITE && from == Square.E1) {
                    if (right == CastleRight.KING_SIDE || right == CastleRight.KING_AND_QUEEN_SIDE) {
                        targets.add(Square.G1)
                    }
                    if (right == CastleRight.QUEEN_SIDE || right == CastleRight.KING_AND_QUEEN_SIDE) {
                        targets.add(Square.C1)
                    }
                } else if (side == Side.BLACK && from == Square.E8) {
                    if (right == CastleRight.KING_SIDE || right == CastleRight.KING_AND_QUEEN_SIDE) {
                        targets.add(Square.G8)
                    }
                    if (right == CastleRight.QUEEN_SIDE || right == CastleRight.KING_AND_QUEEN_SIDE) {
                        targets.add(Square.C8)
                    }
                }
            }

            PieceType.NONE -> Unit
        }

        return targets
    }

    /**
     * Pre-Move is only applicable in Play vs Engine and 2P Nearby modes
     * (never Pass & Play, regardless of user settings).
     */
    fun isModeEligible(mode: GameMode): Boolean =
        mode == GameMode.ONE_PLAYER || mode == GameMode.NEARBY_TWO_PLAYER

    fun buildPreMove(board: Board, from: Square, to: Square, side: Side): Move {
        val piece = board.getPiece(from)
        val isPromotion = (piece == Piece.WHITE_PAWN && to.rank == Rank.RANK_8) ||
            (piece == Piece.BLACK_PAWN && to.rank == Rank.RANK_1)
        return if (isPromotion) {
            Move(from, to, if (side == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN)
        } else {
            Move(from, to)
        }
    }

    /**
     * Resolves a queued [pending] pre-move against the current [board] when it becomes
     * [playerSide]'s turn. Returns the matching legal [Move], or `null` if the pre-move
     * is now illegal (e.g. opponent delivered check, captured the piece, or blocked the path).
     */
    fun resolveLegalPreMove(board: Board, pending: Move, playerSide: Side): Move? {
        if (board.sideToMove != playerSide) return null
        val legalMoves = runCatching { MoveGenerator.generateLegalMoves(board) }
            .getOrDefault(emptyList())
        return legalMoves.firstOrNull { candidate ->
            candidate.from == pending.from &&
                candidate.to == pending.to &&
                (pending.promotion == Piece.NONE || candidate.promotion == pending.promotion)
        } ?: legalMoves.firstOrNull { candidate ->
            candidate.from == pending.from &&
                candidate.to == pending.to &&
                candidate.promotion == if (playerSide == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
        }
    }

    private fun addRays(
        fileIdx: Int,
        rankIdx: Int,
        dirs: Array<Pair<Int, Int>>,
        out: MutableSet<Square>
    ) {
        for ((df, dr) in dirs) {
            var f = fileIdx + df
            var r = rankIdx + dr
            while (f in 0..7 && r in 0..7) {
                squareAt(f, r)?.let { out.add(it) }
                f += df
                r += dr
            }
        }
    }

    private fun squareAt(fileIdx: Int, rankIdx: Int): Square? {
        if (fileIdx !in 0..7 || rankIdx !in 0..7) return null
        return Square.encode(Rank.entries[rankIdx], File.entries[fileIdx])
    }
}
