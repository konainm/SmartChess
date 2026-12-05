package com.example.stockfishchess

import com.example.stockfishchess.game.PgnImporter
import com.example.stockfishchess.game.SavedGamesCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnImporterTest {
    @Test
    fun parsesAnnotatedInternetPgnWithCommentsVariationsAndClocks() {
        val rawPgn = """
            [Event "FIDE World Championship"]
            [Site "New York, USA"]
            [Date "2016.11.30"]
            [White "Carlsen, Magnus"]
            [Black "Karjakin, Sergey"]
            [Result "1-0"]

            1. e4 {[%clk 0:09:58]} e5 $1 2. Nf3 Nc6 3. Bc4 (3. Bb5 a6 (3... Nf6 4. O-O) 4. Ba4) Nf6 4. O-O Bc5 5. d3 O-O 1-0
        """.trimIndent()

        val result = PgnImporter.parseToSavedGame(rawPgn)
        assertTrue("Expected success, got: ${result.exceptionOrNull()}", result.isSuccess)
        val saved = result.getOrThrow()

        assertTrue(saved.isImportedPgn)
        assertEquals("Carlsen, Magnus vs Karjakin, Sergey", saved.title)
        assertEquals("Carlsen, Magnus", saved.whitePlayerName)
        assertEquals("Karjakin, Sergey", saved.blackPlayerName)
        assertEquals("1-0", saved.resultTag)
        assertEquals(
            listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "e1g1", "f8c5", "d2d3", "e8g8"),
            saved.uciMoves
        )

        // Verify persistence round-trip preserves isImportedPgn
        val decoded = SavedGamesCodec.decode(SavedGamesCodec.encode(listOf(saved)))
        assertEquals(1, decoded.size)
        assertTrue(decoded.first().isImportedPgn)
    }

    @Test
    fun parsesBareMovetextAndPromotionsAndZeroCastling() {
        val bare = "1.e4 d5 2.exd5 Qxd5 3.Nc3 Qa5 4.d4 c6 5.Nf3 Bg4 6.Bd2 Nd7 7.Qe2 0-0-0"
        val result = PgnImporter.parseToSavedGame(bare, customTitle = "Scandinavian Line")
        assertTrue("Expected success, got: ${result.exceptionOrNull()}", result.isSuccess)
        val saved = result.getOrThrow()
        assertEquals("Scandinavian Line", saved.title)
        assertEquals(14, saved.uciMoves.size)
        assertEquals("e8c8", saved.uciMoves.last())
    }

    @Test
    fun parsesCustomFenPgnAndRejectsBrokenMoves() {
        val customPgn = """
            [SetUp "1"]
            [FEN "4k3/P7/8/8/8/8/8/4K3 w - - 0 1"]
            1. a8=Q+ Kd7
        """.trimIndent()
        val parsed = PgnImporter.parseToSavedGame(customPgn)
        assertTrue(parsed.isSuccess)
        assertEquals(listOf("a7a8q", "e8d7"), parsed.getOrThrow().uciMoves)

        val broken = PgnImporter.parseToSavedGame("1. e4 e5 2. Qh9")
        assertFalse(broken.isSuccess)
    }
}
