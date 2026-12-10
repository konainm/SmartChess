package com.example.stockfishchess

import com.example.stockfishchess.game.BundledGames
import com.example.stockfishchess.game.PgnImporter
import com.example.stockfishchess.game.SavedGamesCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

class BundledGamesTest {

    private fun readBundledAsset(assetPath: String): String {
        val candidates = listOf(
            File("src/main/assets/$assetPath"),
            File("app/src/main/assets/$assetPath")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Bundled asset not found for $assetPath (cwd=${File(".").absolutePath})")
        return file.readText(StandardCharsets.UTF_8)
    }

    @Test
    fun bundledShowcasePgnParsesCleanlyWithAllMovesAndMetadata() {
        val spec = BundledGames.ENTRIES.first()
        val rawPgn = readBundledAsset(spec.assetPath)
        val parsed = PgnImporter.parseToSavedGame(rawPgn).getOrThrow()

        assertEquals("Chess.com (Maximum 3200) vs Smart Chess (3650)", parsed.title)
        assertEquals("Chess.com (Maximum 3200)", parsed.whitePlayerName)
        assertEquals("Smart Chess (3650)", parsed.blackPlayerName)
        assertEquals("0-1", parsed.resultTag)
        assertEquals("Dec 6, 2026", parsed.playedDate)
        assertEquals(118, parsed.uciMoves.size) // 59 full moves, ends on 59... Qh4#
        assertEquals("g3h4", parsed.uciMoves.last())
        assertTrue(parsed.isImportedPgn)
        assertTrue(parsed.statusSummary.startsWith("Checkmate! Black wins"))

        // Verify SavedGamesCodec round-trips cleanly
        val rehydrated = SavedGamesCodec.decode(SavedGamesCodec.encode(listOf(parsed)))
        assertEquals(1, rehydrated.size)
        assertEquals(parsed, rehydrated.first())
    }

    @Test
    fun seedsOnceOnFreshInstallAndRespectsUserDeletion() {
        val (seededGames, didSeed) = BundledGames.seedIfNeeded(
            existingGames = emptyList(),
            alreadySeeded = false,
            loadPgn = ::readBundledAsset,
            nowMs = 1_796_876_600_000L
        )
        assertTrue(didSeed)
        assertEquals(1, seededGames.size)
        assertEquals(BundledGames.ENTRIES.first().stableId, seededGames.first().id)

        // Simulate user deleting the bundled game, then restarting the app (alreadySeeded = true)
        val (afterDeleteRestart, didReseed) = BundledGames.seedIfNeeded(
            existingGames = emptyList(),
            alreadySeeded = true,
            loadPgn = ::readBundledAsset,
            nowMs = 1_796_876_700_000L
        )
        assertFalse(didReseed)
        assertTrue(afterDeleteRestart.isEmpty())
    }

    @Test
    fun doesNotDuplicateIfUserAlreadyImportedSameGameBeforeUpgrade() {
        val spec = BundledGames.ENTRIES.first()
        val previouslyImported = PgnImporter.parseToSavedGame(readBundledAsset(spec.assetPath))
            .getOrThrow()
            .copy(id = "user-manual-import-id")

        val (merged, didSeed) = BundledGames.seedIfNeeded(
            existingGames = listOf(previouslyImported),
            alreadySeeded = false,
            loadPgn = ::readBundledAsset,
            nowMs = 1_796_876_800_000L
        )
        assertFalse(didSeed)
        assertEquals(1, merged.size)
        assertEquals("user-manual-import-id", merged.first().id)
    }
}
