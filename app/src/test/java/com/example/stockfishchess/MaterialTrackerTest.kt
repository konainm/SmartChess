package com.example.stockfishchess

import com.example.stockfishchess.game.MaterialTracker
import com.example.stockfishchess.game.MoveRecord
import com.example.stockfishchess.game.PgnFormatter
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialTrackerTest {
    private fun playMoves(board: Board, moves: List<Move>): List<MoveRecord> {
        val records = mutableListOf<MoveRecord>()
        for (move in moves) {
            val before = board.clone()
            val legal = MoveGenerator.generateLegalMoves(before)
            board.doMove(move)
            records.add(PgnFormatter.formatMove(before, move, legal, board))
        }
        return records
    }

    @Test
    fun startingPositionHasNoCapturesAndEqualMaterial() {
        val board = Board()
        val state = MaterialTracker.compute(board, emptyList(), 0)
        assertTrue(state.capturedByWhite.isEmpty())
        assertTrue(state.capturedByBlack.isEmpty())
        assertEquals(0, state.whiteAdvantage)
        assertEquals(0, state.blackAdvantage)
    }

    @Test
    fun tracksCapturesSortedByPieceValueAndUpdatesMaterialAdvantage() {
        val board = Board()
        // 1. e4 d5 2. exd5 Qxd5 3. Nc3 Qa5 4. Bb5+ c6 5. Ba4 b5 6. Bb3 Nf6 7. d3 Bg4 8. Qxg4 Nxg4
        val moves = listOf(
            Move(Square.E2, Square.E4),
            Move(Square.D7, Square.D5),
            Move(Square.E4, Square.D5), // White captures Black pawn (+1)
            Move(Square.D8, Square.D5), // Black captures White pawn (0)
            Move(Square.B1, Square.C3),
            Move(Square.D5, Square.A5),
            Move(Square.F1, Square.B5),
            Move(Square.C7, Square.C6),
            Move(Square.B5, Square.A4),
            Move(Square.B7, Square.B5),
            Move(Square.A4, Square.B3),
            Move(Square.G8, Square.F6),
            Move(Square.D2, Square.D3),
            Move(Square.C8, Square.G4),
            Move(Square.D1, Square.G4), // White captures Black bishop (+3)
            Move(Square.F6, Square.G4)  // Black captures White queen (Black +6)
        )
        val records = playMoves(board, moves)

        // At final ply (16): White captured [BP, BB], Black captured [WP, WQ], Black is +6
        val finalState = MaterialTracker.compute(board, records, records.size)
        assertEquals(listOf(Piece.BLACK_PAWN, Piece.BLACK_BISHOP), finalState.capturedByWhite)
        assertEquals(listOf(Piece.WHITE_PAWN, Piece.WHITE_QUEEN), finalState.capturedByBlack)
        assertEquals(0, finalState.whiteAdvantage)
        assertEquals(6, finalState.blackAdvantage)

        // Scrubbing back to ply 3 (after exd5): White captured [BP] and is +1, Black captured nothing
        val boardAt3 = Board()
        moves.take(3).forEach { boardAt3.doMove(it) }
        val stateAt3 = MaterialTracker.compute(boardAt3, records, 3)
        assertEquals(listOf(Piece.BLACK_PAWN), stateAt3.capturedByWhite)
        assertTrue(stateAt3.capturedByBlack.isEmpty())
        assertEquals(1, stateAt3.whiteAdvantage)
        assertEquals(0, stateAt3.blackAdvantage)
    }

    @Test
    fun tracksEnPassantCaptureAndPromotionMaterialAdvantage() {
        val epBoard = Board().apply { loadFromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1") }
        val epRecords = playMoves(epBoard, listOf(Move(Square.E5, Square.D6)))
        val epState = MaterialTracker.compute(epBoard, epRecords, 1)
        assertEquals(listOf(Piece.BLACK_PAWN), epState.capturedByWhite)
        assertEquals(1, epState.whiteAdvantage)
        assertEquals(0, epState.blackAdvantage)

        // Pawn promotes to Queen -> White leads by +9 even with 0 captures
        val promoBoard = Board().apply { loadFromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1") }
        val promoRecords = playMoves(promoBoard, listOf(Move(Square.A7, Square.A8, Piece.WHITE_QUEEN)))
        val promoState = MaterialTracker.compute(promoBoard, promoRecords, 1)
        assertTrue(promoState.capturedByWhite.isEmpty())
        assertEquals(9, promoState.whiteAdvantage)
        assertEquals(0, promoState.blackAdvantage)
    }
}
