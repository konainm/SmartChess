package com.example.stockfishchess

import com.example.stockfishchess.engine.EngineEvaluation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineEvaluationTest {
    @Test
    fun flipsScoreSignWhenBlackIsToMove() {
        val whiteToMove = EngineEvaluation.parseNativeScore("cp:150", isBlackToMove = false)!!
        assertEquals(150, whiteToMove.whiteCentipawns)
        assertEquals("+1.5", whiteToMove.formattedLabel())
        assertTrue(whiteToMove.isWhiteAhead())
        assertTrue(whiteToMove.whiteAdvantageFraction() > 0.5f)

        val blackToMove = EngineEvaluation.parseNativeScore("cp:150", isBlackToMove = true)!!
        assertEquals(-150, blackToMove.whiteCentipawns)
        assertEquals("-1.5", blackToMove.formattedLabel())
        assertFalse(blackToMove.isWhiteAhead())
        assertTrue(blackToMove.whiteAdvantageFraction() < 0.5f)
    }

    @Test
    fun formatsMateAndEqualPositions() {
        val equal = EngineEvaluation(whiteCentipawns = 0)
        assertEquals("0.0", equal.formattedLabel())
        assertEquals(0.5f, equal.whiteAdvantageFraction(), 0.001f)

        val whiteMate = EngineEvaluation.parseNativeScore("mate:3", isBlackToMove = false)!!
        assertEquals("M3", whiteMate.formattedLabel())
        assertEquals(1f, whiteMate.whiteAdvantageFraction(), 0.001f)

        val blackMate = EngineEvaluation.parseNativeScore("mate:2", isBlackToMove = true)!!
        assertEquals("-M2", blackMate.formattedLabel())
        assertEquals(0f, blackMate.whiteAdvantageFraction(), 0.001f)
    }
}
