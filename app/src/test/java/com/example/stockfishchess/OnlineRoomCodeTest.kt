package com.example.stockfishchess

import androidx.compose.ui.text.AnnotatedString
import com.example.stockfishchess.nearby.NearbyMessage
import com.example.stockfishchess.nearby.NearbyProtocol
import com.example.stockfishchess.online.OnlineConnectionManager
import com.example.stockfishchess.ui.screens.RoomCodeVisualTransformation
import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class OnlineRoomCodeTest {

    @Test
    fun generateRoomCodeProducesValidSixCharUnambiguousCode() {
        repeat(50) {
            val code = OnlineConnectionManager.generateRoomCode()
            assertEquals(6, code.length)
            assertTrue(OnlineConnectionManager.isValidRoomCode(code))
            assertFalse(code.contains('0'))
            assertFalse(code.contains('1'))
            assertFalse(code.contains('I'))
            assertFalse(code.contains('O'))
        }
    }

    @Test
    fun normalizeAndFormatRoomCodeHandlesHyphensSpacesAndCase() {
        assertEquals("ABC234", OnlineConnectionManager.normalizeRoomCode("abc-234"))
        assertEquals("ABC234", OnlineConnectionManager.normalizeRoomCode("  a b c 2 3 4  "))
        assertEquals("ABC-234", OnlineConnectionManager.formatRoomCode("abc234"))
        assertEquals("ABC", OnlineConnectionManager.formatRoomCode("abc"))
        assertTrue(OnlineConnectionManager.isValidRoomCode("abc-234"))
        assertFalse(OnlineConnectionManager.isValidRoomCode("abc-23"))
        assertFalse(OnlineConnectionManager.isValidRoomCode("O0I123"))
    }

    @Test
    fun roomCodeVisualTransformationMapsCursorOffsetsAcrossAutoDash() {
        val short = RoomCodeVisualTransformation.filter(AnnotatedString("ABC"))
        assertEquals("ABC", short.text.text)
        for (i in 0..3) {
            assertEquals(i, short.offsetMapping.originalToTransformed(i))
            assertEquals(i, short.offsetMapping.transformedToOriginal(i))
        }

        val full = RoomCodeVisualTransformation.filter(AnnotatedString("ABC234"))
        assertEquals("ABC-234", full.text.text)
        // Original indices 0..6 -> Transformed indices 0,1,2,3,5,6,7
        assertEquals(0, full.offsetMapping.originalToTransformed(0))
        assertEquals(3, full.offsetMapping.originalToTransformed(3))
        assertEquals(5, full.offsetMapping.originalToTransformed(4))
        assertEquals(6, full.offsetMapping.originalToTransformed(5))
        assertEquals(7, full.offsetMapping.originalToTransformed(6))
        // Transformed indices 0..7 -> Original indices 0,1,2,3,3,4,5,6
        assertEquals(0, full.offsetMapping.transformedToOriginal(0))
        assertEquals(3, full.offsetMapping.transformedToOriginal(3))
        assertEquals(3, full.offsetMapping.transformedToOriginal(4))
        assertEquals(4, full.offsetMapping.transformedToOriginal(5))
        assertEquals(5, full.offsetMapping.transformedToOriginal(6))
        assertEquals(6, full.offsetMapping.transformedToOriginal(7))
    }

    @Test
    fun allEncodedProtocolMessagesSatisfyFirebaseDatabaseRuleConstraints() {
        val payloadRegex = Regex("^V1\\|[A-Z_]+(\\|.*)?$")
        val messages = listOf(
            NearbyMessage.StartGame(180, Side.BLACK, "Konain", true, 180),
            NearbyMessage.StartGame(180, Side.BLACK, "Player|Name\\With/Max24!!", true, 180),
            NearbyMessage.MoveMade("e7e8q", 2000, 10_800_000L, 10_800_000L),
            NearbyMessage.MoveMade("e7e8r", 50, 600_000L, 600_000L),
            NearbyMessage.MoveMade("e7e8n", 51, 600_000L, 600_000L),
            NearbyMessage.Resign,
            NearbyMessage.OfferDraw,
            NearbyMessage.AcceptDraw,
            NearbyMessage.DeclineDraw,
            NearbyMessage.RequestRematch,
            NearbyMessage.AcceptRematch(Side.WHITE, 180, true, 180),
            NearbyMessage.DeclineRematch,
            NearbyMessage.Leave
        )
        messages.forEach { msg ->
            val encoded = String(NearbyProtocol.encode(msg), StandardCharsets.UTF_8)
            assertTrue("Length out of bounds for $encoded", encoded.length in 5..256)
            assertFalse("Unexpected newline in $encoded", encoded.contains('\n') || encoded.contains('\r'))
            assertTrue("Regex rejected valid payload: $encoded", payloadRegex.matches(encoded))
        }
    }
}
