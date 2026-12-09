package com.example.stockfishchess

import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.engine.Wdl
import com.example.stockfishchess.game.AccuracyCalculator
import com.example.stockfishchess.game.GameAnalysisCodec
import com.example.stockfishchess.game.GameAnalysisRequest
import com.example.stockfishchess.game.GameAnalyzer
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.game.MoveClassifier
import com.example.stockfishchess.game.OpeningBook
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveClassificationTest {

    @Test
    fun openingBookLoadsLargeEcoDatasetAndSupportsTranspositions() {
        assertTrue(
            "Expected comprehensive ECO book (>5000 positions), got ${OpeningBook.size()}",
            OpeningBook.size() > 5000
        )

        // Four Knights via two different move orders (transposition)
        val lineA = listOf("e2e4", "e7e5", "g1f3", "b8c6", "b1c3", "g8f6")
        val lineB = listOf("e2e4", "e7e5", "b1c3", "g8f6", "g1f3", "b8c6")
        val (fensA, _) = GameAnalyzer.buildPositions(Constants.startStandardFENPosition, lineA)
        val (fensB, _) = GameAnalyzer.buildPositions(Constants.startStandardFENPosition, lineB)

        assertEquals(6, OpeningBook.computeBookPlyLimit(Constants.startStandardFENPosition, fensA))
        assertEquals(6, OpeningBook.computeBookPlyLimit(Constants.startStandardFENPosition, fensB))

        // Deviation on ply 3 (1. e4 e5 2. h4?) ends book immediately at ply 2
        val deviated = listOf("e2e4", "e7e5", "h2h4", "b8c6")
        val (fensDev, _) = GameAnalyzer.buildPositions(Constants.startStandardFENPosition, deviated)
        assertEquals(2, OpeningBook.computeBookPlyLimit(Constants.startStandardFENPosition, fensDev))

        // Opening name updates as book progresses and persists once out of book
        val ruyWithDeviation = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "h7h5")
        val (fensRuy, _) = GameAnalyzer.buildPositions(Constants.startStandardFENPosition, ruyWithDeviation)
        assertNull(OpeningBook.latestOpeningName(Constants.startStandardFENPosition, fensRuy, 0))
        assertEquals("King's Pawn Game", OpeningBook.latestOpeningName(Constants.startStandardFENPosition, fensRuy, 1))
        assertEquals("Ruy Lopez", OpeningBook.latestOpeningName(Constants.startStandardFENPosition, fensRuy, 5))
        assertEquals("Ruy Lopez: Morphy Defense", OpeningBook.latestOpeningName(Constants.startStandardFENPosition, fensRuy, 6))
        // After deviating out of book on ply 8 (h7h5), the last recognized opening name remains
        assertEquals("Ruy Lopez: Morphy Defense", OpeningBook.latestOpeningName(Constants.startStandardFENPosition, fensRuy, 8))
    }

    @Test
    fun parseNativeScoreHandlesMultiPv2ForWhiteAndBlack() {
        val whiteEval = EngineEvaluation.parseNativeScore("cp:45|e2e4|cp:12", isBlackToMove = false)
        assertNotNull(whiteEval)
        assertEquals(45, whiteEval!!.whiteCentipawns)
        assertEquals("e2e4", whiteEval.bestMoveUci)
        assertEquals(12, whiteEval.secondWhiteCentipawns)
        assertNull(whiteEval.secondMateInMovesForWhite)

        // Black to move: engine reports positive score for Black -> negative for White
        val blackEval = EngineEvaluation.parseNativeScore("mate:3|d8h4|cp:80", isBlackToMove = true)
        assertNotNull(blackEval)
        assertEquals(-3, blackEval!!.mateInMovesForWhite)
        assertEquals("d8h4", blackEval.bestMoveUci)
        assertEquals(-80, blackEval.secondWhiteCentipawns)

        // Legacy single-PV format still parses cleanly
        val legacyEval = EngineEvaluation.parseNativeScore("cp:30|d2d4", isBlackToMove = false)
        assertNotNull(legacyEval)
        assertEquals(30, legacyEval!!.whiteCentipawns)
        assertEquals("d2d4", legacyEval.bestMoveUci)
        assertNull(legacyEval.secondWhiteCentipawns)
    }

    @Test
    fun expectedPointsThresholdsClassifyAllTenMoveTiers() {
        val boardBefore = Board().apply {
            loadFromFen("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7")
        }
        val move = NearbyProtocol.parseUciMove("c1e3", Side.WHITE)!!
        val boardAfter = boardBefore.clone().apply { doMove(move) }

        // Best move: matches top UCI
        assertEquals(
            MoveClassification.BEST,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "c1e3", secondWhiteCentipawns = 15),
                evalAfter = EngineEvaluation(whiteCentipawns = 20),
                isBookMoveOverride = false
            )
        )

        // Excellent move (~0.01 EP drop, +20 -> +10 cp, non-top move)
        assertEquals(
            MoveClassification.EXCELLENT,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "a2a3", secondWhiteCentipawns = 10),
                evalAfter = EngineEvaluation(whiteCentipawns = 10),
                isBookMoveOverride = false
            )
        )

        // Good move (~0.035 EP drop, +20 -> -20 cp)
        assertEquals(
            MoveClassification.GOOD,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "a2a3", secondWhiteCentipawns = 10),
                evalAfter = EngineEvaluation(whiteCentipawns = -20),
                isBookMoveOverride = false
            )
        )

        // Inaccuracy (~0.06 EP drop, +20 -> -45 cp)
        assertEquals(
            MoveClassification.INACCURACY,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "a2a3", secondWhiteCentipawns = 10),
                evalAfter = EngineEvaluation(whiteCentipawns = -45),
                isBookMoveOverride = false
            )
        )

        // Mistake (~0.14 EP drop, +20 -> -140 cp)
        assertEquals(
            MoveClassification.MISTAKE,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "a2a3", secondWhiteCentipawns = 10),
                evalAfter = EngineEvaluation(whiteCentipawns = -140),
                isBookMoveOverride = false
            )
        )

        // Miss: opponent just gave a winning tactic (+350 cp available, was equal two plies ago)
        // and player missed it, keeping position equal (+10 cp -> epPlayed ~0.51 >= 0.45)
        assertEquals(
            MoveClassification.MISS,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(whiteCentipawns = 350, bestMoveUci = "a2a3", secondWhiteCentipawns = 10),
                evalAfter = EngineEvaluation(whiteCentipawns = 10),
                evalTwoPliesAgo = EngineEvaluation(whiteCentipawns = 15),
                isBookMoveOverride = false
            )
        )

        // Miss: missed forced mate while remaining equal/ahead
        assertEquals(
            MoveClassification.MISS,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(mateInMovesForWhite = 2, bestMoveUci = "a2a3"),
                evalAfter = EngineEvaluation(whiteCentipawns = 20),
                isBookMoveOverride = false
            )
        )

        // Blunder (>= 0.20 EP drop into losing position, +20 -> -300 cp)
        assertEquals(
            MoveClassification.BLUNDER,
            MoveClassifier.classify(
                plyIndex = 13,
                initialFen = Constants.startStandardFENPosition,
                uciMovesUpToPly = emptyList(),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "a2a3", secondWhiteCentipawns = 10),
                evalAfter = EngineEvaluation(whiteCentipawns = -300),
                isBookMoveOverride = false
            )
        )
    }

    @Test
    fun greatMoveTriggersOnOnlyGoodMoveViaMultiPv2() {
        val boardBefore = Board().apply {
            loadFromFen("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7")
        }
        val move = NearbyProtocol.parseUciMove("c1g5", Side.WHITE)!!
        val boardAfter = boardBefore.clone().apply { doMove(move) }

        // Only good move: #1 is +15 cp (~0.51 EP), #2 is -250 cp (~0.28 EP) -> gap ~0.23 >= 0.14
        val cls = MoveClassifier.classify(
            plyIndex = 13,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = move,
            evalBefore = EngineEvaluation(whiteCentipawns = 15, bestMoveUci = "c1g5", secondWhiteCentipawns = -250),
            evalAfter = EngineEvaluation(whiteCentipawns = 15),
            isBookMoveOverride = false
        )
        assertEquals(MoveClassification.GREAT, cls)
    }

    @Test
    fun brilliantRequiresGenuineSacrificeAndNotAlreadyWonGuardrail() {
        // Classic Greek Gift setup: White Bishop on d3 sacrifices on h7+ (Kxh7 is legal, h7 undefended)
        val boardBefore = Board().apply {
            loadFromFen("r1bq1rk1/ppp2ppp/2n1pn2/3p4/3P4/3BPN2/PPP2PPP/R1BQ1RK1 w - - 0 8")
        }
        val sacMove = NearbyProtocol.parseUciMove("d3h7", Side.WHITE)!!
        val boardAfter = boardBefore.clone().apply { doMove(sacMove) }

        // Sound sacrifice when position wasn't already won without it (#2 move is equal +10 cp) -> BRILLIANT
        val brilliant = MoveClassifier.classify(
            plyIndex = 15,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = sacMove,
            evalBefore = EngineEvaluation(whiteCentipawns = 260, bestMoveUci = "d3h7", secondWhiteCentipawns = 10),
            evalAfter = EngineEvaluation(whiteCentipawns = 260),
            isBookMoveOverride = false
        )
        assertEquals(MoveClassification.BRILLIANT, brilliant)

        // Guardrail 3: Already completely winning even WITHOUT the sacrifice (#2 move is +700 cp -> EP > 0.92) -> NOT Brilliant
        val alreadyWon = MoveClassifier.classify(
            plyIndex = 15,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = sacMove,
            evalBefore = EngineEvaluation(whiteCentipawns = 750, bestMoveUci = "d3h7", secondWhiteCentipawns = 700),
            evalAfter = EngineEvaluation(whiteCentipawns = 750),
            isBookMoveOverride = false
        )
        assertEquals(MoveClassification.BEST, alreadyWon)
    }

    @Test
    fun gameAnalysisCodecV3RoundTripsMultiPv2AndUpgradesLegacyPayloads() {
        val moves = listOf("e2e4", "e7e5", "g1f3", "b8c6")
        val req = GameAnalysisRequest(
            savedGameId = "test-v3",
            title = "Test",
            whiteName = "White",
            blackName = "Black",
            initialFen = Constants.startStandardFENPosition,
            uciMoves = moves,
            resultTag = "*",
            statusSummary = "4 moves"
        )
        val (fens, parsedMoves) = GameAnalyzer.buildPositions(req.initialFen, moves)
        val evals = listOf(
            EngineEvaluation(
                whiteCentipawns = 25,
                bestMoveUci = "e2e4",
                secondWhiteCentipawns = 15,
                whiteWdl = Wdl(180, 690, 130),
                secondWhiteWdl = Wdl(160, 700, 140),
                pvUci = listOf("e2e4", "e7e5", "g1f3", "b8c6")
            ),
            EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "e7e5", secondWhiteCentipawns = 35),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "g1f3", secondMateInMovesForWhite = -4),
            EngineEvaluation(whiteCentipawns = 25, bestMoveUci = "b8c6"),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "f1b5", secondWhiteCentipawns = 20)
        )
        val original = GameAnalyzer.computeResult(req, fens, parsedMoves, evals)
        val encoded = GameAnalysisCodec.encode(original)
        assertTrue(encoded.startsWith("GA12;"))

        val decoded = GameAnalysisCodec.decode(encoded, req)
        assertNotNull(decoded)
        assertEquals(evals, decoded!!.evalByPly)
        assertEquals(original.classificationsByPly, decoded.classificationsByPly)

        // Legacy GA4-GA11 payloads automatically recompute with current Lichess standard aggregation
        val legacyGa11 = encoded.replaceFirst("GA12;", "GA11;")
        val decodedGa11 = GameAnalysisCodec.decode(legacyGa11, req)
        assertNotNull(decodedGa11)
        assertEquals(original.whiteAccuracy, decodedGa11!!.whiteAccuracy, 0.01)
        assertEquals(original.classificationsByPly, decodedGa11.classificationsByPly)

        // Legacy GA1 string auto-upgrades cleanly to the 10-category model & balanced accuracy
        val legacyGa1 = "GA1;950,920,0,0;c25:e2e4,c20:e7e5,c30:g1f3,c25:b8c6,c30:f1b5;1=3,2=3,3=3,4=3"
        val decodedLegacy = GameAnalysisCodec.decode(legacyGa1, req)
        assertNotNull(decodedLegacy)
        assertEquals(MoveClassification.BOOK, decodedLegacy!!.classificationsByPly[1])
        assertTrue("Expected high book-move accuracy (>97%), got ${decodedLegacy.whiteAccuracy}", decodedLegacy.whiteAccuracy > 97.0)

        // Legacy GA3 string continues to decode cleanly
        val legacyGa3 = "GA3;985,970,0,0;c25:e2e4:c15,c20:e7e5:c35,c30:g1f3,c25:b8c6,c30:f1b5;1=5,2=5,3=5,4=5"
        val decodedGa3 = GameAnalysisCodec.decode(legacyGa3, req)
        assertNotNull(decodedGa3)
        assertEquals(98.5, decodedGa3!!.whiteAccuracy, 0.01)
        assertEquals(MoveClassification.BOOK, decodedGa3.classificationsByPly[1])
    }

    @Test
    fun detectsForcedSingleLegalMovesWithoutAlteringAnalysisCategories() {
        // 1. King in check with only one escape square (Kg8)
        val checkEscapeBoard = Board().apply { loadFromFen("7k/8/5K2/8/8/8/8/7R b - - 0 1") }
        assertTrue(MoveClassifier.isForcedMove(checkEscapeBoard))

        // 2. King in check with only one blocking move (Re8)
        val checkBlockBoard = Board().apply { loadFromFen("R6k/5ppp/4r3/8/8/8/8/6K1 b - - 0 1") }
        assertTrue(MoveClassifier.isForcedMove(checkBlockBoard))

        // 3. Non-check position with only one legal move (Kh7)
        val nonCheckOnlyMoveBoard = Board().apply { loadFromFen("7k/8/5K2/8/8/8/8/6R1 b - - 0 1") }
        assertTrue(MoveClassifier.isForcedMove(nonCheckOnlyMoveBoard))

        // 4. Multi-move position is not forced
        val startBoard = Board()
        assertFalse(MoveClassifier.isForcedMove(startBoard))

        // 5. findForcedPlies identifies exact 1-based plies in a sequence
        val (fens, moves) = GameAnalyzer.buildPositions(
            initialFen = "7k/8/5K2/8/8/8/8/6R1 w - - 0 1",
            uciMoves = listOf("g1h1", "h8g8")
        )
        // Ply 1 (Rh1+): White had many moves -> not forced
        // Ply 2 (Kg8): Black had only Kg8 to escape check -> forced
        assertEquals(setOf(2), MoveClassifier.findForcedPlies(fens, moves.size))

        // 6. Analysis tiers stay strictly at 10 (Forced Move is viewer-only)
        assertEquals(10, MoveClassification.entries.size)
    }

    @Test
    fun nativeWdlAndPvParsingPrefersMaterialCalibratedWdl() {
        val raw = "cp:85|e7e5|cp:10|620,340,40|510,420,70|e7e5,g1f3,b8c6,f1b5"
        val blackEval = EngineEvaluation.parseNativeScore(raw, isBlackToMove = true)
        assertNotNull(blackEval)
        blackEval!!
        assertEquals(-85, blackEval.whiteCentipawns)
        assertEquals("e7e5", blackEval.bestMoveUci)
        assertEquals(-10, blackEval.secondWhiteCentipawns)
        // Flipped from Black-to-move POV to White POV
        assertEquals(Wdl(win = 40, draw = 340, loss = 620), blackEval.whiteWdl)
        assertEquals(Wdl(win = 70, draw = 420, loss = 510), blackEval.secondWhiteWdl)
        assertEquals(listOf("e7e5", "g1f3", "b8c6", "f1b5"), blackEval.pvUci)
        // Default uses Lichess human sigmoid from centipawns (-85 cp -> ~0.4224)
        assertEquals(0.4224, blackEval.whiteExpectedPoints(), 0.002)
        assertEquals(0.4908, blackEval.secondWhiteExpectedPoints()!!, 0.002)
        // Explicit native WDL Expected Points: (40 + 0.5 * 340) / 1000 = 0.21
        assertEquals(0.21, blackEval.whiteExpectedPoints(preferNativeWdl = true), 0.0001)
        assertEquals(0.28, blackEval.secondWhiteExpectedPoints(preferNativeWdl = true)!!, 0.0001)
    }

    @Test
    fun humanSigmoidPreventsSteepWdlOverPenalizationAndProtectsBestMoveJitter() {
        val boardBefore = Board().apply {
            loadFromFen("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7")
        }
        val move = NearbyProtocol.parseUciMove("c1e3", Side.WHITE)!!
        val boardAfter = boardBefore.clone().apply { doMove(move) }

        // A small 0.40-pawn inaccuracy (+120 -> +80 cp) with steep SF19 WDL attached (86.6% -> 63.4%)
        // must be graded GOOD (~0.036 EP drop on Lichess human sigmoid), NOT a false BLUNDER
        val evalBefore = EngineEvaluation(
            whiteCentipawns = 120,
            bestMoveUci = "a2a3",
            secondWhiteCentipawns = 80,
            whiteWdl = Wdl(732, 268, 0)
        )
        val evalAfter = EngineEvaluation(
            whiteCentipawns = 80,
            whiteWdl = Wdl(268, 732, 0)
        )
        val cls = MoveClassifier.classify(
            plyIndex = 13,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = move,
            evalBefore = evalBefore,
            evalAfter = evalAfter,
            isBookMoveOverride = false
        )
        assertEquals(MoveClassification.GOOD, cls)

        // Book and Forced moves are excluded from the accuracy denominator (no artificial 100% padding),
        // while real moves follow Lichess's continuous curve cleanly.
        val winSeriesWithDrop = listOf(50.0, 50.0, 50.0, 50.0, 50.0, 35.0, 35.0)
        val (wUnpadded, _) = AccuracyCalculator.computeGameAccuracy(
            whiteWinPercents = winSeriesWithDrop,
            skipMask = booleanArrayOf(true, true, true, true, false, false)
        )
        val (wPadded, _) = AccuracyCalculator.computeGameAccuracy(
            whiteWinPercents = winSeriesWithDrop,
            perfectAccuracyMask = booleanArrayOf(true, true, true, true, false, false)
        )
        assertTrue(
            "Skipping book/forced moves ($wUnpadded) should not inflate accuracy like 100%-padding ($wPadded)",
            wUnpadded < wPadded
        )

        // Forced single-legal-move ply is skipped cleanly; a 100%-book/forced side falls back to 100.0
        val req = GameAnalysisRequest(
            savedGameId = null,
            title = "Forced Exclusion Test",
            whiteName = "White",
            blackName = "Black",
            initialFen = "7k/8/5K2/8/8/8/8/6R1 w - - 0 1",
            uciMoves = listOf("g1h1", "h8g8"),
            resultTag = "*",
            statusSummary = "In progress"
        )
        val (fens, moves) = GameAnalyzer.buildPositions(req.initialFen, req.uciMoves)
        val evals = listOf(
            EngineEvaluation(whiteCentipawns = 500, bestMoveUci = "g1h1"),
            EngineEvaluation(whiteCentipawns = 500, bestMoveUci = "h8g8"),
            EngineEvaluation(whiteCentipawns = 500, bestMoveUci = "h1h8")
        )
        val result = GameAnalyzer.computeResult(req, fens, moves, evals)
        assertEquals(100.0, result.whiteAccuracy, 0.01)
        assertEquals(100.0, result.blackAccuracy, 0.01)
    }

    @Test
    fun greatMoveSuppressesTrivialRecapturesAndMissUsesPreviousClassification() {
        // Position after Black just captured on d5 (e6xd5); White recaptures c4xd5 trivially
        val boardBefore = Board().apply {
            loadFromFen("rnbqkbnr/ppp2ppp/8/3p4/2P5/8/PP1PPPPP/RNBQKBNR w KQkq - 0 3")
        }
        val prevMove = NearbyProtocol.parseUciMove("e6d5", Side.BLACK)!!
        val recapture = NearbyProtocol.parseUciMove("c4d5", Side.WHITE)!!
        val boardAfter = boardBefore.clone().apply { doMove(recapture) }

        assertTrue(MoveClassifier.isTrivialRecapture(boardBefore, recapture, prevMove))

        // Even with a huge MultiPV gap (>= 0.25 EP), trivial recapture is Best, NOT Great
        val cls = MoveClassifier.classify(
            plyIndex = 7,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = recapture,
            evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "c4d5", secondWhiteCentipawns = -280),
            evalAfter = EngineEvaluation(whiteCentipawns = 20),
            isBookMoveOverride = false,
            previousMove = prevMove
        )
        assertEquals(MoveClassification.BEST, cls)

        // Miss triggered cleanly when opponent just blundered (EP_before = 0.74 -> EP_after = 0.51)
        val quietMove = NearbyProtocol.parseUciMove("g1f3", Side.WHITE)!!
        val boardAfterQuiet = boardBefore.clone().apply { doMove(quietMove) }
        val missCls = MoveClassifier.classify(
            plyIndex = 9,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfterQuiet,
            move = quietMove,
            evalBefore = EngineEvaluation(whiteWdl = Wdl(600, 280, 120), bestMoveUci = "c4d5"),
            evalAfter = EngineEvaluation(whiteWdl = Wdl(260, 500, 240)),
            isBookMoveOverride = false,
            previousClassification = MoveClassification.BLUNDER
        )
        assertEquals(MoveClassification.MISS, missCls)
    }

    @Test
    fun brilliantRejectsForcedEqualExchangeViaPvAfterMove() {
        // White Bishop takes Black Knight on c6, Black recaptures bxc6 -> equal exchange (delta = 0), NOT Brilliant
        val boardBefore = Board().apply {
            loadFromFen("r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 2 3")
        }
        val exchange = NearbyProtocol.parseUciMove("b5c6", Side.WHITE)!!
        val boardAfter = boardBefore.clone().apply { doMove(exchange) }

        val cls = MoveClassifier.classify(
            plyIndex = 9,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = exchange,
            evalBefore = EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "b5c6", secondWhiteCentipawns = -40),
            evalAfter = EngineEvaluation(whiteCentipawns = 30, pvUci = listOf("d7c6", "f3e5")),
            isBookMoveOverride = false
        )
        assertEquals(MoveClassification.BEST, cls)
    }

    @Test
    fun lichessAccuracyCurveAndVolatilityWeightingMatchSpecification() {
        // Pure Lichess base reference curve (no +0.5 / +1.0 cushion)
        assertEquals(100.0, AccuracyCalculator.moveAccuracy(50.0, 50.0), 0.01)
        assertEquals(91.4, AccuracyCalculator.moveAccuracy(50.0, 48.0), 0.2)
        assertEquals(79.8, AccuracyCalculator.moveAccuracy(50.0, 45.0), 0.2)
        assertEquals(63.6, AccuracyCalculator.moveAccuracy(50.0, 40.0), 0.2)
        assertEquals(40.0, AccuracyCalculator.moveAccuracy(50.0, 30.0), 0.2)

        // Perfect game scores 100.0 for both sides
        val flat = List(11) { 50.0 }
        val (wFlat, bFlat) = AccuracyCalculator.computeGameAccuracy(flat)
        assertEquals(100.0, wFlat, 0.01)
        assertEquals(100.0, bFlat, 0.01)

        // Single huge blunder severely lowers that player's accuracy via harmonic + volatility weighting
        val blunderSeries = listOf(50.0, 50.0, 50.0, 50.0, 50.0, 15.0, 15.0)
        val (wBlunder, bBlunder) = AccuracyCalculator.computeGameAccuracy(blunderSeries)
        assertTrue("White accuracy ($wBlunder) should drop sharply after a 35% Win% blunder", wBlunder < 70.0)
        assertEquals(100.0, bBlunder, 0.01)
    }

    @Test
    fun playingBestMoveArrowAlwaysReceivesBestOrHigherEvenWithEvalDrift() {
        val boardBefore = Board().apply {
            loadFromFen("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7")
        }
        val move = NearbyProtocol.parseUciMove("c1e3", Side.WHITE)!!
        val boardAfter = boardBefore.clone().apply { doMove(move) }

        // Even if ply i+1 drifts by 45 cp (0.04 EP) relative to ply i, playing the exact
        // bestMoveUci shown by the Best Move / Hint arrow must ALWAYS get BEST (never GOOD/INACCURACY).
        val cls = MoveClassifier.classify(
            plyIndex = 13,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = move,
            evalBefore = EngineEvaluation(whiteCentipawns = 65, bestMoveUci = "c1e3", secondWhiteCentipawns = 15),
            evalAfter = EngineEvaluation(whiteCentipawns = 20),
            isBookMoveOverride = false
        )
        assertEquals(MoveClassification.BEST, cls)
    }

    @Test
    fun playingBestMoveArrowIsNeverMisclassifiedAsBlunderOnHorizonMate() {
        val lostBoardBefore = Board().apply {
            loadFromFen("6k1/5ppp/8/8/8/2q5/5PPP/5RK1 w - - 0 40")
        }
        val bestDefense = NearbyProtocol.parseUciMove("g1h1", Side.WHITE)!!
        val lostBoardAfter = lostBoardBefore.clone().apply { doMove(bestDefense) }

        // Even if ply i only saw -950 cp and ply i+1 (1 ply deeper) sees forced Mate in 8 for Black,
        // playing Stockfish's exact #1 bestMoveUci must still earn BEST, never BLUNDER (??).
        val cls = MoveClassifier.classify(
            plyIndex = 79,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = emptyList(),
            boardBefore = lostBoardBefore,
            boardAfter = lostBoardAfter,
            move = bestDefense,
            evalBefore = EngineEvaluation(whiteCentipawns = -950, bestMoveUci = "g1h1", secondWhiteCentipawns = -1100),
            evalAfter = EngineEvaluation(mateInMovesForWhite = -8),
            isBookMoveOverride = false
        )
        assertEquals(MoveClassification.BEST, cls)
    }

    @Test
    fun resolveLegalBestMoveValidatesNormalCastlingPromotionAndRejectsIllegal() {
        // 1. Standard move & illegal / wrong-side / malformed rejection
        val startBoard = Board()
        val e2e4 = MoveClassifier.resolveLegalBestMove(startBoard, "e2e4")
        assertNotNull(e2e4)
        assertEquals("e2e4", NearbyProtocol.toUci(e2e4!!))
        assertNull(MoveClassifier.resolveLegalBestMove(startBoard, "e7e5")) // Black move on White's turn
        assertNull(MoveClassifier.resolveLegalBestMove(startBoard, "e2e5")) // Illegal pawn jump
        assertNull(MoveClassifier.resolveLegalBestMove(startBoard, "(none)"))
        assertNull(MoveClassifier.resolveLegalBestMove(startBoard, null))

        // 2. Castling validation
        val castleBoard = Board().apply {
            loadFromFen("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1")
        }
        val castle = MoveClassifier.resolveLegalBestMove(castleBoard, "e1g1")
        assertNotNull(castle)
        assertEquals("e1g1", NearbyProtocol.toUci(castle!!))

        // 3. Pawn promotion validation
        val promoBoard = Board().apply {
            loadFromFen("7k/4P3/8/8/8/8/8/4K3 w - - 0 1")
        }
        val promo = MoveClassifier.resolveLegalBestMove(promoBoard, "e7e8q")
        assertNotNull(promo)
        assertEquals("e7e8q", NearbyProtocol.toUci(promo!!))
        assertNull(MoveClassifier.resolveLegalBestMove(promoBoard, "e7e8")) // Missing promotion piece
    }
}
