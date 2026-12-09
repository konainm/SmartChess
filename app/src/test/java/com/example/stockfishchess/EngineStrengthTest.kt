package com.example.stockfishchess

import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.EngineStrength
import com.example.stockfishchess.game.EngineStrengthTier
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.SavedGame
import com.example.stockfishchess.game.SavedGamesCodec
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineStrengthTest {

    @Test
    fun equalSpaceStepBoundariesMatchExpectedCalibration() {
        assertEquals(200, EngineStrength.stepToElo(0))
        assertEquals(EngineStrengthTier.MINIMUM, EngineStrength.tierForStep(0))
        assertEquals("Minimum", EngineStrength.formatLabel(200))
        assertEquals("Minimum", EngineStrength.formatCompactLabel(200))

        assertEquals(EngineStrengthTier.BEGINNER, EngineStrength.tierForStep(1))
        assertEquals("Beginner", EngineStrength.formatLabel(EngineStrength.stepToElo(1)))

        assertEquals(759, EngineStrength.stepToElo(9))
        assertEquals(EngineStrengthTier.BEGINNER, EngineStrength.tierForStep(9))

        assertEquals(760, EngineStrength.stepToElo(10))
        assertEquals(EngineStrengthTier.NOVICE, EngineStrength.tierForStep(10))

        assertEquals(1319, EngineStrength.stepToElo(19))
        assertEquals(EngineStrengthTier.NOVICE, EngineStrength.tierForStep(19))

        // Intermediate begins right at Stockfish 19's lowest native UCI_Elo (1320)
        assertEquals(1320, EngineStrength.stepToElo(20))
        assertEquals(EngineStrengthTier.INTERMEDIATE, EngineStrength.tierForStep(20))

        assertEquals(1788, EngineStrength.stepToElo(30))
        assertEquals(EngineStrengthTier.ADVANCED, EngineStrength.tierForStep(30))

        assertEquals(2256, EngineStrength.stepToElo(40))
        assertEquals(EngineStrengthTier.MASTER, EngineStrength.tierForStep(40))

        assertEquals(2724, EngineStrength.stepToElo(50))
        assertEquals(EngineStrengthTier.GRANDMASTER, EngineStrength.tierForStep(50))

        assertEquals(3190, EngineStrength.stepToElo(59))
        assertEquals(EngineStrengthTier.GRANDMASTER, EngineStrength.tierForStep(59))

        assertEquals(3650, EngineStrength.stepToElo(60))
        assertEquals(EngineStrengthTier.MAX, EngineStrength.tierForStep(60))
    }

    @Test
    fun stepToEloIsStrictlyIncreasingAndRoundTripsLosslessly() {
        var prev = -1
        for (step in 0..EngineStrength.MAX_STEP) {
            val elo = EngineStrength.stepToElo(step)
            assertTrue("Expected step $step ($elo) > previous ($prev)", elo > prev)
            assertEquals("Round-trip failed for step $step (elo=$elo)", step, EngineStrength.eloToStep(elo))
            assertEquals(EngineStrength.tierForStep(step), EngineStrength.tierForElo(elo))
            prev = elo
        }
    }

    @Test
    fun labelsNeverExposeNumericEloExceptAtMax() {
        val digitRegex = Regex("\\d")
        for (elo in 100..3649 step 17) {
            val full = EngineStrength.formatLabel(elo)
            val compact = EngineStrength.formatCompactLabel(elo)
            assertFalse("Unexpected digit in full label '$full' for elo=$elo", digitRegex.containsMatchIn(full))
            assertFalse("Unexpected digit in compact label '$compact' for elo=$elo", digitRegex.containsMatchIn(compact))
        }
        assertEquals("3650 ELO (Max)", EngineStrength.formatLabel(3650))
        assertEquals("3650 ELO", EngineStrength.formatCompactLabel(3650))
        assertEquals("3650 ELO (Max)", EngineStrength.formatLabel(4000))
    }

    @Test
    fun savedGamesCodecPreservesBeginner200Elo() {
        val beginnerGame = SavedGame(
            id = "beginner-200",
            title = "vs Stockfish (Beginner)",
            savedAtMs = 1_765_000_200_000L,
            mode = GameMode.ONE_PLAYER,
            playerSide = Side.WHITE,
            engineElo = 200,
            timeMinutes = 0,
            whiteTimeMs = 0L,
            blackTimeMs = 0L,
            initialFen = Constants.startStandardFENPosition,
            uciMoves = listOf("e2e4", "e7e5"),
            resultTag = "*",
            statusSummary = "1 move • White to move",
            allowHints = true,
            pieceOrientation = BoardPieceOrientation.FACE_WHITE,
            whitePlayerName = "White",
            blackPlayerName = "Stockfish 19 (Beginner)"
        )
        val encoded = SavedGamesCodec.encode(listOf(beginnerGame))
        val decoded = SavedGamesCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(200, decoded.first().engineElo)
        assertEquals("vs Stockfish (Beginner)", decoded.first().title)
    }
}
