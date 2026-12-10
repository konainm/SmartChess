package com.example.stockfishchess.game

import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

enum class MoveClassification(
    val label: String,
    val symbol: String,
    val badgeColorHex: Long,
    val lightBadgeColorHex: Long,
    val badgeContentColorHex: Long,
    val darkInkColorHex: Long,
    val lightInkColorHex: Long
) {
    BRILLIANT(
        label = "Brilliant",
        symbol = "!!",
        badgeColorHex = 0xFF0B846E,
        lightBadgeColorHex = 0xFF0A7B66,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFF2DD4BF,
        lightInkColorHex = 0xFF096D5A
    ),
    GREAT(
        label = "Great Move",
        symbol = "!",
        badgeColorHex = 0xFF2563EB,
        lightBadgeColorHex = 0xFF1D4ED8,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFF60A5FA,
        lightInkColorHex = 0xFF1D4ED8
    ),
    BEST(
        label = "Best Move",
        symbol = "★",
        badgeColorHex = 0xFF318220,
        lightBadgeColorHex = 0xFF2A731B,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFF6EE056,
        lightInkColorHex = 0xFF236916
    ),
    EXCELLENT(
        label = "Excellent",
        symbol = "👍",
        badgeColorHex = 0xFF3C8221,
        lightBadgeColorHex = 0xFF35761B,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFF86E35E,
        lightInkColorHex = 0xFF2C6B15
    ),
    GOOD(
        label = "Good",
        symbol = "✓",
        badgeColorHex = 0xFF4D743B,
        lightBadgeColorHex = 0xFF436633,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFFA3C78F,
        lightInkColorHex = 0xFF3A5A2B
    ),
    BOOK(
        label = "Book Move",
        symbol = "📖",
        badgeColorHex = 0xFF965E24,
        lightBadgeColorHex = 0xFF85521D,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFFE0A463,
        lightInkColorHex = 0xFF7A4916
    ),
    INACCURACY(
        label = "Inaccuracy",
        symbol = "?!",
        badgeColorHex = 0xFFD4A017,
        lightBadgeColorHex = 0xFFC9930F,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFFFACC15,
        lightInkColorHex = 0xFF8A6200
    ),
    MISTAKE(
        label = "Mistake",
        symbol = "?",
        badgeColorHex = 0xFFBA5B0A,
        lightBadgeColorHex = 0xFFAB5107,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFFFB923C,
        lightInkColorHex = 0xFF9E4900
    ),
    MISS(
        label = "Miss",
        symbol = "✕",
        badgeColorHex = 0xFFD44235,
        lightBadgeColorHex = 0xFFC23629,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFFFF7B6E,
        lightInkColorHex = 0xFFB5281C
    ),
    BLUNDER(
        label = "Blunder",
        symbol = "??",
        badgeColorHex = 0xFFB91C1C,
        lightBadgeColorHex = 0xFFA61818,
        badgeContentColorHex = 0xFFFFFFFF,
        darkInkColorHex = 0xFFF87171,
        lightInkColorHex = 0xFFA61B16
    );

    fun resolvedBadgeColorHex(isDark: Boolean): Long =
        if (isDark) badgeColorHex else lightBadgeColorHex

    fun resolvedInkColorHex(isDark: Boolean): Long =
        if (isDark) darkInkColorHex else lightInkColorHex
}

/**
 * Offline ECO A00–E99 opening book (~3,860 verified lines, ~8,046 unique normalized positions)
 * compiled from the CC0 public-domain Lichess chess-openings dataset.
 *
 * Indexing by normalized FEN (`piecePlacement side castling ep`) automatically recognizes
 * opening transpositions in O(1) time.
 */
object OpeningBook {
    private const val RESOURCE_PATH = "/opening_book.txt"

    private data class BookIndex(
        val positions: Set<String>,
        val names: Map<String, String>
    )

