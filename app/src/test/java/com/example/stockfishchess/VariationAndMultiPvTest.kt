package com.example.stockfishchess

import com.example.stockfishchess.engine.LiveMultiPvSnapshot
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.GameViewModel
import com.example.stockfishchess.game.PgnFormatter
import com.example.stockfishchess.game.SavedGame
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VariationAndMultiPvTest {

    @Test
    fun parsesLiveMultiPvPayloadForWhiteAndBlackToMove() {
        val whiteFen = Constants.startStandardFENPosition
        val rawWhite = "0|1:cp:38:14:e2e4,e7e5,g1f3;2:cp:24:14:d2d4,d7d5;3:mate:3:14:f2f3,e7e5,g2g4"
        val snapWhite = LiveMultiPvSnapshot.parseNativeStreamPayload(rawWhite, whiteFen)
        assertNotNull(snapWhite)
        assertFalse(snapWhite!!.isFinal)
        assertEquals(14, snapWhite.depth)
        assertEquals(3, snapWhite.lines.size)
        assertEquals(38, snapWhite.lines[0].whiteCentipawns)
        assertEquals("+0.4", snapWhite.lines[0].formatEval())
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), snapWhite.lines[0].uciMoves)
        assertEquals(3, snapWhite.lines[2].mateInMovesForWhite)
        assertEquals("+M3", snapWhite.lines[2].formatEval())

        val blackFen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val rawBlack = "1|1:cp:150:20:e7e5,g1f3;2:mate:2:20:c7c5"
        val snapBlack = LiveMultiPvSnapshot.parseNativeStreamPayload(rawBlack, blackFen)
        assertNotNull(snapBlack)
        assertTrue(snapBlack!!.isFinal)
        assertEquals(20, snapBlack.depth)
        // Side-to-move is Black, so positive engine scores flip negative in White POV
        assertEquals(-150, snapBlack.lines[0].whiteCentipawns)
        assertEquals("-1.5", snapBlack.lines[0].formatEval())
        assertFalse(snapBlack.lines[0].isWhiteAdvantage())
        assertEquals(-2, snapBlack.lines[1].mateInMovesForWhite)
        assertEquals("-M2", snapBlack.lines[1].formatEval())

        val primaryEval = snapBlack.toPrimaryEvaluation()
        assertNotNull(primaryEval)
        assertEquals(-150, primaryEval!!.whiteCentipawns)
        assertEquals("e7e5", primaryEval.bestMoveUci)
        assertEquals(-2, primaryEval.secondMateInMovesForWhite)
    }

    @Test
    fun formatsUciPvLineToProperSanForWhiteAndBlackToMove() {
        val whiteFen = "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4"
        val whiteSan = PgnFormatter.formatUciLineToSan(
            fen = whiteFen,
            uciMoves = listOf("c4f7", "e8f7", "f3e5", "c6e5", "d2d4"),
            maxPlies = 5
        )
        assertEquals("4. Bxf7+ Kxf7 5. Nxe5+ Nxe5 6. d4", whiteSan)

        val blackFen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val blackSan = PgnFormatter.formatUciLineToSan(
            fen = blackFen,
            uciMoves = listOf("e7e5", "g1f3", "b8c6"),
            maxPlies = 3
        )
        assertEquals("1... e5 2. Nf3 Nc6", blackSan)
    }

    @Test
    fun variationExplorerBranchesNonDestructivelyAndSupportsNavigationAndPlay() {
        val saved = SavedGame(
            id = "var-test-1",
            title = "Italian Game",
            savedAtMs = 1_765_000_000_000L,
            mode = GameMode.TWO_PLAYER,
            playerSide = Side.WHITE,
            engineElo = 3650,
            timeMinutes = 0,
            whiteTimeMs = 0L,
            blackTimeMs = 0L,
            initialFen = Constants.startStandardFENPosition,
            uciMoves = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5"),
            resultTag = "*",
            statusSummary = "3 moves",
            allowHints = true,
            pieceOrientation = BoardPieceOrientation.FACE_WHITE,
            whitePlayerName = "White",
            blackPlayerName = "Black",
            isImportedPgn = true
        )

        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = GameViewModel(testScope)
            vm.loadSavedGame(saved, replayOnly = true)
            vm.navigateToMove(2) // After 1. e4 e5
            assertNull(vm.variationState.value)

            // Playing the actual next move in the game (2. Nf3) advances along the main line cleanly
            val mainRec = vm.playVariationMove(Move(Square.G1, Square.F3))
            assertNotNull(mainRec)
            assertEquals("Nf3", mainRec!!.san)
            assertNull(vm.variationState.value)
            assertEquals(3, vm.currentViewIndex.value)

            // Branching with a what-if move (2... Nf6 instead of 2... Nc6) enters VariationState
            val branch1 = vm.playVariationUciMove("g8f6")
            assertNotNull(branch1)
            assertEquals("Nf6", branch1!!.san)
            val v1 = vm.variationState.value
            assertNotNull(v1)
            assertEquals(3, v1!!.anchorPly)
            assertEquals(1, v1.cursor)
            assertEquals(6, vm.moveHistory.value.size) // Main line untouched!

            // Continue variation with 3. Nxe5
            val branch2 = vm.playVariationUciMove("f3e5")
            assertNotNull(branch2)
            assertEquals("Nxe5", branch2!!.san)
            assertEquals(2, vm.variationState.value!!.cursor)

            // Full history reflects main-line prefix + active variation moves
            val (startFen, historyUcis) = vm.getDisplayedPositionHistory()
            assertEquals(Constants.startStandardFENPosition, startFen)
            assertEquals(listOf("e2e4", "e7e5", "g1f3", "g8f6", "f3e5"), historyUcis)

            // Step backward inside variation, then branch again -> replaces tail cleanly
            vm.navigateVariationTo(1)
            assertEquals(1, vm.variationState.value!!.cursor)
            val altReply = vm.playVariationUciMove("d2d4")
            assertNotNull(altReply)
            assertEquals("d4", altReply!!.san)
            assertEquals(2, vm.variationState.value!!.moves.size)
            assertEquals(listOf("Nf6", "d4"), vm.variationState.value!!.records.map { it.san })

            // Stepping back past cursor 1 returns cleanly to anchorPly (3) on the main line
            vm.navigateVariationTo(0)
            assertNull(vm.variationState.value)
            assertEquals(3, vm.currentViewIndex.value)
            assertEquals(6, vm.moveHistory.value.size)

            // Play This Position from inside a variation splices variation moves and returns cleanly
            vm.playVariationUciMove("g8f6")
            assertTrue(vm.playFromCurrentReplayPosition(GameMode.TWO_PLAYER, Side.WHITE, 3650))
            assertFalse(vm.isReplayMode.value)
            assertTrue(vm.isPlayPositionSession.value)
            assertEquals(4, vm.moveHistory.value.size)
            assertEquals("Nf6", vm.moveRecords.value.last().san)

            // Returning from Play Position restores the untouched original 6-ply game at anchorPly 3
            assertTrue(vm.returnToReplayViewer())
            assertTrue(vm.isReplayMode.value)
            assertEquals(6, vm.moveHistory.value.size)
            assertEquals(3, vm.currentViewIndex.value)
        } finally {
            testScope.cancel()
        }
    }
}
