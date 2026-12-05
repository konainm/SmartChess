package com.example.stockfishchess

import com.example.stockfishchess.nearby.NearbyMessage
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearbyProtocolTest {
    @Test
    fun roundTripsStartGameAndSanitizesControlCharsInHostName() {
        val original = NearbyMessage.StartGame(
            timeMinutes = 10,
            guestColor = Side.BLACK,
            hostName = "Alex | Pixel\\10\nPro",
            allowHints = true
        )
        val encoded = NearbyProtocol.encode(original)
        val decoded = NearbyProtocol.decode(encoded)
        assertEquals(
            original.copy(hostName = "Alex | Pixel\\10 Pro"),
            decoded
        )
    }

    @Test
    fun roundTripsMoveMadeAndSimpleControlMessages() {
        val messages = listOf(
            NearbyMessage.MoveMade(uci = "e2e4", moveNumber = 1, whiteTimeMs = 598_200L, blackTimeMs = 600_000L),
            NearbyMessage.MoveMade(uci = "e7e8q", moveNumber = 45, whiteTimeMs = 12_000L, blackTimeMs = 34_500L),
            NearbyMessage.Resign,
            NearbyMessage.OfferDraw,
            NearbyMessage.AcceptDraw,
            NearbyMessage.DeclineDraw,
            NearbyMessage.RequestRematch,
            NearbyMessage.AcceptRematch(guestColor = Side.WHITE, timeMinutes = 5, allowHints = true),
            NearbyMessage.AcceptRematch(guestColor = Side.BLACK, timeMinutes = 0, allowHints = false),
            NearbyMessage.DeclineRematch,
            NearbyMessage.Leave
        )
        messages.forEach { msg ->
            assertEquals(msg, NearbyProtocol.decode(NearbyProtocol.encode(msg)))
        }
    }

    @Test
    fun rejectsMalformedOrUnknownPayloads() {
        assertNull(NearbyProtocol.decode(ByteArray(0)))
        assertNull(NearbyProtocol.decode("V2|RESIGN".toByteArray()))
        assertNull(NearbyProtocol.decode("V1|UNKNOWN".toByteArray()))
        assertNull(NearbyProtocol.decode("V1|MOVE|e2|1|100|100".toByteArray()))
        assertNull(NearbyProtocol.decode("V1|MOVE|e2e4|0|100|100".toByteArray()))
        assertNull(NearbyProtocol.decode("V1|START|abc|WHITE|Host".toByteArray()))
    }

    @Test
    fun parsesNormalAndPromotionUciMoves() {
        val normal = NearbyProtocol.parseUciMove("e2e4", Side.WHITE)
        assertEquals(Move(Square.E2, Square.E4), normal)
        assertEquals("e2e4", NearbyProtocol.toUci(normal!!))

        val whitePromo = NearbyProtocol.parseUciMove("a7a8q", Side.WHITE)
        assertEquals(Move(Square.A7, Square.A8, Piece.WHITE_QUEEN), whitePromo)
        assertEquals("a7a8q", NearbyProtocol.toUci(whitePromo!!))

        val blackPromo = NearbyProtocol.parseUciMove("h2h1n", Side.BLACK)
        assertEquals(Move(Square.H2, Square.H1, Piece.BLACK_KNIGHT), blackPromo)
        assertEquals("h2h1n", NearbyProtocol.toUci(blackPromo!!))

        assertNull(NearbyProtocol.parseUciMove("z9z9", Side.WHITE))
    }
}
