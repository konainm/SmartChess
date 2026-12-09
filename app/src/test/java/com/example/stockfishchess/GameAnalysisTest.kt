package com.example.stockfishchess

import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.GameAnalysisCodec
import com.example.stockfishchess.game.GameAnalysisRequest
import com.example.stockfishchess.game.GameAnalyzer
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.game.SavedGame
import com.example.stockfishchess.game.SavedGamesCodec
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameAnalysisTest {

    private val sampleMoves = listOf(
        "e2e4", "e7e5",
        "g1f3", "b8c6",
        "f1c4", "g8f6",
        "d2d3", "f8c5",
        "b1c3", "d7d6",
        "c1e3", "c5b6",
        "d1d2", "h7h6"
    )

    private fun sampleRequest(
        savedGameId: String? = "saved-1",
        moves: List<String> = sampleMoves
    ): GameAnalysisRequest =
        GameAnalysisRequest(
            savedGameId = savedGameId,
            title = "Italian Game",
            whiteName = "Player 1 (White)",
            blackName = "Player 2 (Black)",
            initialFen = Constants.startStandardFENPosition,
            uciMoves = moves,
            resultTag = "1-0",
            statusSummary = "Checkmate! White wins."
        )

    @Test
    fun computeResultCalculatesAccuracyAndMoveCounts() {
        val request = sampleRequest()
        val (fens, moves) = GameAnalyzer.buildPositions(request.initialFen, request.uciMoves)
        assertEquals(sampleMoves.size + 1, fens.size)
        assertEquals(sampleMoves.size, moves.size)

        // White plays accurately (~+30..+45 cp); Black makes a huge blunder on ply 14 (+480 cp for White)
        val evals = listOf(
            EngineEvaluation(whiteCentipawns = 25, bestMoveUci = "e2e4"),
            EngineEvaluation(whiteCentipawns = 25, bestMoveUci = "e7e5"),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "g1f3"),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "b8c6"),
            EngineEvaluation(whiteCentipawns = 35, bestMoveUci = "f1c4"),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "g8f6"),
            EngineEvaluation(whiteCentipawns = 35, bestMoveUci = "d2d3"),
            EngineEvaluation(whiteCentipawns = 30, bestMoveUci = "f8c5"),
            EngineEvaluation(whiteCentipawns = 35, bestMoveUci = "b1c3"),
            EngineEvaluation(whiteCentipawns = 35, bestMoveUci = "d7d6"),
            EngineEvaluation(whiteCentipawns = 40, bestMoveUci = "c1e3"),
            EngineEvaluation(whiteCentipawns = 35, bestMoveUci = "c5b6"),
            EngineEvaluation(whiteCentipawns = 40, bestMoveUci = "d1d2"),
            EngineEvaluation(whiteCentipawns = 40, bestMoveUci = "a7a6"), // Black plays h7h6 instead of best a7a6
            EngineEvaluation(whiteCentipawns = 480, bestMoveUci = "c4f7") // Black's last move drops badly
        )

        val result = GameAnalyzer.computeResult(request, fens, moves, evals)

        assertTrue("White accuracy should be high (${result.whiteAccuracy})", result.whiteAccuracy > 90.0)
        assertTrue(
            "Black accuracy (${result.blackAccuracy}) should be lower than White (${result.whiteAccuracy})",
            result.blackAccuracy < result.whiteAccuracy
        )
        assertTrue(
            "Black should have at least one blunder",
            (result.blackCounts[MoveClassification.BLUNDER] ?: 0) >= 1
        )
        // First ply lookup returns exact earliest ply for that side & category, or null when 0
        assertEquals(1, result.firstPlyFor(Side.WHITE, MoveClassification.BOOK))
        assertEquals(2, result.firstPlyFor(Side.BLACK, MoveClassification.BOOK))
        assertEquals(14, result.firstPlyFor(Side.BLACK, MoveClassification.BLUNDER))
        assertNull(result.firstPlyFor(Side.WHITE, MoveClassification.BLUNDER))
    }

    @Test
    fun analysisCodecRoundTripsAllFieldsAndEvalTypes() {
        val request = sampleRequest()
        val (fens, moves) = GameAnalyzer.buildPositions(request.initialFen, request.uciMoves)
        val evals = listOf(
            EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "e2e4"),
            EngineEvaluation(whiteCentipawns = 15, bestMoveUci = "e7e5"),
            EngineEvaluation(whiteCentipawns = -40, bestMoveUci = "g1f3"),
            EngineEvaluation(whiteCentipawns = 120, bestMoveUci = "b8c6"),
            EngineEvaluation(whiteCentipawns = 5, bestMoveUci = "f1c4"),
            EngineEvaluation(whiteCentipawns = 310, bestMoveUci = "g8f6"),
            EngineEvaluation(whiteCentipawns = 300, bestMoveUci = "d2d3"),
            EngineEvaluation(whiteCentipawns = 280, bestMoveUci = "f8c5"),
            EngineEvaluation(whiteCentipawns = 260, bestMoveUci = "b1c3"),
            EngineEvaluation(whiteCentipawns = 250, bestMoveUci = "d7d6"),
            EngineEvaluation(whiteCentipawns = 240, bestMoveUci = "c1e3"),
            EngineEvaluation(mateInMovesForWhite = 4, bestMoveUci = "c5b6"),
            EngineEvaluation(mateInMovesForWhite = -2, bestMoveUci = "d1d2"),
            EngineEvaluation(isTerminalBlackWin = true),
            EngineEvaluation(isTerminalWhiteWin = true)
        )

        val original = GameAnalyzer.computeResult(request, fens, moves, evals)
        val encoded = GameAnalysisCodec.encode(original)
        assertTrue("Encoded string must be pipe-free for SavedGamesCodec", !encoded.contains('|'))

        val decoded = GameAnalysisCodec.decode(encoded, request)
        assertNotNull(decoded)
        decoded!!

        assertEquals(original.whiteAccuracy, decoded.whiteAccuracy, 0.01)
        assertEquals(original.blackAccuracy, decoded.blackAccuracy, 0.01)
        assertEquals(original.evalByPly, decoded.evalByPly)
        assertEquals(original.classificationsByPly, decoded.classificationsByPly)
        assertEquals(original.whiteCounts, decoded.whiteCounts)
        assertEquals(original.blackCounts, decoded.blackCounts)
        assertEquals(original.toEvalCache(), decoded.toEvalCache())
    }

    @Test
    fun analysisCodecRejectsMalformedOrMismatchedPayload() {
        val request = sampleRequest()
        assertNull(GameAnalysisCodec.decode(null, request))
        assertNull(GameAnalysisCodec.decode("", request))
        assertNull(GameAnalysisCodec.decode("BAD;1,2,3,4;c0;", request))
        assertNull(GameAnalysisCodec.decode("GA1;850,800,1500,1400;c0,c10;", request))
    }

    @Test
    fun savedGamesCodecPersistsAnalysisDataAndKeepsLegacyCompatibility() {
        val request = sampleRequest(savedGameId = "game-42")
        val (fens, moves) = GameAnalyzer.buildPositions(request.initialFen, request.uciMoves)
        val evals = List(fens.size) { idx -> EngineEvaluation(whiteCentipawns = idx * 10, bestMoveUci = "e2e4") }
        val result = GameAnalyzer.computeResult(request, fens, moves, evals)
        val encodedAnalysis = GameAnalysisCodec.encode(result)

        val analyzedGame = SavedGame(
            id = "game-42",
            title = "Analyzed Game",
            savedAtMs = 1_700_000_000_000L,
            mode = GameMode.ONE_PLAYER,
            playerSide = Side.WHITE,
            engineElo = 1800,
            timeMinutes = 5,
            timeIncrementSeconds = 2,
            whiteTimeMs = 240_000L,
            blackTimeMs = 210_000L,
            initialFen = Constants.startStandardFENPosition,
            uciMoves = sampleMoves,
            resultTag = "1-0",
            statusSummary = "Checkmate! White wins.",
            allowHints = true,
            pieceOrientation = BoardPieceOrientation.FACE_WHITE,
            whitePlayerName = "You (White)",
            blackPlayerName = "Engine (Black)",
            isImportedPgn = false,
            playedDate = "2026.12.05",
            analysisData = encodedAnalysis
        )

        val unanalyzedGame = analyzedGame.copy(id = "game-43", title = "Fresh Game", analysisData = null)

        val encodedStore = SavedGamesCodec.encode(listOf(analyzedGame, unanalyzedGame))
        val decodedStore = SavedGamesCodec.decode(encodedStore)

        assertEquals(2, decodedStore.size)
        assertEquals(encodedAnalysis, decodedStore[0].analysisData)
        assertNull(decodedStore[1].analysisData)

        val rehydrated = GameAnalysisCodec.decode(decodedStore[0].analysisData, request)
        assertNotNull(rehydrated)
        assertEquals(result.whiteAccuracy, rehydrated!!.whiteAccuracy, 0.01)
        assertEquals(result.blackAccuracy, rehydrated.blackAccuracy, 0.01)
    }

    @Test
    fun partitionAnalysisChunksIsDeviceIndependentAndCoversAllPlies() {
        // 80 non-terminal plies + 1 terminal checkmate ply -> always 4 balanced chunks of 20 non-terminal plies
        val longGame = BooleanArray(81) { it == 80 }
        val longChunks = GameAnalyzer.partitionAnalysisChunks(longGame)
        assertEquals(4, longChunks.size)
        assertEquals(listOf(0..19, 20..39, 40..59, 60..80), longChunks)
        assertEquals((0..80).toList(), longChunks.flatten())

        // Short games scale down cleanly while still covering every ply contiguously
        val tinyGame = BooleanArray(7) { it == 6 } // 6 non-terminal -> 1 chunk
        assertEquals(listOf(0..6), GameAnalyzer.partitionAnalysisChunks(tinyGame))

        val shortGame = BooleanArray(13) { it == 12 } // 12 non-terminal -> 2 chunks of 6
        assertEquals(listOf(0..5, 6..12), GameAnalyzer.partitionAnalysisChunks(shortGame))

        val mediumGame = BooleanArray(19) { it == 18 } // 18 non-terminal -> 3 chunks of 6
        assertEquals(listOf(0..5, 6..11, 12..18), GameAnalyzer.partitionAnalysisChunks(mediumGame))

        // All-terminal or empty returns empty list
        assertTrue(GameAnalyzer.partitionAnalysisChunks(BooleanArray(0)).isEmpty())
        assertTrue(GameAnalyzer.partitionAnalysisChunks(booleanArrayOf(true, true)).isEmpty())
    }
}
