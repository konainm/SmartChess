package com.example.stockfishchess

import com.example.stockfishchess.game.PgnFormatter
import com.example.stockfishchess.utils.ChessSound
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessRulesTest {
    private fun isLegalMove(board: Board, move: Move): Boolean {
        return MoveGenerator.generateLegalMoves(board).contains(move)
    }

    @Test
    fun pawnCannotMoveToOtherColumnsWithoutCapture() {
        val board = Board()

        assertFalse(isLegalMove(board, Move(Square.E2, Square.D3)))
        assertFalse(isLegalMove(board, Move(Square.E2, Square.D4)))
        assertFalse(isLegalMove(board, Move(Square.E2, Square.F3)))
        assertFalse(isLegalMove(board, Move(Square.E2, Square.E5)))
        assertTrue(isLegalMove(board, Move(Square.E2, Square.E4)))
    }

    @Test
    fun piecesRespectChessMovementAndBlockingRules() {
        val board = Board()

        // Rook cannot jump over pawn
        assertFalse(isLegalMove(board, Move(Square.A1, Square.A3)))
        // Knight cannot move like a rook
        assertFalse(isLegalMove(board, Move(Square.B1, Square.B3)))
        // Knight can jump legally
        assertTrue(isLegalMove(board, Move(Square.B1, Square.C3)))
    }

    @Test
    fun pawnCanCaptureDiagonally() {
        val board = Board()

        assertTrue(isLegalMove(board, Move(Square.E2, Square.E4)))
        board.doMove(Move(Square.E2, Square.E4))
        assertTrue(isLegalMove(board, Move(Square.D7, Square.D5)))
        board.doMove(Move(Square.D7, Square.D5))
        assertTrue(isLegalMove(board, Move(Square.E4, Square.D5)))
    }

    @Test
    fun detectsKingInCheckAndKingSquare() {
        val board = Board()
        assertFalse(board.isKingAttacked)

        board.doMove(Move(Square.E2, Square.E4))
        board.doMove(Move(Square.E7, Square.E5))
        board.doMove(Move(Square.F1, Square.C4))
        board.doMove(Move(Square.B8, Square.C6))
        board.doMove(Move(Square.D1, Square.H5))
        board.doMove(Move(Square.G8, Square.F6))
        board.doMove(Move(Square.H5, Square.F7)) // Scholar's checkmate / check

        assertTrue(board.isKingAttacked)
        org.junit.Assert.assertEquals(Square.E8, board.getKingSquare(com.github.bhlangonijr.chesslib.Side.BLACK))
    }

    @Test
    fun customSetupRejectsAdjacentOrDuplicateKings() {
        val board = Board().apply { clear() }
        board.setPiece(com.github.bhlangonijr.chesslib.Piece.WHITE_KING, Square.E4)

        // Duplicate white king rejected
        org.junit.Assert.assertNotNull(
            com.example.stockfishchess.ui.screens.validateKingPlacement(
                board, com.github.bhlangonijr.chesslib.Piece.WHITE_KING, Square.A1
            )
        )

        // Adjacent black king rejected (orthogonally and diagonally)
        org.junit.Assert.assertNotNull(
            com.example.stockfishchess.ui.screens.validateKingPlacement(
                board, com.github.bhlangonijr.chesslib.Piece.BLACK_KING, Square.E5
            )
        )
        org.junit.Assert.assertNotNull(
            com.example.stockfishchess.ui.screens.validateKingPlacement(
                board, com.github.bhlangonijr.chesslib.Piece.BLACK_KING, Square.F5
            )
        )

        // Non-adjacent black king allowed
        org.junit.Assert.assertNull(
            com.example.stockfishchess.ui.screens.validateKingPlacement(
                board, com.github.bhlangonijr.chesslib.Piece.BLACK_KING, Square.E6
            )
        )
    }

    @Test
    fun updateSquarePieceHandlesPlaceReplaceAndClearSafely() {
        val board = Board().apply { clear() }

        // Place white pawn on empty square
        com.example.stockfishchess.ui.screens.updateSquarePiece(
            board, Square.E4, com.github.bhlangonijr.chesslib.Piece.WHITE_PAWN
        )
        org.junit.Assert.assertEquals(
            com.github.bhlangonijr.chesslib.Piece.WHITE_PAWN,
            board.getPiece(Square.E4)
        )

        // Replace with black queen cleanly (clears old bitboard too)
        com.example.stockfishchess.ui.screens.updateSquarePiece(
            board, Square.E4, com.github.bhlangonijr.chesslib.Piece.BLACK_QUEEN
        )
        org.junit.Assert.assertEquals(
            com.github.bhlangonijr.chesslib.Piece.BLACK_QUEEN,
            board.getPiece(Square.E4)
        )
        org.junit.Assert.assertEquals(
            0,
            com.example.stockfishchess.ui.screens.countPiecesOnBoard(
                board, com.github.bhlangonijr.chesslib.Piece.WHITE_PAWN
            )
        )

        // Clear square (and clearing an already-empty square) without NPE
        com.example.stockfishchess.ui.screens.updateSquarePiece(
            board, Square.E4, com.github.bhlangonijr.chesslib.Piece.NONE
        )
        com.example.stockfishchess.ui.screens.updateSquarePiece(
            board, Square.E4, com.github.bhlangonijr.chesslib.Piece.NONE
        )
        org.junit.Assert.assertEquals(
            com.github.bhlangonijr.chesslib.Piece.NONE,
            board.getPiece(Square.E4)
        )
    }

    @Test
    fun resolveForMoveHandlesPromotionAndPriorities() {
        fun recordFor(before: Board, move: Move): Pair<com.example.stockfishchess.game.MoveRecord, Board> {
            val legal = MoveGenerator.generateLegalMoves(before)
            val after = before.clone().apply { doMove(move) }
            return PgnFormatter.formatMove(before, move, legal, after) to after
        }

        // 1. Quiet pawn promotion -> PROMOTE
        val (quietRec, quietAfter) = recordFor(
            Board().apply { loadFromFen("8/4P3/8/8/8/8/6k1/4K3 w - - 0 1") },
            Move(Square.E7, Square.E8, Piece.WHITE_QUEEN)
        )
        assertTrue(quietRec.isPromotion)
        assertEquals(ChessSound.PROMOTE, ChessSound.resolveForMove(quietRec, quietAfter))

        // 2. Capture + Promotion (dxe8=N) -> PROMOTE (takes priority over CAPTURE)
        val (capRec, capAfter) = recordFor(
            Board().apply { loadFromFen("4r3/3P3p/8/8/8/8/6k1/4K3 w - - 0 1") },
            Move(Square.D7, Square.E8, Piece.WHITE_KNIGHT)
        )
        assertTrue(capRec.isPromotion)
        assertTrue(capRec.isCapture)
        assertEquals(ChessSound.PROMOTE, ChessSound.resolveForMove(capRec, capAfter))

        // 3. Promotion + Check (a8=Q+) -> PROMOTE (non-mating promotion still plays Rising Rosewood)
        val (checkRec, checkAfter) = recordFor(
            Board().apply { loadFromFen("7k/P7/8/8/8/8/8/4K3 w - - 0 1") },
            Move(Square.A7, Square.A8, Piece.WHITE_QUEEN)
        )
        assertTrue(checkRec.isPromotion)
        assertTrue(checkRec.isCheck)
        assertFalse(checkRec.isCheckmate)
        assertEquals(ChessSound.PROMOTE, ChessSound.resolveForMove(checkRec, checkAfter))

        // 4. Promotion delivering Checkmate (a8=Q#) -> CHECKMATE stays highest priority
        val (mateRec, mateAfter) = recordFor(
            Board().apply { loadFromFen("7k/P5pp/8/8/8/8/8/4K3 w - - 0 1") },
            Move(Square.A7, Square.A8, Piece.WHITE_QUEEN)
        )
        assertTrue(mateRec.isPromotion)
        assertTrue(mateRec.isCheckmate)
        assertEquals(ChessSound.CHECKMATE, ChessSound.resolveForMove(mateRec, mateAfter))

        // 5. Promotion causing Stalemate (a8=N) -> DRAW stays higher priority
        val (staleRec, staleAfter) = recordFor(
            Board().apply { loadFromFen("7k/P4K2/6P1/8/8/8/8/8 w - - 0 1") },
            Move(Square.A7, Square.A8, Piece.WHITE_KNIGHT)
        )
        assertTrue(staleRec.isPromotion)
        assertTrue(staleAfter.isStaleMate)
        assertEquals(ChessSound.DRAW, ChessSound.resolveForMove(staleRec, staleAfter))
    }
}
