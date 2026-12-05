package com.example.stockfishchess

import com.example.stockfishchess.game.FenValidator
import com.example.stockfishchess.game.PgnImporter
import com.example.stockfishchess.nearby.NearbyMessage
import com.example.stockfishchess.nearby.NearbyProtocol
import com.example.stockfishchess.utils.PgnExporter
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningTest {
    @Test
    fun fenValidatorAcceptsStandardAndValidCustomFens() {
        assertNull(FenValidator.validate(Constants.startStandardFENPosition))
        assertNull(FenValidator.validate("4k3/P7/8/8/8/8/8/4K3 w - - 0 1"))
        assertNull(FenValidator.validate("r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3"))
    }

    @Test
    fun fenValidatorRejectsIllegalAndInjectedFens() {
        assertNotNull(FenValidator.validate(""))
        assertNotNull(FenValidator.validate("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1\nquit"))
        // Pawn on rank 8
        assertNotNull(FenValidator.validate("P3k3/8/8/8/8/8/8/4K3 w - - 0 1"))
        // Pawn on rank 1
        assertNotNull(FenValidator.validate("4k3/8/8/8/8/8/8/p3K3 w - - 0 1"))
        // Adjacent kings
        assertNotNull(FenValidator.validate("8/8/8/3kK3/8/8/8/8 w - - 0 1"))
        // Missing black king
        assertNotNull(FenValidator.validate("8/8/8/8/8/8/8/4K3 w - - 0 1"))
        // Side not to move already in check (White to move, Black king attacked by White rook)
        assertNotNull(FenValidator.validate("4k3/4R3/8/8/8/8/8/4K3 w - - 0 1"))
        // Oversized FEN
        assertNotNull(FenValidator.validate("a".repeat(200)))
    }

    @Test
    fun customSetupClearedBoardProducesValidNormalizedFen() {
        val board = com.github.bhlangonijr.chesslib.Board().apply { clear() }
        board.setPiece(com.github.bhlangonijr.chesslib.Piece.WHITE_KING, com.github.bhlangonijr.chesslib.Square.E1)
        board.setPiece(com.github.bhlangonijr.chesslib.Piece.BLACK_KING, com.github.bhlangonijr.chesslib.Square.E8)
        board.setPiece(com.github.bhlangonijr.chesslib.Piece.WHITE_ROOK, com.github.bhlangonijr.chesslib.Square.A1)

        assertNull(com.example.stockfishchess.ui.screens.validateStartPosition(board, Side.WHITE))
        val fen = com.example.stockfishchess.ui.screens.buildCustomSetupFen(board, Side.WHITE)
        assertTrue(fen.endsWith(" w - - 0 1"))
    }

    @Test
    fun pgnImporterRejectsOversizedAndMaliciousTagsInLinearTime() {
        val oversized = "1. e4 e5 ".repeat(40_000)
        assertTrue(PgnImporter.parseToSavedGame(oversized).isFailure)

        // Long unclosed quote tag must not trigger regex StackOverflowError or exponential backtracking
        val evilTag = "[Event \"" + "A".repeat(30_000) + "\n1. e4 e5"
        val result = PgnImporter.parseToSavedGame(evilTag)
        assertTrue(result.isFailure || result.getOrNull() != null)

        // Illegal FEN header in PGN is rejected
        val badFenPgn = """
            [FEN "P3k3/8/8/8/8/8/8/4K3 w - - 0 1"]
            1. e4
        """.trimIndent()
        assertTrue(PgnImporter.parseToSavedGame(badFenPgn).isFailure)
    }

    @Test
    fun pgnExporterSanitizesPathTraversalAndDotfilesAndEnforcesOneTimeTokens() {
        assertEquals("SmartChess_Game.pgn", PgnExporter.sanitizeFileName(".."))
        assertEquals("SmartChess_Game.pgn", PgnExporter.sanitizeFileName(".pgn"))
        assertEquals("etc_passwd.pgn", PgnExporter.sanitizeFileName("../../etc/passwd"))
        assertEquals("My_Game.pgn", PgnExporter.sanitizeFileName("  My Game  "))

        val token = PgnExporter.registerPendingSave("1. e4 e5 *", "Test Match")
        assertTrue(token.length == 32)
        // Forged token rejected
        assertNull(PgnExporter.consumePendingSave("0".repeat(32)))
        // Valid token consumed exactly once
        val consumed = PgnExporter.consumePendingSave(token)
        assertNotNull(consumed)
        assertEquals("1. e4 e5 *", consumed!!.content)
        assertEquals("Test_Match.pgn", consumed.fileName)
        // Replay rejected
        assertNull(PgnExporter.consumePendingSave(token))
    }

    @Test
    fun nearbyProtocolEnforcesPayloadBoundsAndStrictUciPromotions() {
        val huge = ByteArray(NearbyProtocol.MAX_PAYLOAD_BYTES + 1) { 'A'.code.toByte() }
        assertNull(NearbyProtocol.decode(huge))

        // Invalid 5th promotion character must return null (not silently drop promotion)
        assertNull(NearbyProtocol.parseUciMove("e7e8x", Side.WHITE))
        assertNull(NearbyProtocol.parseUciMove("e2e4qq", Side.WHITE))

        // Extreme timeMinutes clamped cleanly (no 32-bit Int overflow downstream)
        val start = NearbyProtocol.decode("V1|START|999999|WHITE|Host|0".toByteArray())
            as NearbyMessage.StartGame
        assertEquals(NearbyProtocol.MAX_TIME_MINUTES, start.timeMinutes)
        assertFalse(start.allowHints)
    }
}
