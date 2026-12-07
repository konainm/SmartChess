package com.example.stockfishchess

import com.example.stockfishchess.game.PgnFormatter
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnFormatterTest {
    private fun applyAndFormat(board: Board, move: Move) = run {
        val before = board.clone()
        val legal = MoveGenerator.generateLegalMoves(before)
        board.doMove(move)
        PgnFormatter.formatMove(before, move, legal, board)
    }

    @Test
    fun formatsPawnMovesCapturesCheckAndCheckmate() {
        val board = Board()

        val e4 = applyAndFormat(board, Move(Square.E2, Square.E4))
        assertEquals("e4", e4.san)
        assertFalse(e4.isCapture)

        val d5 = applyAndFormat(board, Move(Square.D7, Square.D5))
        assertEquals("d5", d5.san)

        val exd5 = applyAndFormat(board, Move(Square.E4, Square.D5))
        assertEquals("exd5", exd5.san)
        assertTrue(exd5.isCapture)
        assertEquals(Piece.BLACK_PAWN, exd5.capturedPiece)

        val qxd5 = applyAndFormat(board, Move(Square.D8, Square.D5))
        assertEquals("Qxd5", qxd5.san)
        assertTrue(qxd5.isCapture)
        assertEquals(Piece.WHITE_PAWN, qxd5.capturedPiece)
    }

    @Test
    fun formatsScholarsMateWithCaptureAndHash() {
        val board = Board()
        applyAndFormat(board, Move(Square.E2, Square.E4))
        applyAndFormat(board, Move(Square.E7, Square.E5))
        applyAndFormat(board, Move(Square.F1, Square.C4))
        applyAndFormat(board, Move(Square.B8, Square.C6))
        applyAndFormat(board, Move(Square.D1, Square.H5))
        applyAndFormat(board, Move(Square.G8, Square.F6))

        val mate = applyAndFormat(board, Move(Square.H5, Square.F7))
        assertEquals("Qxf7#", mate.san)
        assertTrue(mate.isCapture)
        assertTrue(mate.isCheckmate)
    }

    @Test
    fun formatsCastlingAndEnPassantAndPromotion() {
        // Kingside & Queenside castling
        val castleBoard = Board().apply {
            loadFromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        }
        val shortCastle = applyAndFormat(castleBoard, Move(Square.E1, Square.G1))
        assertEquals("O-O", shortCastle.san)
        val longCastle = applyAndFormat(castleBoard, Move(Square.E8, Square.C8))
        assertEquals("O-O-O", longCastle.san)

        // En passant capture
        val epBoard = Board().apply {
            loadFromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
        }
        val ep = applyAndFormat(epBoard, Move(Square.E5, Square.D6))
        assertEquals("exd6", ep.san)
        assertTrue(ep.isCapture)
        assertEquals(Piece.BLACK_PAWN, ep.capturedPiece)

        // Promotion with check
        val promoBoard = Board().apply {
            loadFromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        }
        val promo = applyAndFormat(promoBoard, Move(Square.A7, Square.A8, Piece.WHITE_QUEEN))
        assertEquals("a8=Q+", promo.san)
        assertTrue(promo.isCheck)
    }

    @Test
    fun formatsFileAndRankDisambiguation() {
        // Two rooks on a1 and f1 moving to d1 -> file disambiguation
        val fileBoard = Board().apply {
            loadFromFen("4k3/8/8/8/8/8/8/R4RK1 w - - 0 1")
        }
        val rad1 = applyAndFormat(fileBoard, Move(Square.A1, Square.D1))
        assertEquals("Rad1", rad1.san)

        // Two rooks on a1 and a7 moving to a4 -> rank disambiguation
        val rankBoard = Board().apply {
            loadFromFen("4k3/R7/8/8/8/8/8/R5K1 w - - 0 1")
        }
        val r1a4 = applyAndFormat(rankBoard, Move(Square.A1, Square.A4))
        assertEquals("R1a4", r1a4.san)
    }

    @Test
    fun countsFullMovesFromPliesForStandardAndBlackFirstGames() {
        // Standard start (White first): 1 = W1/B1, 2 = W2/B2, 3 = W3/B3
        assertEquals(0, PgnFormatter.fullMoveCount(0))
        assertEquals(1, PgnFormatter.fullMoveCount(1))
        assertEquals(1, PgnFormatter.fullMoveCount(2))
        assertEquals(2, PgnFormatter.fullMoveCount(3))
        assertEquals(2, PgnFormatter.fullMoveCount(4))
        assertEquals(3, PgnFormatter.fullMoveCount(5))
        assertEquals("1 move", PgnFormatter.formatMoveCount(1))
        assertEquals("1 move", PgnFormatter.formatMoveCount(2))
        assertEquals("2 moves", PgnFormatter.formatMoveCount(3))

        // Custom FEN with Black to move first: 1 = B1, 2 = W2/B2, 3 = W3
        val blackFirstFen = "4k3/8/8/8/8/8/4p3/4K3 b - - 0 1"
        assertEquals(0, PgnFormatter.fullMoveCount(0, blackFirstFen))
        assertEquals(1, PgnFormatter.fullMoveCount(1, blackFirstFen))
        assertEquals(2, PgnFormatter.fullMoveCount(2, blackFirstFen))
        assertEquals(2, PgnFormatter.fullMoveCount(3, blackFirstFen))
        assertEquals(3, PgnFormatter.fullMoveCount(4, blackFirstFen))
    }
}
