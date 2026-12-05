package com.example.stockfishchess.game

import androidx.compose.runtime.Immutable
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square

@Immutable
data class CapturedMaterialState(
    val capturedByWhite: List<Piece>,
    val capturedByBlack: List<Piece>,
    val whiteAdvantage: Int,
    val blackAdvantage: Int
)

object MaterialTracker {
    fun pieceValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 1
        PieceType.KNIGHT -> 3
        PieceType.BISHOP -> 3
        PieceType.ROOK -> 5
        PieceType.QUEEN -> 9
        else -> 0
    }

    private fun sortOrder(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 0
        PieceType.KNIGHT -> 1
        PieceType.BISHOP -> 2
        PieceType.ROOK -> 3
        PieceType.QUEEN -> 4
        else -> 5
    }

    /**
     * Computes captured opponent pieces up to [viewIndex] (sorted P -> N -> B -> R -> Q)
     * and the net material advantage on [displayedBoard] for each side.
     */
    fun compute(
        displayedBoard: Board,
        moveRecords: List<MoveRecord>,
        viewIndex: Int
    ): CapturedMaterialState {
        val capturedByWhite = mutableListOf<Piece>()
        val capturedByBlack = mutableListOf<Piece>()

        val safeLimit = viewIndex.coerceIn(0, moveRecords.size)
        for (i in 0 until safeLimit) {
            val captured = moveRecords[i].capturedPiece
            if (captured != Piece.NONE && captured.pieceType != PieceType.KING) {
                if (captured.pieceSide == Side.BLACK) {
                    capturedByWhite.add(captured)
                } else if (captured.pieceSide == Side.WHITE) {
                    capturedByBlack.add(captured)
                }
            }
        }

        capturedByWhite.sortBy { sortOrder(it.pieceType) }
        capturedByBlack.sortBy { sortOrder(it.pieceType) }

        var whiteMaterial = 0
        var blackMaterial = 0
        for (sq in Square.entries) {
            if (sq == Square.NONE) continue
            val piece = displayedBoard.getPiece(sq)
            if (piece == Piece.NONE) continue
            val value = pieceValue(piece.pieceType)
            if (value > 0) {
                if (piece.pieceSide == Side.WHITE) {
                    whiteMaterial += value
                } else {
                    blackMaterial += value
                }
            }
        }

        return CapturedMaterialState(
            capturedByWhite = capturedByWhite,
            capturedByBlack = capturedByBlack,
            whiteAdvantage = (whiteMaterial - blackMaterial).coerceAtLeast(0),
            blackAdvantage = (blackMaterial - whiteMaterial).coerceAtLeast(0)
        )
    }
}