    private val index: BookIndex by lazy {
        val stream = OpeningBook::class.java.getResourceAsStream(RESOURCE_PATH)
            ?: return@lazy BookIndex(emptySet(), emptyMap())
        val posSet = HashSet<String>(12_000)
        val nameMap = HashMap<String, String>(6_000)
        BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
            var line = reader.readLine()
            while (line != null) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty()) {
                    val tab = trimmed.indexOf('\t')
                    if (tab > 0) {
                        val fenKey = trimmed.substring(0, tab)
                        val name = trimmed.substring(tab + 1).trim()
                        posSet.add(fenKey)
                        if (name.isNotEmpty()) {
                            nameMap[fenKey] = name
                        }
                    } else {
                        posSet.add(trimmed)
                    }
                }
                line = reader.readLine()
            }
        }
        BookIndex(posSet, nameMap)
    }

    fun size(): Int = index.positions.size

    fun normalizeFen(fen: String): String {
        val trimmed = fen.trim()
        var spaces = 0
        for (i in trimmed.indices) {
            if (trimmed[i] == ' ') {
                spaces++
                if (spaces == 4) {
                    return trimmed.substring(0, i)
                }
            }
        }
        return trimmed
    }

    fun containsFen(fen: String): Boolean {
        if (index.positions.isEmpty()) return false
        return index.positions.contains(normalizeFen(fen))
    }

    fun openingNameForFen(fen: String): String? {
        if (index.names.isEmpty()) return null
        return index.names[normalizeFen(fen)]
    }

    /**
     * Returns the latest ECO opening name reached continuously in book up to [upToPly].
     * Once the game leaves the opening book, the last recognized opening name is preserved.
     */
    fun latestOpeningName(initialFen: String?, fensByPly: List<String>, upToPly: Int): String? {
        val isStandardStart = initialFen.isNullOrBlank() || initialFen == Constants.startStandardFENPosition
        if (!isStandardStart || fensByPly.size <= 1 || upToPly <= 0 || index.positions.isEmpty()) return null

        val maxPly = upToPly.coerceAtMost(fensByPly.lastIndex)
        var lastName: String? = null
        for (ply in 1..maxPly) {
            val key = normalizeFen(fensByPly[ply])
            if (!index.positions.contains(key)) {
                break
            }
            val exactName = index.names[key]
            if (exactName != null) {
                lastName = exactName
            }
        }
        return lastName
    }

    /**
     * Returns the highest 1-based ply index that remains continuously inside opening theory from
     * move 1 onward ("receives Book until one player deviates from known theory").
     */
    fun computeBookPlyLimit(initialFen: String?, fensByPly: List<String>): Int {
        val isStandardStart = initialFen.isNullOrBlank() || initialFen == Constants.startStandardFENPosition
        if (!isStandardStart || fensByPly.size <= 1 || index.positions.isEmpty()) return 0

        var lastBookPly = 0
        for (ply in 1 until fensByPly.size) {
            if (containsFen(fensByPly[ply])) {
                lastBookPly = ply
            } else {
                break
            }
        }
        return lastBookPly
    }
}

data class ClassifierConfig(
    val preferNativeWdl: Boolean = false,
    val bestEpTolerance: Double = 0.0001,
    val brilliantMaxEpLoss: Double = 0.02,
    val brilliantMinEpAfter: Double = 0.45,
    val brilliantMaxPv2Ep: Double = 0.85,
    val greatMinPvGap: Double = 0.12,
    val greatMinEpAfter: Double = 0.40,
    val greatMaxPv2Ep: Double = 0.80,
    val missMinEpBefore: Double = 0.70,
    val missHighAdvantageBypassEp: Double = 0.78,
    val missMinEpLoss: Double = 0.15,
    val missMinEpAfter: Double = 0.35,
    val missMaxEpAfter: Double = 0.65,
    val missMateMaxRemainingEp: Double = 0.95,
    val excellentEpMax: Double = 0.02,
    val goodEpMax: Double = 0.05,
    val inaccuracyEpMax: Double = 0.10,
    val mistakeEpMax: Double = 0.20
)

object MoveClassifier {

    val defaultConfig: ClassifierConfig = ClassifierConfig()

