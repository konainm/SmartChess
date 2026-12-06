package com.example.stockfishchess

import com.example.stockfishchess.engine.EngineEvaluation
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
            EngineEvaluation(whiteCentipawns = 25, bestMoveUci = "e2e4", secondWhiteCentipawns = 15),
            EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "e7e5", secondWhiteCentipawns = 35),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "g1f3", secondMateInMovesForWhite = -4),
            EngineEvaluation(whiteCentipawns = 25, bestMoveUci = "b8c6"),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "f1b5", secondWhiteCentipawns = 20)
        )
        val original = GameAnalyzer.computeResult(req, fens, parsedMoves, evals)
        val encoded = GameAnalysisCodec.encode(original)
        assertTrue(encoded.startsWith("GA3;"))

        val decoded = GameAnalysisCodec.decode(encoded, req)
        assertNotNull(decoded)
        assertEquals(evals, decoded!!.evalByPly)
        assertEquals(original.classificationsByPly, decoded.classificationsByPly)

        // Legacy GA1 string auto-upgrades cleanly to the 10-category model & accuracy from saved evals
        val legacyGa1 = "GA1;950,920,0,0;c25:e2e4,c20:e7e5,c30:g1f3,c25:b8c6,c30:f1b5;1=3,2=3,3=3,4=3"
        val decodedLegacy = GameAnalysisCodec.decode(legacyGa1, req)
        assertNotNull(decodedLegacy)
        assertEquals(MoveClassification.BOOK, decodedLegacy!!.classificationsByPly[1])
        assertEquals(100.0, decodedLegacy.whiteAccuracy, 0.01)
    }
}
