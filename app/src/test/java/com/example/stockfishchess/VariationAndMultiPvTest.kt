package com.example.stockfishchess

import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.engine.LiveMultiPvSnapshot
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.GameViewModel
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.game.MoveClassifier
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

    @Test
    fun classifyVariationAwardsBookBestBlunderAndCheckmateBadges() {
        val saved = SavedGame(
            id = "var-badge-1",
            title = "Italian Opening",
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
            vm.navigateToMove(3) // After 1. e4 e5 2. Nf3

            // Branch 1: 2... Nf6 (Petroff Defense — valid opening book move even before eval arrives)
            assertNotNull(vm.playVariationUciMove("g8f6"))
            val vBookOnly = vm.variationState.value!!
            val immediateBookResult = MoveClassifier.classifyVariation(
                initialFen = vm.getAllFens().first(),
                mainFens = vm.getAllFens(),
                mainMoves = vm.moveHistory.value,
                mainClassifications = mapOf(
                    1 to MoveClassification.BOOK,
                    2 to MoveClassification.BOOK,
                    3 to MoveClassification.BOOK
                ),
                variation = vBookOnly,
                evalLookup = { _, _ -> null }
            )
            assertEquals(MoveClassification.BOOK, immediateBookResult.classificationsByCursor[1])
            assertTrue(immediateBookResult.forcedCursors.isEmpty())

            // Branch 2: 3. Nxe5 (Best move matching PV1), then 3... Ke7? (Blunder dropping +450 cp)
            assertNotNull(vm.playVariationUciMove("f3e5"))
            assertNotNull(vm.playVariationUciMove("e8e7"))
            val vChain = vm.variationState.value!!
            val evalByFen = mapOf(
                vChain.fens[0] to EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "b8c6", secondWhiteCentipawns = 35),
                vChain.fens[1] to EngineEvaluation(whiteCentipawns = 35, bestMoveUci = "f3e5", secondWhiteCentipawns = 15),
                vChain.fens[2] to EngineEvaluation(whiteCentipawns = 35, bestMoveUci = "d7d6", secondWhiteCentipawns = 100),
                vChain.fens[3] to EngineEvaluation(whiteCentipawns = 480, bestMoveUci = "d2d4", secondWhiteCentipawns = 410)
            )
            val chainResult = MoveClassifier.classifyVariation(
                initialFen = vm.getAllFens().first(),
                mainFens = vm.getAllFens(),
                mainMoves = vm.moveHistory.value,
                mainClassifications = mapOf(
                    1 to MoveClassification.BOOK,
                    2 to MoveClassification.BOOK,
                    3 to MoveClassification.BOOK
                ),
                variation = vChain,
                evalLookup = { _, fen -> evalByFen[fen] }
            )
            assertEquals(MoveClassification.BOOK, chainResult.classificationsByCursor[1])
            // 3. Nxe5 is also continuously in ECO theory (Petroff Defense) -> BOOK
            assertEquals(MoveClassification.BOOK, chainResult.classificationsByCursor[2])
            // 3... Ke7 leaves book and drops ~450 cp -> BLUNDER
            assertEquals(MoveClassification.BLUNDER, chainResult.classificationsByCursor[3])
        } finally {
            testScope.cancel()
        }
    }

    @Test
    fun classifyVariationDetectsForcedMoveAndTerminalCheckmateWithoutAfterEval() {
        // Black Kh8 with pawns g7/h7 and rook b7: 1. Ra8+ forces sole legal move 1... Rb8, then 2. Rxb8#
        val forcedStartFen = "7k/1r4pp/8/8/8/8/6PP/R6K w - - 0 1"
        val saved = SavedGame(
            id = "var-forced-mate",
            title = "Back Rank Forced Mate",
            savedAtMs = 1_765_000_000_000L,
            mode = GameMode.TWO_PLAYER,
            playerSide = Side.WHITE,
            engineElo = 3650,
            timeMinutes = 0,
            whiteTimeMs = 0L,
            blackTimeMs = 0L,
            initialFen = forcedStartFen,
            uciMoves = emptyList(),
            resultTag = "*",
            statusSummary = "0 moves",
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

            // 1. Ra8+ (cursor 1), 1... Rb8 (cursor 2 — ONLY legal move!), 2. Rxb8# (cursor 3 — terminal checkmate!)
            assertNotNull(vm.playVariationUciMove("a1a8"))
            assertNotNull(vm.playVariationUciMove("b7b8"))
            assertNotNull(vm.playVariationUciMove("a8b8"))

            val variation = vm.variationState.value!!
            // Deliberately omit eval for terminal fen[3] (checkmate) to verify synthetic terminal eval works
            val evalByFen = mapOf(
                variation.fens[0] to EngineEvaluation(mateInMovesForWhite = 2, bestMoveUci = "a1a8", secondWhiteCentipawns = 0),
                variation.fens[1] to EngineEvaluation(mateInMovesForWhite = 1, bestMoveUci = "b7b8"),
                variation.fens[2] to EngineEvaluation(mateInMovesForWhite = 1, bestMoveUci = "a8b8", secondWhiteCentipawns = -500)
            )
            val result = MoveClassifier.classifyVariation(
                initialFen = forcedStartFen,
                mainFens = vm.getAllFens(),
                mainMoves = vm.moveHistory.value,
                mainClassifications = emptyMap(),
                variation = variation,
                evalLookup = { _, fen -> evalByFen[fen] }
            )

            // 1. Ra8+ is the only winning move (Mate in 2 vs 0.00 second line) -> GREAT
            assertEquals(MoveClassification.GREAT, result.classificationsByCursor[1])
            assertFalse(1 in result.forcedCursors)

            // 1... Rb8 is the sole legal reply -> flagged in forcedCursors AND classified BEST
            assertTrue(2 in result.forcedCursors)
            assertEquals(MoveClassification.BEST, result.classificationsByCursor[2])

            // 2. Rxb8# delivers checkmate with no evalLookup entry for fens[3] -> classified GREAT/BEST (never null!)
            assertNotNull(result.classificationsByCursor[3])
            assertTrue(
                result.classificationsByCursor[3] == MoveClassification.GREAT ||
                    result.classificationsByCursor[3] == MoveClassification.BEST
            )
            assertFalse(3 in result.forcedCursors)
        } finally {
            testScope.cancel()
        }
    }
}