    /**
     * Parses a UCI best-move string and verifies that it is strictly legal on [board].
     * Guarantees Hint and Best Move arrows never render stale, cross-side, or illegal moves.
     */
    fun resolveLegalBestMove(board: Board, uci: String?): Move? {
        if (uci.isNullOrBlank()) return null
        val parsed = NearbyProtocol.parseUciMove(uci.trim(), board.sideToMove) ?: return null
        val legalMoves = runCatching { MoveGenerator.generateLegalMoves(board) }.getOrDefault(emptyList())
        return legalMoves.firstOrNull { it == parsed }
    }

    /**
     * Returns true when [boardBefore] has strictly one legal move available (forced / only move).
     * Used strictly for visual badges in Game Viewer mode; never affects Game Analysis counts
     * or accuracy calculations.
     */
    fun isForcedMove(boardBefore: Board): Boolean =
        runCatching { MoveGenerator.generateLegalMoves(boardBefore).size == 1 }.getOrDefault(false)

    /**
     * Returns the set of 1-based ply indices where the position immediately before the move
     * had strictly one legal move available.
     */
    fun findForcedPlies(fensByPly: List<String>, moveCount: Int): Set<Int> {
        if (moveCount <= 0 || fensByPly.size < 2) return emptySet()
        val maxPly = moveCount.coerceAtMost(fensByPly.size - 1)
        val forced = HashSet<Int>()
        val board = Board()
        for (ply in 1..maxPly) {
            val loaded = runCatching { board.loadFromFen(fensByPly[ply - 1]) }.isSuccess
            if (loaded && isForcedMove(board)) {
                forced.add(ply)
            }
        }
        return forced
    }

    /**
     * Returns true when [move] is a routine recapture on the exact square the opponent just
     * moved to, so standard equal/obvious recaptures are not over-praised as Great Moves (!).
     */
    fun isTrivialRecapture(
        boardBefore: Board,
        move: Move,
        previousMove: Move?
    ): Boolean {
        if (previousMove == null || move.to != previousMove.to) return false
        val captured = boardBefore.getPiece(move.to)
        if (captured == Piece.NONE) return false
        val moved = boardBefore.getPiece(move.from)
        val capturedValue = pieceValue(captured.pieceType)
        val movedValue = pieceValue(moved.pieceType)
        if (capturedValue <= 0) return false

        // Only legal recapture on that square OR equal/winning value recapture is trivial
        val legalCapturesOnSquare = runCatching {
            MoveGenerator.generateLegalMoves(boardBefore).count { it.to == move.to }
        }.getOrDefault(1)
        if (legalCapturesOnSquare <= 1) return true
        return capturedValue >= movedValue
    }

