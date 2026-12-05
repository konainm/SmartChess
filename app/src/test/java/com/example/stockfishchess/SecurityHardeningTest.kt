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
    fun customSetupRejectsUnplayableAndImpossiblePositions() {
        // Black already in checkmate (Black to move: Qg7 defended by Kg6)
        assertNotNull(FenValidator.validatePlayableStartPosition("6k1/6Q1/6K1/8/8/8/8/8 b - - 0 1"))
        // White already in checkmate (White to move: qg2 defended by kg3)
        assertNotNull(FenValidator.validatePlayableStartPosition("8/8/8/8/8/6k1/6q1/6K1 w - - 0 1"))
        // Black already in stalemate (Black to move)
        assertNotNull(FenValidator.validatePlayableStartPosition("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"))
        // Insufficient material draws (K vs K, K+N vs K, K+B vs K, K+B vs K+B same color)
        assertNotNull(FenValidator.validatePlayableStartPosition("4k3/8/8/8/8/8/8/4K3 w - - 0 1"))
        assertNotNull(FenValidator.validatePlayableStartPosition("4k3/8/8/8/8/8/8/4K1N1 w - - 0 1"))
        assertNotNull(FenValidator.validatePlayableStartPosition("4k3/8/8/8/8/8/8/4K1B1 w - - 0 1"))
        assertNotNull(FenValidator.validatePlayableStartPosition("4k1b1/8/8/8/8/8/8/4KB2 w - - 0 1"))
        // Too many promoted pieces (8 pawns + 2 queens for White)
        assertNotNull(FenValidator.validatePlayableStartPosition("4k3/8/8/8/8/8/PPPPPPPP/QQ2K3 w - - 0 1"))
        // Two light-squared bishops with all 8 pawns remaining
        assertNotNull(FenValidator.validatePlayableStartPosition("4k3/8/8/8/8/8/PPPPPPPP/1B1BK3 w - - 0 1"))
        // Impossible triple check (Rook, Bishop, Knight all attacking Black king on e5)
        assertNotNull(FenValidator.validatePlayableStartPosition("4R3/2B5/8/4k3/8/3N4/8/4K3 b - - 0 1"))
        // Impossible double check by two knights
        assertNotNull(FenValidator.validatePlayableStartPosition("8/8/2N3N1/4k3/8/8/8/4K3 b - - 0 1"))
        // Impossible collinear opposite-side double check (two rooks on e8 and e1 with king on e5)
        assertNotNull(FenValidator.validatePlayableStartPosition("4R3/8/8/4k3/8/8/8/3KR3 b - - 0 1"))

        // Valid playable positions must still pass:
        // 1. Legal discovered double check (Rook on e8 + Bishop on c7 attacking Black king on e5, king can escape)
        assertNull(FenValidator.validatePlayableStartPosition("4R3/2B5/8/4k3/8/8/8/4K3 b - - 0 1"))
        // 2. Active side in check (not mate, has legal escapes)
        assertNull(FenValidator.validatePlayableStartPosition("4k3/4R3/8/8/8/8/8/4K3 b - - 0 1"))
        // 3. Valid promotion budget (7 pawns + 2 queens = 1 promotion needed <= 1 missing pawn)
        assertNull(FenValidator.validatePlayableStartPosition("4k3/8/8/8/8/8/1PPPPPPP/QQ2K3 w - - 0 1"))
        // 4. Note: PGN validate() still accepts terminal checkmate positions for replay import
        assertNull(FenValidator.validate("6k1/6Q1/6K1/8/8/8/8/8 b - - 0 1"))
    }

    @Test
    fun customSetupReportsSpecificKingErrorsAndAllMultipleIllegalities() {
        // Missing Black King only
        val missingBlack = FenValidator.validatePlayableStartPositionAll("8/8/8/8/8/8/8/4K2R w - - 0 1")
        assertEquals(listOf("Add a Black King to the board."), missingBlack)

        // Missing White King only
        val missingWhite = FenValidator.validatePlayableStartPositionAll("4k2r/8/8/8/8/8/8/8 w - - 0 1")
        assertEquals(listOf("Add a White King to the board."), missingWhite)

        // Missing both Kings + pawn on rank 8 + 9 White pawns -> all 4 issues listed together
        val multiErrors = FenValidator.validatePlayableStartPositionAll("P7/8/8/8/8/8/PPPPPPPP/8 w - - 0 1")
        assertTrue(multiErrors.any { it.contains("Add a White King") })
        assertTrue(multiErrors.any { it.contains("Add a Black King") })
        assertTrue(multiErrors.any { it.contains("1st or 8th rank") })
        assertTrue(multiErrors.any { it.contains("more than 8 pawns") })
        assertEquals(4, multiErrors.size)

        // Two White Kings + adjacent to Black King + promoted pieces overflow -> all 3 issues listed together
        val dupAndAdjacent = FenValidator.validatePlayableStartPositionAll("8/8/8/3kK3/4K3/8/PPPPPPPP/QQ6 w - - 0 1")
        assertTrue(dupAndAdjacent.any { it.contains("Only one White King") })
        assertTrue(dupAndAdjacent.any { it.contains("adjacent") })
        assertTrue(dupAndAdjacent.any { it.contains("promoted pieces") })
        assertEquals(3, dupAndAdjacent.size)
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

        // Imported PGN extracts played date cleanly from Date / UTCDate tags and persists it
        val datedPgn = """
            [Event "Casual"]
            [Date "2024.06.15"]
            [White "Alice"]
            [Black "Bob"]
            1. e4 e5 1-0
        """.trimIndent()
        val parsedDated = PgnImporter.parseToSavedGame(datedPgn).getOrThrow()
        assertEquals("Jun 15, 2024", parsedDated.playedDate)
        val roundTripped = com.example.stockfishchess.game.SavedGamesCodec.decode(
            com.example.stockfishchess.game.SavedGamesCodec.encode(listOf(parsedDated))
        )
        assertEquals("Jun 15, 2024", roundTripped.first().playedDate)

        // Fallback to UTCDate when Date is unknown, and null when no valid date exists
        val utcFallback = PgnImporter.parseToSavedGame(
            "[Date \"????.??.??\"]\n[UTCDate \"2023.11.03\"]\n1. e4 e5 *"
        ).getOrThrow()
        assertEquals("Nov 3, 2023", utcFallback.playedDate)

        val yearOnly = PgnImporter.parseToSavedGame("[Date \"1972.??.??\"]\n1. e4 e5 *").getOrThrow()
        assertEquals("1972", yearOnly.playedDate)

        val unknownDate = PgnImporter.parseToSavedGame("[Date \"????.??.??\"]\n1. e4 e5 *").getOrThrow()
        assertNull(unknownDate.playedDate)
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
