package com.example.stockfishchess

import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.PreMoveHelper
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreMoveTest {

    @Test
    fun preMoveHelperGeneratesStandardTargetsIncludingRecapturesAndCastling() {
        val board = Board()
        // White pawn on e2 can pre-move to e3, e4, d3, f3
        val pawnTargets = PreMoveHelper.getPreMoveTargets(board, Square.E2, Side.WHITE)
        assertEquals(setOf(Square.E3, Square.E4, Square.D3, Square.F3), pawnTargets)

        // White knight on g1 can pre-move to f3, h3, e2 (even though own pawn is currently on e2!)
        val knightTargets = PreMoveHelper.getPreMoveTargets(board, Square.G1, Side.WHITE)
        assertTrue(Square.F3 in knightTargets)
        assertTrue(Square.H3 in knightTargets)
        assertTrue(Square.E2 in knightTargets)

        // White king on e1 with castling rights can pre-move to g1 and c1
        val kingTargets = PreMoveHelper.getPreMoveTargets(board, Square.E1, Side.WHITE)
        assertTrue(Square.G1 in kingTargets)
        assertTrue(Square.C1 in kingTargets)

        // Cannot pre-move opponent pieces
        assertTrue(PreMoveHelper.getPreMoveTargets(board, Square.E7, Side.WHITE).isEmpty())
    }

    @Test
    fun preMoveModeEligibilityExcludesPassAndPlay() {
        assertTrue(PreMoveHelper.isModeEligible(GameMode.ONE_PLAYER))
        assertTrue(PreMoveHelper.isModeEligible(GameMode.NEARBY_TWO_PLAYER))
        assertTrue(PreMoveHelper.isModeEligible(GameMode.ONLINE_TWO_PLAYER))
        assertFalse(PreMoveHelper.isModeEligible(GameMode.TWO_PLAYER))
    }

    @Test
    fun preMoveResolvesAndExecutesAfterLegalOpponentReplyIncludingRecapture() {
        val board = Board()
        board.doMove(Move(Square.E2, Square.E4))
        board.doMove(Move(Square.D7, Square.D5))
        // White plays Nc3; now Black's turn. White queues recapture QxD4 if Black plays dxe4?
        // Better: after 1. e4 d5 2. Nf3, White pre-moves e4xd5 expecting Black's move
        board.doMove(Move(Square.G1, Square.F3))
        val preMove = PreMoveHelper.buildPreMove(board, Square.E4, Square.D5, Side.WHITE)

        // Black plays e6 (leaves d5 pawn on board)
        board.doMove(Move(Square.E7, Square.E6))

        val resolved = PreMoveHelper.resolveLegalPreMove(board, preMove, Side.WHITE)
        assertEquals(Move(Square.E4, Square.D5), resolved)
        assertTrue(board.doMove(resolved!!))
        assertEquals(Piece.WHITE_PAWN, board.getPiece(Square.D5))
    }

    @Test
    fun preMoveCancelledWhenOpponentGivesCheck() {
        val board = Board().apply {
            loadFromFen("rnbqkbnr/pppp1ppp/8/4p3/4P3/5P2/PPPP2PP/RNBQKBNR b KQkq - 0 2")
        }
        // White queues a2-a3 during Black's turn
        val preMove = PreMoveHelper.buildPreMove(board, Square.A2, Square.A3, Side.WHITE)

        // Black delivers check with Qh4+
        board.doMove(Move(Square.D8, Square.H4))

        // a2-a3 does not answer the check -> cancelled (returns null)
        assertNull(PreMoveHelper.resolveLegalPreMove(board, preMove, Side.WHITE))
    }

    @Test
    fun preMoveCancelledWhenPieceIsCapturedAndAutoPromotesPawnToQueen() {
        // 1. Piece captured before pre-move executes -> cancelled
        val captureBoard = Board().apply {
            loadFromFen("4k3/8/8/3q4/4N3/8/8/4K3 b - - 0 1")
        }
        val knightPreMove = PreMoveHelper.buildPreMove(captureBoard, Square.E4, Square.F6, Side.WHITE)
        captureBoard.doMove(Move(Square.D5, Square.E4))
        assertNull(PreMoveHelper.resolveLegalPreMove(captureBoard, knightPreMove, Side.WHITE))

        // 2. Pawn pre-moving to rank 8 auto-promotes to Queen
        val promoBoard = Board().apply {
            loadFromFen("4k3/P7/8/8/8/8/8/4K3 b - - 0 1")
        }
        val promoPreMove = PreMoveHelper.buildPreMove(promoBoard, Square.A7, Square.A8, Side.WHITE)
        assertEquals(Piece.WHITE_QUEEN, promoPreMove.promotion)
        promoBoard.doMove(Move(Square.E8, Square.D7))
        val resolvedPromo = PreMoveHelper.resolveLegalPreMove(promoBoard, promoPreMove, Side.WHITE)
        assertNotNull(resolvedPromo)
        assertEquals(Piece.WHITE_QUEEN, resolvedPromo!!.promotion)
    }
}
