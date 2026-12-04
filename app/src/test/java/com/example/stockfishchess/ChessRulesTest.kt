package com.example.stockfishchess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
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
}
