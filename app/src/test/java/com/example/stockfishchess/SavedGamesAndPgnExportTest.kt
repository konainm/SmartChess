package com.example.stockfishchess

import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.PgnFormatter
import com.example.stockfishchess.game.SavedGame
import com.example.stockfishchess.game.SavedGamesCodec
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedGamesAndPgnExportTest {
    @Test
    fun savedGamesCodecRoundTripsAllFieldsAndSpecialChars() {
        val g1 = SavedGame(
            id = "id-1",
            title = "Queen Sac | Best\\Game",
            savedAtMs = 1_765_000_000_000L,
            mode = GameMode.ONE_PLAYER,
            playerSide = Side.WHITE,
            engineElo = 2200,
            timeMinutes = 10,
            whiteTimeMs = 420_000L,
            blackTimeMs = 380_000L,
            initialFen = Constants.startStandardFENPosition,
            uciMoves = listOf("e2e4", "e7e5", "g1f3", "b8c6"),
            resultTag = "*",
            statusSummary = "2 moves • White to move",
            allowHints = true,
            pieceOrientation = BoardPieceOrientation.FACE_WHITE,
            whitePlayerName = "White",
            blackPlayerName = "Stockfish 19 (2200)"
        )
        val g2 = SavedGame(
            id = "id-2",
            title = "Endgame Study",
            savedAtMs = 1_765_000_100_000L,
            mode = GameMode.TWO_PLAYER,
            playerSide = Side.BLACK,
            engineElo = 3650,
            timeMinutes = 0,
            whiteTimeMs = 12_000L,
            blackTimeMs = 15_000L,
            initialFen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1",
            uciMoves = listOf("a7a8q"),
            resultTag = "*",
            statusSummary = "1 move • Black to move",
            allowHints = false,
            pieceOrientation = BoardPieceOrientation.FACE_TO_FACE,
            whitePlayerName = "White",
            blackPlayerName = "Black"
        )

        val encoded = SavedGamesCodec.encode(listOf(g1, g2))
        val decoded = SavedGamesCodec.decode(encoded)

        // Sorted newest first
        assertEquals(listOf(g2, g1), decoded)
    }

    @Test
    fun buildsValidStandardPgnWithSevenTagRoster() {
        val board = Board()
        val moves = listOf(
            Move(Square.E2, Square.E4),
            Move(Square.E7, Square.E5),
            Move(Square.F1, Square.C4),
            Move(Square.B8, Square.C6),
            Move(Square.D1, Square.H5),
            Move(Square.G8, Square.F6),
            Move(Square.H5, Square.F7)
        )
        val records = moves.map { move ->
            val before = board.clone()
            val legal = MoveGenerator.generateLegalMoves(before)
            board.doMove(move)
            PgnFormatter.formatMove(before, move, legal, board)
        }

        val pgn = PgnFormatter.buildStandardPgn(
            records = records,
            whiteName = "Alice",
            blackName = "Bob",
            resultTag = "1-0",
            eventName = "Friendly Match",
            dateMs = 1_765_000_000_000L
        )

        assertTrue(pgn.contains("[Event \"Friendly Match\"]"))
        assertTrue(pgn.contains("[White \"Alice\"]"))
        assertTrue(pgn.contains("[Black \"Bob\"]"))
        assertTrue(pgn.contains("[Result \"1-0\"]"))
        assertFalse(pgn.contains("[SetUp \"1\"]"))
        assertTrue(pgn.contains("1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6 4. Qxf7# 1-0"))
    }

    @Test
    fun buildsCustomFenPgnStartingWithBlackToMove() {
        val customFen = "4k3/8/8/8/8/8/4p3/4K3 b - - 0 42"
        val saved = SavedGame(
            id = "custom-1",
            title = "Black Move Study",
            savedAtMs = 1_765_000_000_000L,
            mode = GameMode.ONE_PLAYER,
            playerSide = Side.BLACK,
            engineElo = 3650,
            timeMinutes = 0,
            whiteTimeMs = 0L,
            blackTimeMs = 0L,
            initialFen = customFen,
            uciMoves = listOf("e8d7"),
            resultTag = "*",
            statusSummary = "1 move • White to move",
            allowHints = true,
            pieceOrientation = BoardPieceOrientation.FACE_WHITE,
            whitePlayerName = "Stockfish 19 (3650)",
            blackPlayerName = "Black"
        )

        val pgn = saved.toStandardPgn()
        assertTrue(pgn.contains("[SetUp \"1\"]"))
        assertTrue(pgn.contains("[FEN \"$customFen\"]"))
        assertTrue(pgn.contains("42... Kd7 *"))
    }
}