    fun isOpeningBookMove(
        initialFen: String?,
        uciMovesSoFar: List<String>
    ): Boolean {
        if (uciMovesSoFar.isEmpty()) return false
        val isStandardStart = initialFen.isNullOrBlank() || initialFen == Constants.startStandardFENPosition
        if (!isStandardStart) return false

        val board = Board()
        for (uci in uciMovesSoFar) {
            val move = NearbyProtocol.parseUciMove(uci, board.sideToMove) ?: return false
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) return false
            if (!OpeningBook.containsFen(board.fen)) return false
        }
        return true
    }

    fun classify(
        plyIndex: Int, // 1-based
        initialFen: String?,
        uciMovesUpToPly: List<String>,
        boardBefore: Board,
        boardAfter: Board,
        move: Move,
        evalBefore: EngineEvaluation,
        evalAfter: EngineEvaluation,
        evalTwoPliesAgo: EngineEvaluation? = null,
        isBookMoveOverride: Boolean? = null,
        previousMove: Move? = null,
        previousClassification: MoveClassification? = null,
        config: ClassifierConfig = defaultConfig
    ): MoveClassification? {
        val moverSide = boardBefore.sideToMove
        val playedUci = NearbyProtocol.toUci(move)
        val bestUci = evalBefore.bestMoveUci?.lowercase()
        val matchesPv1 = bestUci != null && playedUci == bestUci

        val moverMateBefore = moverMateMoves(evalBefore, moverSide)
        val moverMateAfter = moverMateMoves(evalAfter, moverSide)
        val walkedIntoMate = (moverMateBefore == null || moverMateBefore >= 0) &&
            moverMateAfter != null && moverMateAfter < 0

        // 1. Opening book moves (awarded continuously while inside known theory,
        //    unless the move delivers checkmate or walks directly into forced mate).
        val isBook = isBookMoveOverride ?: isOpeningBookMove(initialFen, uciMovesUpToPly)
        if (isBook && !boardAfter.isMated && !(walkedIntoMate && !matchesPv1)) {
            return MoveClassification.BOOK
        }

        val legalCount = runCatching { MoveGenerator.generateLegalMoves(boardBefore).size }.getOrDefault(10)

        // 2. Forced single legal move: classified as Best inside the 10-point system
        //    (excluded from Brilliant/Great and immune to horizon-effect false blunders).
        if (legalCount <= 1) {
            return MoveClassification.BEST
        }

        // 3. Walked into forced mate -> Blunder (??), unless the player played the engine's #1 best
        //    defense in an already-lost position where forced mate only appeared 1 ply deeper.
        if (walkedIntoMate && !matchesPv1) {
            return MoveClassification.BLUNDER
        }

        val epBefore = moverExpectedPoints(evalBefore, moverSide, config.preferNativeWdl)
        val epAfter = when {
            boardAfter.isMated -> 1.0
            boardAfter.isStaleMate || boardAfter.isDraw -> 0.5
            else -> moverExpectedPoints(evalAfter, moverSide, config.preferNativeWdl)
        }
        val epLoss = (epBefore - epAfter).coerceAtLeast(0.0)
        val epSecond = moverSecondExpectedPoints(evalBefore, moverSide, config.preferNativeWdl)
        val secondEpDrop = if (epSecond != null) (epBefore - epSecond).coerceAtLeast(0.0) else null

        val hadForcedMate = moverMateBefore != null && moverMateBefore > 0
        val stillHasForcedMate = boardAfter.isMated || (moverMateAfter != null && moverMateAfter > 0)

        // 4. Brilliant (!!): Sound piece sacrifice meeting all 4 gates:
        //    (1) Quality: Best or Excellent (matches PV1 or ΔEP <= 0.02)
        //    (2) Genuine material sacrifice verified via SEE and/or PV after move (rejecting equal exchanges)
        //    (3) Resulting position is not losing (EP_after >= 0.45 or delivers/keeps forced mate)
        //    (4) Not already completely winning without it (EP(PV2) < 0.85)
        val isSoundForBrilliant = (matchesPv1 || epLoss <= config.brilliantMaxEpLoss) &&
            (epAfter >= config.brilliantMinEpAfter || stillHasForcedMate)
        val notAlreadyWonWithoutSacrifice = if (epSecond != null) {
            epSecond < config.brilliantMaxPv2Ep
        } else {
            epBefore < config.brilliantMaxPv2Ep
        }
        if (isSoundForBrilliant &&
            notAlreadyWonWithoutSacrifice &&
            isGenuinePieceSacrifice(
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                moverSide = moverSide,
                pvAfterMove = evalAfter.pvUci,
                secondEpDrop = secondEpDrop
            )
        ) {
            return MoveClassification.BRILLIANT
        }

        // 5. Great Move (!): Critical game-altering only good move (excluding trivial recaptures):
        //    (1) Matches PV1 (and not a trivial recapture)
        //    (2) Large MultiPV gap: EP(PV1) - EP(PV2) >= 0.12
        //    (3) Meaningful state: EP_after >= 0.40 and EP(PV2) < 0.80
        val trivialRecapture = isTrivialRecapture(boardBefore, move, previousMove)
        if (matchesPv1 && !trivialRecapture) {
            val isGreatViaMultiPv = epSecond != null &&
                (epBefore - epSecond) >= config.greatMinPvGap &&
                (epAfter >= config.greatMinEpAfter || stillHasForcedMate) &&
                epSecond < config.greatMaxPv2Ep
            if (isGreatViaMultiPv) {
                return MoveClassification.GREAT
            }

            // Fallback ONLY for legacy single-PV caches without MultiPV=2
            if (epSecond == null && legalCount >= 3) {
                val foundMate = stillHasForcedMate && !hadForcedMate && plyIndex >= 5
                val criticalDefense = boardBefore.isKingAttacked && epAfter >= 0.45 && epBefore <= 0.65
                if (foundMate || criticalDefense) {
                    return MoveClassification.GREAT
                }
            }
        }

        // Playing the engine's exact #1 choice (PV1) is always Best when it didn't qualify for
        // Book/Brilliant/Great, guaranteeing 100% consistency with the Best Move / Hint arrow.
        if (matchesPv1) {
            return MoveClassification.BEST
        }

        // 6. Miss (✕): Missed forced mate or failed to punish opponent's error / winning tactic
        val opponentJustBlundered = when {
            previousClassification != null -> previousClassification == MoveClassification.MISTAKE ||
                previousClassification == MoveClassification.MISS ||
                previousClassification == MoveClassification.BLUNDER
            evalTwoPliesAgo != null -> {
                val epTwoPliesAgo = moverExpectedPoints(evalTwoPliesAgo, moverSide, config.preferNativeWdl)
                epTwoPliesAgo <= 0.62 && (epBefore - epTwoPliesAgo) >= 0.10
            }
            else -> false
        }
        val missedMate = hadForcedMate && !stillHasForcedMate && epAfter < config.missMateMaxRemainingEp
        val missedWin = epBefore >= config.missMinEpBefore &&
            epLoss >= config.missMinEpLoss &&
            epAfter in config.missMinEpAfter..config.missMaxEpAfter &&
            (opponentJustBlundered || epBefore >= config.missHighAdvantageBypassEp)
        if (missedMate || missedWin) {
            return MoveClassification.MISS
        }

        // 7. Standard Expected Points Loss (ΔEP) buckets
        return when {
            epLoss <= config.bestEpTolerance -> MoveClassification.BEST
            epLoss <= config.excellentEpMax -> MoveClassification.EXCELLENT
            epLoss <= config.goodEpMax -> MoveClassification.GOOD
            epLoss <= config.inaccuracyEpMax -> MoveClassification.INACCURACY
            epLoss <= config.mistakeEpMax -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }
    }

    /**
     * Implements the 3-part sacrifice detector from the Stockfish 19 specification:
     * 1. Direct piece sacrifice (non-pawn N/B/R/Q offered with negative SEE or captured by
     *    `pvAfterMove[0]` leaving the mover down >= 2 material after 2-3 plies).
     * 2. Desperado / ignored threat (another friendly non-pawn was hanging before the move,
     *    the player ignored saving it for a stronger threat, and `pvAfterMove[0]` captures it).
     * 3. Rejects false-positive equal/winning exchanges where material after 2 plies of
     *    `pvAfterMove` is >= 0 relative to before the move.
     */
    internal fun isGenuinePieceSacrifice(
        boardBefore: Board,
        boardAfter: Board,
        move: Move,
        moverSide: Side,
        pvAfterMove: List<String> = emptyList(),
        secondEpDrop: Double? = null
    ): Boolean {
        if (boardAfter.isMated) return false
        val opponentLegalMoves = runCatching { MoveGenerator.generateLegalMoves(boardAfter) }
            .getOrDefault(emptyList())
        if (opponentLegalMoves.isEmpty()) return false

        val movingPiece = boardBefore.getPiece(move.from)
        val capturedPiece = boardBefore.getPiece(move.to)
        val movedValue = pieceValue(movingPiece.pieceType)
        val capturedValue = pieceValue(capturedPiece.pieceType)

        val matBefore = materialBalanceFor(boardBefore, moverSide)
        val pvFirstMove = pvAfterMove.firstOrNull()?.let {
            NearbyProtocol.parseUciMove(it, boardAfter.sideToMove)
        }
        val pvFirstIsCapture = pvFirstMove != null && boardAfter.getPiece(pvFirstMove.to) != Piece.NONE

        // Simulate up to 3 plies of pvAfterMove to measure material outcome if accepted
        var matAfterPv2: Int? = null
        var matAfterPv3: Int? = null
        if (pvAfterMove.isNotEmpty()) {
            val sim = boardAfter.clone()
            for (idx in 0 until pvAfterMove.size.coerceAtMost(3)) {
                val parsed = NearbyProtocol.parseUciMove(pvAfterMove[idx], sim.sideToMove) ?: break
                if (!runCatching { sim.doMove(parsed) }.getOrDefault(false)) break
                when (idx) {
                    1 -> matAfterPv2 = materialBalanceFor(sim, moverSide)
                    2 -> matAfterPv3 = materialBalanceFor(sim, moverSide)
                }
            }
        }

        // Rule 3: Avoid false positives on forced equal/winning exchanges when PV accepts & trades back evenly
        if (pvFirstIsCapture && matAfterPv2 != null) {
            val delta2 = matAfterPv2 - matBefore
            val delta3 = matAfterPv3?.let { it - matBefore }
            if (delta2 >= 0 && (delta3 == null || delta3 >= 0)) {
                return false
            }
        }

        // Rule 1: Direct piece sacrifice (non-pawn N/B/R/Q offered on move.to)
        if (movedValue >= 3 && movedValue > capturedValue && move.promotion == Piece.NONE) {
            // 1A. PV-verified acceptance leaving mover down >= 2 material after 2-3 plies
            if (pvFirstMove != null && pvFirstMove.to == move.to) {
                val worstPvDelta = listOfNotNull(matAfterPv2, matAfterPv3)
                    .minOfOrNull { it - matBefore }
                if (worstPvDelta != null && worstPvDelta <= -2) {
                    return true
                }
                if (matAfterPv2 == null && (movedValue - capturedValue) >= 2) {
                    return true
                }
            }

            // 1B. Negative static exchange evaluation (e.g., poisoned sacrifice that PV declines)
            val legalCapturersOfDest = opponentLegalMoves.filter { it.to == move.to }
            if (legalCapturersOfDest.isNotEmpty()) {
                val lowestAttackerVal = legalCapturersOfDest.minOf { cap ->
                    pieceValue(boardAfter.getPiece(cap.from).pieceType)
                }
                val friendlyDefenders = boardAfter.squareAttackedBy(move.to, moverSide)
                val isUndefended = friendlyDefenders == 0L
                val netLossIfUndefended = movedValue - capturedValue
                val netLossIfRecaptured = (movedValue - lowestAttackerVal) - capturedValue
                val negativeSee = (isUndefended && netLossIfUndefended >= 2) ||
                    (!isUndefended && lowestAttackerVal in 1 until movedValue && netLossIfRecaptured >= 2)
                if (negativeSee) {
                    return true
                }
            }
        }

        // Rule 2: Desperado / ignored threat — another friendly non-pawn piece left hanging
        if (secondEpDrop != null && secondEpDrop < 0.03) return false
        val opponentSide = if (moverSide == Side.WHITE) Side.BLACK else Side.WHITE
        val capturesBySquare = opponentLegalMoves
            .filter { it.to != move.to && boardAfter.getPiece(it.to).pieceSide == moverSide }
            .groupBy { it.to }

        for ((sq, capturers) in capturesBySquare) {
            val targetPiece = boardAfter.getPiece(sq)
            val targetVal = pieceValue(targetPiece.pieceType)
            if (targetVal < 3) continue
            if (boardBefore.getPiece(sq) != targetPiece) continue

            val lowestAttackerVal = capturers.minOf { cap ->
                pieceValue(boardAfter.getPiece(cap.from).pieceType)
            }
            val defendedAfter = boardAfter.squareAttackedBy(sq, moverSide) != 0L
            val isHangingAfter = !defendedAfter || lowestAttackerVal in 1 until targetVal
            if (!isHangingAfter) continue

            val wasAttackedBefore = boardBefore.squareAttackedBy(sq, opponentSide) != 0L
            val wasDefendedBefore = boardBefore.squareAttackedBy(sq, moverSide) != 0L

            // 2A. PV-verified desperado: pvAfterMove[0] actually captures the ignored hanging piece
            if (pvFirstMove != null && pvFirstMove.to == sq && capturedValue < targetVal) {
                val worstPvDelta = listOfNotNull(matAfterPv2, matAfterPv3)
                    .minOfOrNull { it - matBefore }
                if (worstPvDelta == null || worstPvDelta <= -2) {
                    return true
                }
            }

            // 2B. Fallback when PV is unavailable (or PV declines the desperado)
            val newlyExposed = (!defendedAfter && wasDefendedBefore) || (wasAttackedBefore && capturedValue < targetVal)
            if (pvAfterMove.isEmpty() && newlyExposed && (targetVal - capturedValue) >= 2) {
                return true
            }
        }

        return false
    }

    private fun materialBalanceFor(board: Board, side: Side): Int {
        var total = 0
        for (sq in Square.entries) {
            if (sq == Square.NONE) continue
            val piece = board.getPiece(sq)
            if (piece == Piece.NONE) continue
            val v = pieceValue(piece.pieceType)
            if (v >= 100 || v <= 0) continue
            total += if (piece.pieceSide == side) v else -v
        }
        return total
    }

    private fun moverExpectedPoints(
        eval: EngineEvaluation,
        moverSide: Side,
        preferNativeWdl: Boolean
    ): Double {
        val whiteEp = eval.whiteExpectedPoints(preferNativeWdl)
        return if (moverSide == Side.WHITE) whiteEp else 1.0 - whiteEp
    }

    private fun moverSecondExpectedPoints(
        eval: EngineEvaluation,
        moverSide: Side,
        preferNativeWdl: Boolean
    ): Double? {
        val whiteSecondEp = eval.secondWhiteExpectedPoints(preferNativeWdl) ?: return null
        return if (moverSide == Side.WHITE) whiteSecondEp else 1.0 - whiteSecondEp
    }

    private fun moverMateMoves(eval: EngineEvaluation, moverSide: Side): Int? {
        if (eval.isTerminalWhiteWin) return if (moverSide == Side.WHITE) 1 else -1
        if (eval.isTerminalBlackWin) return if (moverSide == Side.BLACK) 1 else -1
        val mateForWhite = eval.mateInMovesForWhite ?: return null
        return if (moverSide == Side.WHITE) mateForWhite else -mateForWhite
    }

    private fun pieceValue(type: PieceType?): Int = when (type) {
        PieceType.PAWN -> 1
        PieceType.KNIGHT -> 3
        PieceType.BISHOP -> 3
        PieceType.ROOK -> 5
        PieceType.QUEEN -> 9
        PieceType.KING -> 100
        else -> 0
    }

    /**
     * Classifies every move in an exploratory Game Review [variation] (cursors `1..variation.moves.size`)
     * using the exact same opening-book, forced-move, terminal-position, and MultiPV classification rules
     * as Play This Position and Game Review.
     *
     * [evalLookup] receives `(globalPly, fen)` where `globalPly = 0` is the game start and
     * `globalPly = variation.anchorPly + cursor` for variation cursor `cursor` (`0` = anchor position).
     */
    fun classifyVariation(
        initialFen: String?,
        mainFens: List<String>,
        mainMoves: List<Move>,
        mainClassifications: Map<Int, MoveClassification>,
        variation: VariationState,
        evalLookup: (globalPly: Int, fen: String) -> EngineEvaluation?,
        config: ClassifierConfig = defaultConfig
    ): VariationClassificationResult {
        if (variation.moves.isEmpty() || variation.fens.size < variation.moves.size + 1) {
            return VariationClassificationResult(emptyMap(), emptySet())
        }

        val safeAnchor = variation.anchorPly.coerceIn(0, mainMoves.size)
        val prefixFens = mainFens.take(safeAnchor)
        val bookPlyLimit = if (prefixFens.size == safeAnchor) {
            OpeningBook.computeBookPlyLimit(initialFen, prefixFens + variation.fens)
        } else {
            0
        }

        val mainPrefixUcis = mainMoves.take(safeAnchor).map { NearbyProtocol.toUci(it) }
        val variationUcis = variation.moves.map { NearbyProtocol.toUci(it) }
        val allUcis = mainPrefixUcis + variationUcis

        val variationBoards = arrayOfNulls<Board>(variation.fens.size)
        fun varBoardAt(index: Int): Board? {
            if (index !in variation.fens.indices) return null
            variationBoards[index]?.let { return it }
            val loaded = runCatching { Board().apply { loadFromFen(variation.fens[index]) } }.getOrNull()
            variationBoards[index] = loaded
            return loaded
        }

        fun resolveVariationEval(varIdx: Int): EngineEvaluation? {
            val fen = variation.fens.getOrNull(varIdx) ?: return null
            val globalPly = safeAnchor + varIdx
            evalLookup(globalPly, fen)?.let { return it }
            val board = varBoardAt(varIdx) ?: return null
            return when {
                board.isMated -> EngineEvaluation(
                    isTerminalWhiteWin = board.sideToMove == Side.BLACK,
                    isTerminalBlackWin = board.sideToMove == Side.WHITE
                )
                board.isStaleMate || board.isDraw -> EngineEvaluation(whiteCentipawns = 0)
                else -> null
            }
        }

        val classifications = LinkedHashMap<Int, MoveClassification>(variation.moves.size)
        val forcedCursors = LinkedHashSet<Int>()

        for (cursor in 1..variation.moves.size) {
            val globalPly = safeAnchor + cursor
            val boardBefore = varBoardAt(cursor - 1) ?: continue
            val boardAfter = varBoardAt(cursor) ?: continue

            if (isForcedMove(boardBefore)) {
                forcedCursors.add(cursor)
            }

            val isBook = globalPly <= bookPlyLimit
            val evalBefore = resolveVariationEval(cursor - 1)
            val evalAfter = resolveVariationEval(cursor)
            if (evalBefore == null || evalAfter == null) {
                if (isBook && !boardAfter.isMated) {
                    classifications[cursor] = MoveClassification.BOOK
                }
                continue
            }

            val evalTwoPliesAgo = when {
                cursor >= 2 -> resolveVariationEval(cursor - 2)
                safeAnchor >= 1 -> mainFens.getOrNull(safeAnchor - 1)?.let { evalLookup(safeAnchor - 1, it) }
                else -> null
            }
            val previousMove = when {
                cursor >= 2 -> variation.moves[cursor - 2]
                safeAnchor >= 1 -> mainMoves.getOrNull(safeAnchor - 1)
                else -> null
            }
            val previousClassification = when {
                cursor >= 2 -> classifications[cursor - 1]
                safeAnchor >= 1 -> mainClassifications[safeAnchor]
                else -> null
            }

            val classification = classify(
                plyIndex = globalPly,
                initialFen = initialFen,
                uciMovesUpToPly = allUcis.take(globalPly),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = variation.moves[cursor - 1],
                evalBefore = evalBefore,
                evalAfter = evalAfter,
                evalTwoPliesAgo = evalTwoPliesAgo,
                isBookMoveOverride = isBook,
                previousMove = previousMove,
                previousClassification = previousClassification,
                config = config
            )
            if (classification != null) {
                classifications[cursor] = classification
            }
        }

        return VariationClassificationResult(
            classificationsByCursor = classifications,
            forcedCursors = forcedCursors
        )
    }
}

data class VariationClassificationResult(
    val classificationsByCursor: Map<Int, MoveClassification>,
    val forcedCursors: Set<Int>
)
