package com.example.stockfishchess

import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.game.MoveClassifier
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoveClassificationTest {
    @Test
    fun detectsOpeningBookMoves() {
        val boardBefore = Board()
        val move = Move(Square.E2, Square.E4)
        val boardAfter = boardBefore.clone().apply { doMove(move) }

        val result = MoveClassifier.classify(
            plyIndex = 1,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = listOf("e2e4"),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = move,
            evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "e2e4"),
            evalAfter = EngineEvaluation(whiteCentipawns = 25)
        )
        assertEquals(MoveClassification.BOOK, result)
    }

    @Test
    fun detectsBlunderAndMistakeFromEvalDrop() {
        val boardBefore = Board().apply {
            loadFromFen("r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4")
        }
        val move = Move(Square.D2, Square.D3)
        val boardAfter = boardBefore.clone().apply { doMove(move) }

        val blunder = MoveClassifier.classify(
            plyIndex = 7,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3"),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = move,
            evalBefore = EngineEvaluation(whiteCentipawns = 120, bestMoveUci = "f3g5"),
            evalAfter = EngineEvaluation(whiteCentipawns = -280)
        )
        assertEquals(MoveClassification.BLUNDER, blunder)

        val mistake = MoveClassifier.classify(
            plyIndex = 7,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3"),
            boardBefore = boardBefore,
            boardAfter = boardAfter,
            move = move,
            evalBefore = EngineEvaluation(whiteCentipawns = 120, bestMoveUci = "f3g5"),
            evalAfter = EngineEvaluation(whiteCentipawns = -40)
        )
        assertEquals(MoveClassification.MISTAKE, mistake)
    }

    @Test
    fun detectsBrilliantSacrificeAndSkipsRoutineQuietMoves() {
        // White Bishop sacrifices on f7 (attacked by Black King) while maintaining strong advantage
        val sacBefore = Board().apply {
            loadFromFen("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 0 5")
        }
        val sacMove = Move(Square.C4, Square.F7)
        val sacAfter = sacBefore.clone().apply { doMove(sacMove) }

        val brilliant = MoveClassifier.classify(
            plyIndex = 9,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = List(9) { "a2a3" },
            boardBefore = sacBefore,
            boardAfter = sacAfter,
            move = sacMove,
            evalBefore = EngineEvaluation(whiteCentipawns = 180, bestMoveUci = "c4f7"),
            evalAfter = EngineEvaluation(whiteCentipawns = 210)
        )
        assertEquals(MoveClassification.BRILLIANT, brilliant)

        // Routine quiet non-top move with tiny eval difference -> null (no badge clutter)
        val quietMove = Move(Square.A2, Square.A3)
        val quietAfter = sacBefore.clone().apply { doMove(quietMove) }
        val routine = MoveClassifier.classify(
            plyIndex = 9,
            initialFen = Constants.startStandardFENPosition,
            uciMovesUpToPly = List(9) { "a2a3" },
            boardBefore = sacBefore,
            boardAfter = quietAfter,
            move = quietMove,
            evalBefore = EngineEvaluation(whiteCentipawns = 20, bestMoveUci = "e1g1"),
            evalAfter = EngineEvaluation(whiteCentipawns = 10)
        )
        assertNull(routine)
    }
}
