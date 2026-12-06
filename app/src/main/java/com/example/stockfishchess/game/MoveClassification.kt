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

object MoveClassifier {

    // Expected Points Loss (ΔEP) thresholds on the 0.00..1.00 Expected Points scale
    private const val BEST_EP_TOLERANCE = 0.002
    private const val GREAT_EP_TOLERANCE = 0.005
    private const val BRILLIANT_EP_TOLERANCE = 0.02
    private const val EXCELLENT_EP_MAX = 0.02
    private const val INACCURACY_EP_DROP = 0.05
    private const val MISTAKE_EP_DROP = 0.10
    private const val MISS_EP_DROP = 0.14
    private const val BLUNDER_EP_DROP = 0.20
    private const val GREAT_ONLY_MOVE_GAP = 0.14
    private const val GREAT_SWING_SECOND_GAP = 0.08
    private const val MISS_SECOND_MOVE_GAP = 0.16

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
        isBookMoveOverride: Boolean? = null
    ): MoveClassification? {
        val moverSide = boardBefore.sideToMove
        val moverMateBefore = moverMateMoves(evalBefore, moverSide)
        val moverMateAfter = moverMateMoves(evalAfter, moverSide)
        val walkedIntoMate = (moverMateBefore == null || moverMateBefore >= 0) &&
            moverMateAfter != null && moverMateAfter < 0

        // 1. Opening book moves (awarded automatically while continuously inside known theory,
        // unless the move delivers checkmate or walks directly into forced mate).
        val isBook = isBookMoveOverride ?: isOpeningBookMove(initialFen, uciMovesUpToPly)
        if (isBook && !boardAfter.isMated && !walkedIntoMate) {
            return MoveClassification.BOOK
        }

        val playedUci = NearbyProtocol.toUci(move)
        val bestUci = evalBefore.bestMoveUci?.lowercase()
        val isTopMove = bestUci != null && playedUci == bestUci

        val epBest = moverExpectedPoints(evalBefore, moverSide)
        val epPlayed = moverExpectedPoints(evalAfter, moverSide)
        val epLoss = (epBest - epPlayed).coerceAtLeast(0.0)
        val epSecond = moverSecondExpectedPoints(evalBefore, moverSide)
        val secondEpDrop = if (epSecond != null) (epBest - epSecond).coerceAtLeast(0.0) else null
        val epTwoPliesAgo = evalTwoPliesAgo?.let { moverExpectedPoints(it, moverSide) }

        val legalCount = runCatching { MoveGenerator.generateLegalMoves(boardBefore).size }.getOrDefault(10)

        // 2. Walked into forced mate -> always Blunder (??)
        if (walkedIntoMate) {
            return MoveClassification.BLUNDER
        }

        // 3. Missed forced mate:
        //    - If the player threw away mate and became losing (epPlayed < 0.40) -> Blunder (??)
        //    - If the player missed mate while staying equal or winning -> Miss (✕)
        val missedForcedMate = moverMateBefore != null && moverMateBefore > 0 &&
            (moverMateAfter == null || moverMateAfter <= 0)
        if (missedForcedMate) {
            return if (epPlayed < 0.40) MoveClassification.BLUNDER else MoveClassification.MISS
        }

        // 4. Miss (✕): Failed to capitalize on a clear winning tactical opportunity / opponent error,
        //    dropping significant Expected Points while remaining non-losing (epPlayed >= 0.45).
        val hadWinningChance = epBest >= 0.72
        val opponentGaveTactic = (epTwoPliesAgo != null && epTwoPliesAgo <= 0.62) ||
            (secondEpDrop != null && secondEpDrop >= MISS_SECOND_MOVE_GAP)
        if (hadWinningChance && opponentGaveTactic && epLoss >= MISS_EP_DROP && epPlayed >= 0.45) {
            return MoveClassification.MISS
        }

        // 5. Blunder (??): >= 0.20 Expected Points lost
        if (epLoss >= BLUNDER_EP_DROP) {
            return MoveClassification.BLUNDER
        }

        // 6. Mistake (?): 0.10 <= ΔEP < 0.20
        if (epLoss >= MISTAKE_EP_DROP) {
            return MoveClassification.MISTAKE
        }

        // 7. Inaccuracy (?!): 0.05 <= ΔEP < 0.10
        if (epLoss >= INACCURACY_EP_DROP) {
            return MoveClassification.INACCURACY
        }

        // Forced single legal move is classified as Best (without Brilliant/Great praise)
        if (legalCount <= 1) {
            return MoveClassification.BEST
        }

        // 8. Brilliant (!!): Good piece sacrifice meeting all 3 Chess.com guardrails:
        //    (1) Genuine material sacrifice (piece left en prise or offered for lesser value)
        //    (2) Sound outcome (Best or virtually Best, ΔEP <= 0.02, and not losing after)
        //    (3) Not already completely winning even without the sacrifice
        val isSoundForBrilliant = (isTopMove || epLoss <= BRILLIANT_EP_TOLERANCE) &&
            (epPlayed >= 0.48 || (moverMateAfter != null && moverMateAfter > 0))
        val notAlreadyWonWithoutSacrifice = if (epSecond != null) {
            epSecond < 0.82
        } else {
            epBest < 0.85
        }
        if (plyIndex >= 6 &&
            isSoundForBrilliant &&
            notAlreadyWonWithoutSacrifice &&
            isGenuinePieceSacrifice(boardBefore, boardAfter, move, moverSide, secondEpDrop)
        ) {
            return MoveClassification.BRILLIANT
        }

        // 9. Great Move (!): Best move that either:
        //    (A) Is the "only good move" in a sharp position (MultiPV=2 gap >= 0.14 EP), OR
        //    (B) Swings the game from losing -> equal or equal -> winning
        val qualifiesAsBestForGreat = isTopMove || (epLoss <= GREAT_EP_TOLERANCE && bestUci != null)
        if (qualifiesAsBestForGreat) {
            val isOnlyGoodMove = secondEpDrop != null &&
                secondEpDrop >= GREAT_ONLY_MOVE_GAP &&
                epPlayed >= 0.35 &&
                (epSecond == null || epSecond < 0.85)

            val swungLosingToEqual = epTwoPliesAgo != null &&
                epTwoPliesAgo <= 0.35 &&
                epPlayed >= 0.48
            val swungEqualToWinning = epTwoPliesAgo != null &&
                epTwoPliesAgo <= 0.60 &&
                (epPlayed >= 0.72 || (moverMateAfter != null && moverMateAfter > 0))
            val swingRequiresPrecision = secondEpDrop == null || secondEpDrop >= GREAT_SWING_SECOND_GAP

            if (isOnlyGoodMove || ((swungLosingToEqual || swungEqualToWinning) && swingRequiresPrecision)) {
                return MoveClassification.GREAT
            }

            // Fallback for legacy single-PV evaluations without MultiPV=2
            if (secondEpDrop == null && legalCount >= 3 && isTopMove) {
                val foundMate = moverMateAfter != null && moverMateAfter > 0 && plyIndex >= 5
                val wasInCheck = boardBefore.isKingAttacked
                val criticalDefense = wasInCheck && epPlayed >= 0.45 && epBest <= 0.65
                if (foundMate || criticalDefense) {
                    return MoveClassification.GREAT
                }
            }
        }

        // 10. Best Move (★): Matches engine's #1 choice or ties it in evaluation (ΔEP <= 0.002)
        if (isTopMove || epLoss <= BEST_EP_TOLERANCE) {
            return MoveClassification.BEST
        }

        // 11. Excellent (👍): Very close to engine's top move (0.002 < ΔEP <= 0.02)
        if (epLoss <= EXCELLENT_EP_MAX) {
            return MoveClassification.EXCELLENT
        }

        // 12. Good (✓): Solid move (0.02 < ΔEP < 0.05)
        return MoveClassification.GOOD
    }

    /**
     * Verifies Guardrail 1 of Brilliant moves: the move either places a piece (N/B/R/Q) where
     * the opponent can legally capture it for a net material gain, OR intentionally leaves
     * another friendly piece (N/B/R/Q) newly en prise.
     */
    private fun isGenuinePieceSacrifice(
        boardBefore: Board,
        boardAfter: Board,
        move: Move,
        moverSide: Side,
        secondEpDrop: Double?
    ): Boolean {
        if (boardAfter.isMated) return false
        val opponentLegalMoves = runCatching { MoveGenerator.generateLegalMoves(boardAfter) }
            .getOrDefault(emptyList())
        if (opponentLegalMoves.isEmpty()) return false

        val movingPiece = boardBefore.getPiece(move.from)
        val capturedPiece = boardBefore.getPiece(move.to)
        val movedValue = pieceValue(movingPiece.pieceType)
        val capturedValue = pieceValue(capturedPiece.pieceType)

        // Case A: Moved piece itself is offered on move.to for more than what it captured
        if (movedValue >= 3 && movedValue > capturedValue && move.promotion == Piece.NONE) {
            val legalCapturersOfDest = opponentLegalMoves.filter { it.to == move.to }
            if (legalCapturersOfDest.isNotEmpty()) {
                val lowestAttackerVal = legalCapturersOfDest.minOf { cap ->
                    pieceValue(boardAfter.getPiece(cap.from).pieceType)
                }
                val friendlyDefenders = boardAfter.squareAttackedBy(move.to, moverSide)
                val isUndefended = friendlyDefenders == 0L
                val attackedByCheaperPiece = lowestAttackerVal in 1 until movedValue
                if (isUndefended || attackedByCheaperPiece) {
                    return true
                }
            }
        }

        // Case B: Another friendly piece (N/B/R/Q) was left newly en prise by this move
        // Require the sacrifice line to be meaningfully better than the #2 alternative (when MultiPV=2 is available)
        // so passive moves while a piece is already poisoned don't trigger repeated Brilliants.
        if (secondEpDrop != null && secondEpDrop < 0.03) return false
        val opponentSide = if (moverSide == Side.WHITE) Side.BLACK else Side.WHITE
        val capturesBySquare = opponentLegalMoves
            .filter { it.to != move.to && boardAfter.getPiece(it.to).pieceSide == moverSide }
            .groupBy { it.to }

        for ((sq, capturers) in capturesBySquare) {
            val targetPiece = boardAfter.getPiece(sq)
            val targetVal = pieceValue(targetPiece.pieceType)
            if (targetVal < 3) continue
            // Piece must have been on that square before our move too
            if (boardBefore.getPiece(sq) != targetPiece) continue

            val lowestAttackerVal = capturers.minOf { cap ->
                pieceValue(boardAfter.getPiece(cap.from).pieceType)
            }
            val defendedAfter = boardAfter.squareAttackedBy(sq, moverSide) != 0L
            val isHangingAfter = !defendedAfter || lowestAttackerVal in 1 until targetVal
            if (!isHangingAfter) continue

            // Ensure the sacrifice wasn't already hanging the exact same way before our move,
            // or that our move actively exposed/ignored an attack on it (and gained < targetVal).
            val wasDefendedBefore = boardBefore.squareAttackedBy(sq, moverSide) != 0L
            val wasAttackedBefore = boardBefore.squareAttackedBy(sq, opponentSide) != 0L
            val newlyExposed = (!defendedAfter && wasDefendedBefore) || (wasAttackedBefore && capturedValue < targetVal)
            if (newlyExposed && capturedValue < targetVal) {
                return true
            }
        }

        return false
    }

    private fun moverExpectedPoints(eval: EngineEvaluation, moverSide: Side): Double {
        val whiteEp = eval.whiteExpectedPoints()
        return if (moverSide == Side.WHITE) whiteEp else 1.0 - whiteEp
    }

    private fun moverSecondExpectedPoints(eval: EngineEvaluation, moverSide: Side): Double? {
        val whiteSecondEp = eval.secondWhiteExpectedPoints() ?: return null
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
}
