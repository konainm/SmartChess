package com.example.stockfishchess

import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.SavedGame
import com.example.stockfishchess.game.SavedGamesCodec
import com.example.stockfishchess.game.TimeControls
import com.example.stockfishchess.game.TimerManager
import com.example.stockfishchess.nearby.NearbyMessage
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeControlTest {

    @Test
    fun presetsMatchRequestedBulletBlitzRapidAndUnlimited() {
        assertEquals(
            listOf(Triple(1, 0, "1 min"), Triple(1, 1, "1 + 1"), Triple(2, 1, "2 + 1")),
            TimeControls.BULLET.map { Triple(it.minutes, it.incrementSeconds, it.label) }
        )
        assertEquals(
            listOf(Triple(3, 0, "3 min"), Triple(5, 0, "5 min"), Triple(5, 2, "5 + 2")),
            TimeControls.BLITZ.map { Triple(it.minutes, it.incrementSeconds, it.label) }
        )
        assertEquals(
            listOf(Triple(10, 0, "10 min"), Triple(10, 5, "10 + 5"), Triple(15, 10, "15 + 10")),
            TimeControls.RAPID.map { Triple(it.minutes, it.incrementSeconds, it.label) }
        )
        assertEquals(0, TimeControls.UNLIMITED.minutes)
        assertEquals(0, TimeControls.UNLIMITED.incrementSeconds)
    }

    @Test
    fun incrementAppliesOnlyToSideThatMoved() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val timer = TimerManager(scope)
            timer.start(timeMinutes = 5, incrementSeconds = 2)
            timer.stop()

            assertEquals(300_000L, timer.whiteTimeMs.value)
            assertEquals(300_000L, timer.blackTimeMs.value)

            // White moves -> ONLY White gains +2 seconds; Black stays at 300_000ms
            timer.onMoveCompleted(Side.WHITE)
            assertEquals(302_000L, timer.whiteTimeMs.value)
            assertEquals(300_000L, timer.blackTimeMs.value)

            // Black moves -> ONLY Black gains +2 seconds; White stays at 302_000ms
            timer.onMoveCompleted(Side.BLACK)
            assertEquals(302_000L, timer.whiteTimeMs.value)
            assertEquals(302_000L, timer.blackTimeMs.value)

            // 15 + 10 adds 10 seconds strictly to mover
            timer.start(timeMinutes = 15, incrementSeconds = 10)
            timer.stop()
            timer.onMoveCompleted(Side.WHITE)
            assertEquals(910_000L, timer.whiteTimeMs.value)
            assertEquals(900_000L, timer.blackTimeMs.value)

            // No-increment mode (e.g. 1 min) adds 0
            timer.start(timeMinutes = 1, incrementSeconds = 0)
            timer.stop()
            timer.onMoveCompleted(Side.WHITE)
            assertEquals(60_000L, timer.whiteTimeMs.value)
            assertEquals(60_000L, timer.blackTimeMs.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun nearbyProtocolAndSavedGamesPreserveIncrementAndBackwardsCompat() {
        val start = NearbyMessage.StartGame(
            timeMinutes = 15,
            guestColor = Side.BLACK,
            hostName = "Host",
            allowHints = true,
            timeIncrementSeconds = 10
        )
        assertEquals(start, NearbyProtocol.decode(NearbyProtocol.encode(start)))

        val rematch = NearbyMessage.AcceptRematch(
            guestColor = Side.WHITE,
            timeMinutes = 5,
            allowHints = false,
            timeIncrementSeconds = 2
        )
        assertEquals(rematch, NearbyProtocol.decode(NearbyProtocol.encode(rematch)))

        // Legacy payload without increment field defaults cleanly to 0
        val legacyStart = NearbyProtocol.decode("V1|START|10|BLACK|Host|0".toByteArray()) as NearbyMessage.StartGame
        assertEquals(0, legacyStart.timeIncrementSeconds)

        val saved = SavedGame(
            id = "inc-1",
            title = "Blitz 5+2",
            savedAtMs = 1700000000000L,
            mode = GameMode.ONE_PLAYER,
            playerSide = Side.WHITE,
            engineElo = 1800,
            timeMinutes = 5,
            timeIncrementSeconds = 2,
            whiteTimeMs = 298_000L,
            blackTimeMs = 301_000L,
            initialFen = Constants.startStandardFENPosition,
            uciMoves = listOf("e2e4", "e7e5"),
            resultTag = "*",
            statusSummary = "2 moves",
            allowHints = true,
            pieceOrientation = BoardPieceOrientation.FACE_WHITE,
            whitePlayerName = "White",
            blackPlayerName = "Engine"
        )
        val decoded = SavedGamesCodec.decode(SavedGamesCodec.encode(listOf(saved)))
        assertEquals(1, decoded.size)
        assertEquals(5, decoded.first().timeMinutes)
        assertEquals(2, decoded.first().timeIncrementSeconds)
    }
}
