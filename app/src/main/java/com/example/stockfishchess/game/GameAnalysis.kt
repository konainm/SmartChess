package com.example.stockfishchess.game

import androidx.compose.runtime.Immutable
import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.engine.Wdl
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Snapshot of a game to analyze (either a live finished game or a saved/imported game).
 * When [savedGameId] is non-null, completed analysis is persisted alongside that saved game.
 */
@Immutable
data class GameAnalysisRequest(
    val savedGameId: String?,
    val title: String,
    val whiteName: String,
    val blackName: String,
    val initialFen: String,
    val uciMoves: List<String>,
    val resultTag: String,
    val statusSummary: String,
    val isEngineGame: Boolean = false,
    val engineSide: Side? = null,
    val engineElo: Int = 3650
)

/**
 * Complete post-game analysis result displayed on the Game Analysis screen and reused directly
 * inside the Game Viewer (without re-evaluating positions).
 */
@Immutable
data class GameAnalysisResult(
    val request: GameAnalysisRequest,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val whiteCounts: Map<MoveClassification, Int>,
    val blackCounts: Map<MoveClassification, Int>,
    val evalByPly: List<EngineEvaluation>,
    val classificationsByPly: Map<Int, MoveClassification>,
    val fensByPly: List<String>
) {
    fun toEvalCache(): Map<String, EngineEvaluation> = buildMap(fensByPly.size) {
        for (i in fensByPly.indices) {
            val eval = evalByPly.getOrNull(i) ?: continue
            put(fensByPly[i], eval)
        }
    }

    /**
     * Returns the earliest 1-based ply index where [side] played a move with [classification],
     * or `null` if that player had no moves in that category.
     */
    fun firstPlyFor(side: Side, classification: MoveClassification): Int? {
        if (fensByPly.isEmpty()) return null
        val startSide = Board().apply {
            if (fensByPly.first() != Constants.startStandardFENPosition) {
                runCatching { loadFromFen(fensByPly.first()) }
            }
        }.sideToMove
        return classificationsByPly.entries
            .asSequence()
            .filter { (ply, cls) ->
                if (cls != classification) return@filter false
                val moverIsWhite = if (ply % 2 == 1) startSide == Side.WHITE else startSide == Side.BLACK
                (side == Side.WHITE) == moverIsWhite
            }
            .map { it.key }
            .minOrNull()
    }
}

object GameAnalyzer {

    /**
     * Deterministically partitions `0 until isTerminal.size` into up to [maxLogicalChunks]
     * contiguous ranges with balanced non-terminal ply counts. Because the logical chunk layout
     * depends solely on the game (never on device RAM or CPU core count), every device executes
     * the exact same per-chunk transposition-table sequence and produces identical evaluations.
     */
    fun partitionAnalysisChunks(
        isTerminal: BooleanArray,
        maxLogicalChunks: Int = 4
    ): List<IntRange> {
        val nonTerminalCount = isTerminal.count { !it }
        if (isTerminal.isEmpty() || nonTerminalCount == 0) return emptyList()

        val chunkCount = (nonTerminalCount / 6).coerceIn(1, maxLogicalChunks.coerceAtLeast(1))
        val chunks = ArrayList<IntRange>(chunkCount)
        var chunkStart = 0
        var cumulativeWeight = 0
        for (c in 0 until chunkCount) {
            if (chunkStart >= isTerminal.size) break
            if (c == chunkCount - 1) {
                chunks.add(chunkStart until isTerminal.size)
                break
            }
            val targetCum = ((nonTerminalCount.toLong() * (c + 1)) / chunkCount).toInt().coerceAtLeast(1)
            var end = chunkStart
            while (end < isTerminal.size - 1) {
                if (!isTerminal[end]) cumulativeWeight++
                if (cumulativeWeight >= targetCum) break
                end++
            }
            chunks.add(chunkStart..end)
            chunkStart = end + 1
        }
        return chunks
    }

    /**
     * Reconstructs the sequence of FENs (`size == moves.size + 1`) and parsed [Move]s from a request.
     */
    fun buildPositions(initialFen: String, uciMoves: List<String>): Pair<List<String>, List<Move>> {
        val safeStart = initialFen
            .takeIf { it.isNotBlank() && it != Constants.startStandardFENPosition && FenValidator.isValid(it) }
            ?: Constants.startStandardFENPosition
        val board = Board().apply {
            if (safeStart != Constants.startStandardFENPosition) {
                runCatching { loadFromFen(safeStart) }
            }
        }
        val fens = ArrayList<String>(uciMoves.size + 1)
        val moves = ArrayList<Move>(uciMoves.size)
        fens.add(board.fen)

        for (uci in uciMoves.take(PgnImporter.MAX_PLIES)) {
            val move = NearbyProtocol.parseUciMove(uci, board.sideToMove) ?: break
            val legal = runCatching { MoveGenerator.generateLegalMoves(board) }.getOrDefault(emptyList())
            if (!legal.contains(move)) break
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) break
            moves.add(move)
            fens.add(board.fen)
        }
        return fens to moves
    }

    /**
     * Computes move classifications, player accuracy percentages, and estimated Game Ratings
     * from a complete list of per-ply evaluations (`evalByPly.size == fensByPly.size`).
     */
    fun computeResult(
        request: GameAnalysisRequest,
        fensByPly: List<String>,
        moves: List<Move>,
        evalByPly: List<EngineEvaluation>
    ): GameAnalysisResult {
        val initialFen = fensByPly.firstOrNull() ?: Constants.startStandardFENPosition
        val uciMoves = moves.map { NearbyProtocol.toUci(it) }
        val bookPlyLimit = OpeningBook.computeBookPlyLimit(initialFen, fensByPly)
        val boards = fensByPly.map { fen ->
            Board().apply { runCatching { loadFromFen(fen) } }
        }

        val classifications = mutableMapOf<Int, MoveClassification>()
        val whiteCounts = MoveClassification.entries.associateWith { 0 }.toMutableMap()
        val blackCounts = MoveClassification.entries.associateWith { 0 }.toMutableMap()
        val skipMask = BooleanArray(moves.size)

        for (ply in 1..moves.size) {
            val boardBefore = boards.getOrNull(ply - 1) ?: continue
            val boardAfter = boards.getOrNull(ply) ?: continue
            val evalBefore = evalByPly.getOrNull(ply - 1) ?: EngineEvaluation(whiteCentipawns = 0)
            val evalAfter = evalByPly.getOrNull(ply) ?: EngineEvaluation(whiteCentipawns = 0)
            val evalTwoPliesAgo = if (ply >= 2) evalByPly.getOrNull(ply - 2) else null
            val move = moves[ply - 1]
            val previousMove = if (ply >= 2) moves[ply - 2] else null
            val previousClassification = if (ply >= 2) classifications[ply - 1] else null
            val moverSide = boardBefore.sideToMove

            val isForced = MoveClassifier.isForcedMove(boardBefore)
            val classification = MoveClassifier.classify(
                plyIndex = ply,
                initialFen = initialFen,
                uciMovesUpToPly = uciMoves.take(ply),
                boardBefore = boardBefore,
                boardAfter = boardAfter,
                move = move,
                evalBefore = evalBefore,
                evalAfter = evalAfter,
                evalTwoPliesAgo = evalTwoPliesAgo,
                isBookMoveOverride = ply <= bookPlyLimit,
                previousMove = previousMove,
                previousClassification = previousClassification
            )

            if (classification != null) {
                classifications[ply] = classification
                if (moverSide == Side.WHITE) {
                    whiteCounts[classification] = (whiteCounts[classification] ?: 0) + 1
                } else {
                    blackCounts[classification] = (blackCounts[classification] ?: 0) + 1
                }
            }

            // Exclude Forced (only-legal) moves from the accuracy denominator so single-legal replies
            // never affect game accuracy. Opening book moves remain on the continuous curve (matching
            // Lichess) so long opening theory does not shrink the denominator or distort blunders.
            if (isForced) {
                skipMask[ply - 1] = true
            }
        }

        val whiteWinPercents = List(moves.size + 1) { idx ->
            val b = boards.getOrNull(idx)
            when {
                b != null && b.isMated -> if (b.sideToMove == Side.WHITE) 0.0 else 100.0
                b != null && (b.isStaleMate || b.isDraw) -> 50.0
                else -> (evalByPly.getOrNull(idx) ?: EngineEvaluation(whiteCentipawns = 0)).whiteWinPercent()
            }
        }
        val firstMover = boards.firstOrNull()?.sideToMove ?: Side.WHITE
        val (whiteAccuracy, blackAccuracy) = AccuracyCalculator.computeGameAccuracy(
            whiteWinPercents = whiteWinPercents,
            firstMover = firstMover,
            skipMask = skipMask
        )

        return GameAnalysisResult(
            request = request,
            whiteAccuracy = whiteAccuracy,
            blackAccuracy = blackAccuracy,
            whiteCounts = whiteCounts.toMap(),
            blackCounts = blackCounts.toMap(),
            evalByPly = evalByPly,
            classificationsByPly = classifications.toMap(),
            fensByPly = fensByPly
        )
    }
}

/**
 * Per-move and game-level accuracy calculator using Lichess's open-source standard:
 * 1. Pure continuous base curve: `clamp(103.1668 * exp(-0.04354 * ΔW) - 3.1669, 0, 100)`
 * 2. Sliding-window White-POV Win% volatility weighting (`windowSize = clamp(totalMoves / 10, 2, 8)`,
 *    `σ ∈ [0.5, 12.0]`)
 * 3. Equal 50% Volatility-Weighted Mean / 50% Floored Harmonic Mean blend (floor `5.0`).
 */
object AccuracyCalculator {

    fun moveAccuracy(winPctBefore: Double, winPctAfter: Double): Double {
        val diff = max(0.0, winPctBefore - winPctAfter)
        val raw = 103.1668 * exp(-0.04354 * diff) - 3.1669
        return raw.coerceIn(0.0, 100.0)
    }

    fun computeGameAccuracy(
        whiteWinPercents: List<Double>,
        firstMover: Side = Side.WHITE,
        perfectAccuracyMask: BooleanArray? = null,
        skipMask: BooleanArray? = null
    ): Pair<Double, Double> {
        val totalMoves = whiteWinPercents.size - 1
        if (totalMoves <= 0) return 0.0 to 0.0

        val windowSize = (totalMoves / 10).coerceIn(2, 8)
        val rawWindows = if (whiteWinPercents.size >= windowSize) {
            whiteWinPercents.windowed(size = windowSize, step = 1)
        } else {
            listOf(whiteWinPercents)
        }
        val paddingCount = max(0, windowSize - 2)
        val windows = List(paddingCount) { rawWindows.first() } + rawWindows
        val weights = windows.map { window -> stdDev(window).coerceIn(0.5, 12.0) }

        val whiteEntries = mutableListOf<Pair<Double, Double>>()
        val blackEntries = mutableListOf<Pair<Double, Double>>()
        var whitePlayedAny = false
        var blackPlayedAny = false

        for (i in 0 until totalMoves) {
            val mover = if (i % 2 == 0) {
                firstMover
            } else {
                if (firstMover == Side.WHITE) Side.BLACK else Side.WHITE
            }
            if (mover == Side.WHITE) whitePlayedAny = true else blackPlayedAny = true

            if (skipMask != null && i < skipMask.size && skipMask[i]) continue

            val acc = if (perfectAccuracyMask != null && i < perfectAccuracyMask.size && perfectAccuracyMask[i]) {
                100.0
            } else {
                val beforeWhite = whiteWinPercents[i]
                val afterWhite = whiteWinPercents[i + 1]
                if (mover == Side.WHITE) {
                    moveAccuracy(beforeWhite, afterWhite)
                } else {
                    moveAccuracy(100.0 - beforeWhite, 100.0 - afterWhite)
                }
            }

            val weight = weights.getOrElse(i) { weights.lastOrNull() ?: 0.5 }
            if (mover == Side.WHITE) {
                whiteEntries += acc to weight
            } else {
                blackEntries += acc to weight
            }
        }

        val whiteAcc = if (whiteEntries.isEmpty()) {
            if (whitePlayedAny) 100.0 else 0.0
        } else {
            aggregateSide(whiteEntries)
        }
        val blackAcc = if (blackEntries.isEmpty()) {
            if (blackPlayedAny) 100.0 else 0.0
        } else {
            aggregateSide(blackEntries)
        }
        return whiteAcc to blackAcc
    }

    private fun aggregateSide(entries: List<Pair<Double, Double>>): Double {
        if (entries.isEmpty()) return 0.0
        val weightSum = entries.sumOf { it.second }
        if (weightSum <= 0.0) return 0.0
        val weightedMean = entries.sumOf { (acc, w) -> acc * w } / weightSum
        val reciprocalSum = entries.sumOf { (acc, _) -> 1.0 / max(5.0, acc) }
        val harmonicMean = entries.size / reciprocalSum
        val blended = (0.5 * weightedMean + 0.5 * harmonicMean).coerceIn(0.0, 100.0)
        return ((blended * 10.0).roundToInt() / 10.0).coerceIn(0.0, 100.0)
    }

    private fun stdDev(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance)
    }
}

/**
 * Compact, pipe-free serializer for persisting [GameAnalysisResult] inside [SavedGamesCodec]
 * (only for games explicitly saved on the device).
 */
object GameAnalysisCodec {
    private const val PREFIX_V1 = "GA1"
    private const val PREFIX_V2 = "GA2"
    private const val PREFIX_V3 = "GA3"
    private const val PREFIX_V4 = "GA4"
    private const val PREFIX_V5 = "GA5"
    private const val PREFIX_V6 = "GA6"
    private const val PREFIX_V7 = "GA7"
    private const val PREFIX_V8 = "GA8"
    private const val PREFIX_V9 = "GA9"
    private const val PREFIX_V10 = "GA10"
    private const val PREFIX_V11 = "GA11"
    private const val PREFIX_V12 = "GA12"

    private fun encodeWdl(wdl: Wdl?): String =
        if (wdl != null) "${wdl.win}.${wdl.draw}.${wdl.loss}" else ""

    private fun decodeWdl(raw: String?): Wdl? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split('.')
        if (parts.size != 3) return null
        val w = parts[0].toIntOrNull() ?: return null
        val d = parts[1].toIntOrNull() ?: return null
        val l = parts[2].toIntOrNull() ?: return null
        if (w < 0 || d < 0 || l < 0 || (w + d + l) <= 0) return null
        return Wdl(win = w, draw = d, loss = l)
    }

    private fun encodePv(pvUci: List<String>): String =
        pvUci.take(4).filter { it.length in 4..5 }.joinToString(".")

    private fun decodePv(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('.').map { it.trim().lowercase() }.filter { it.length in 4..5 }
    }

    fun encode(result: GameAnalysisResult): String {
        val sb = StringBuilder()
        sb.append(PREFIX_V12).append(';')
        sb.append((result.whiteAccuracy * 10.0).roundToInt()).append(',')
        sb.append((result.blackAccuracy * 10.0).roundToInt()).append(",0,0;")

        // Encode per-ply evaluations separated by ',' as:
        // <pv1>[:<bestUci>[:<pv2>[:<wdl1>[:<wdl2>[:<pv>]]]]]
        for (i in result.evalByPly.indices) {
            if (i > 0) sb.append(',')
            val e = result.evalByPly[i]
            val scoreToken = when {
                e.isTerminalWhiteWin -> "W"
                e.isTerminalBlackWin -> "B"
                e.mateInMovesForWhite != null -> "m${e.mateInMovesForWhite}"
                else -> "c${e.whiteCentipawns ?: 0}"
            }
            val bestUci = e.bestMoveUci?.takeIf { it.isNotBlank() }.orEmpty()
            val secondToken = when {
                e.secondMateInMovesForWhite != null -> "m${e.secondMateInMovesForWhite}"
                e.secondWhiteCentipawns != null -> "c${e.secondWhiteCentipawns}"
                else -> ""
            }
            val wdl1 = encodeWdl(e.whiteWdl)
            val wdl2 = encodeWdl(e.secondWhiteWdl)
            val pv = encodePv(e.pvUci)

            val trailing = listOf(bestUci, secondToken, wdl1, wdl2, pv)
            val lastNonEmpty = trailing.indexOfLast { it.isNotEmpty() }
            sb.append(scoreToken)
            for (idx in 0..lastNonEmpty) {
                sb.append(':').append(trailing[idx])
            }
        }
        sb.append(';')

        // Encode non-null classifications as ply=ordinal
        var firstCls = true
        for ((ply, cls) in result.classificationsByPly.entries.sortedBy { it.key }) {
            if (!firstCls) sb.append(',')
            firstCls = false
            sb.append(ply).append('=').append(cls.ordinal)
        }
        return sb.toString()
    }

    fun decode(raw: String?, request: GameAnalysisRequest): GameAnalysisResult? {
        if (raw.isNullOrBlank()) return null
        val sections = raw.split(';')
        val version = sections.getOrNull(0)
        if (sections.size < 4 ||
            (version != PREFIX_V1 &&
                version != PREFIX_V2 &&
                version != PREFIX_V3 &&
                version != PREFIX_V4 &&
                version != PREFIX_V5 &&
                version != PREFIX_V6 &&
                version != PREFIX_V7 &&
                version != PREFIX_V8 &&
                version != PREFIX_V9 &&
                version != PREFIX_V10 &&
                version != PREFIX_V11 &&
                version != PREFIX_V12)
        ) {
            return null
        }

        val header = sections[1].split(',')
        if (header.size < 2) return null
        val whiteAcc = ((header[0].toIntOrNull() ?: return null) / 10.0).coerceIn(0.0, 100.0)
        val blackAcc = ((header[1].toIntOrNull() ?: return null) / 10.0).coerceIn(0.0, 100.0)

        val (fensByPly, moves) = GameAnalyzer.buildPositions(request.initialFen, request.uciMoves)
        val evalTokens = if (sections[2].isEmpty()) emptyList() else sections[2].split(',')
        if (evalTokens.size != fensByPly.size) return null

        val evalByPly = evalTokens.map { token ->
            val parts = token.split(':')
            val scorePart = parts[0]
            val bestUci = parts.getOrNull(1)?.takeIf { it.length in 4..5 }
            val secondPart = parts.getOrNull(2).orEmpty()
            val wdl1 = decodeWdl(parts.getOrNull(3))
            val wdl2 = decodeWdl(parts.getOrNull(4))
            val pvList = decodePv(parts.getOrNull(5))
            var secondCp: Int? = null
            var secondMate: Int? = null
            if (secondPart.startsWith("m")) {
                secondMate = secondPart.substring(1).toIntOrNull()
            } else if (secondPart.startsWith("c")) {
                secondCp = secondPart.substring(1).toIntOrNull()
            }
            when {
                scorePart == "W" -> EngineEvaluation(
                    isTerminalWhiteWin = true,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate,
                    whiteWdl = wdl1,
                    secondWhiteWdl = wdl2,
                    pvUci = pvList
                )
                scorePart == "B" -> EngineEvaluation(
                    isTerminalBlackWin = true,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate,
                    whiteWdl = wdl1,
                    secondWhiteWdl = wdl2,
                    pvUci = pvList
                )
                scorePart.startsWith("m") -> EngineEvaluation(
                    mateInMovesForWhite = scorePart.substring(1).toIntOrNull() ?: 1,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate,
                    whiteWdl = wdl1,
                    secondWhiteWdl = wdl2,
                    pvUci = pvList
                )
                scorePart.startsWith("c") -> EngineEvaluation(
                    whiteCentipawns = scorePart.substring(1).toIntOrNull() ?: 0,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate,
                    whiteWdl = wdl1,
                    secondWhiteWdl = wdl2,
                    pvUci = pvList
                )
                else -> EngineEvaluation(
                    whiteCentipawns = 0,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate,
                    whiteWdl = wdl1,
                    secondWhiteWdl = wdl2,
                    pvUci = pvList
                )
            }
        }

        // Legacy GA1-GA11 (except GA3) re-derive classifications and accuracy from saved evals
        // so Lichess's standard σ ∈ [0.5, 12.0] & 50/50 blend apply immediately on open.
        if (version == PREFIX_V1 ||
            version == PREFIX_V2 ||
            version == PREFIX_V4 ||
            version == PREFIX_V5 ||
            version == PREFIX_V6 ||
            version == PREFIX_V7 ||
            version == PREFIX_V8 ||
            version == PREFIX_V9 ||
            version == PREFIX_V10 ||
            version == PREFIX_V11
        ) {
            return GameAnalyzer.computeResult(
                request = request,
                fensByPly = fensByPly,
                moves = moves,
                evalByPly = evalByPly
            )
        }

        val classifications = mutableMapOf<Int, MoveClassification>()
        val whiteCounts = MoveClassification.entries.associateWith { 0 }.toMutableMap()
        val blackCounts = MoveClassification.entries.associateWith { 0 }.toMutableMap()
        val startSide = Board().apply {
            if (fensByPly.first() != Constants.startStandardFENPosition) {
                runCatching { loadFromFen(fensByPly.first()) }
            }
        }.sideToMove

        if (sections[3].isNotEmpty()) {
            for (entry in sections[3].split(',')) {
                val eq = entry.indexOf('=')
                if (eq <= 0) continue
                val ply = entry.substring(0, eq).toIntOrNull() ?: continue
                val ord = entry.substring(eq + 1).toIntOrNull() ?: continue
                val cls = MoveClassification.entries.getOrNull(ord) ?: continue
                if (ply !in 1..moves.size) continue
                classifications[ply] = cls
                val moverIsWhite = if (ply % 2 == 1) startSide == Side.WHITE else startSide == Side.BLACK
                if (moverIsWhite) {
                    whiteCounts[cls] = (whiteCounts[cls] ?: 0) + 1
                } else {
                    blackCounts[cls] = (blackCounts[cls] ?: 0) + 1
                }
            }
        }

        return GameAnalysisResult(
            request = request,
            whiteAccuracy = whiteAcc,
            blackAccuracy = blackAcc,
            whiteCounts = whiteCounts.toMap(),
            blackCounts = blackCounts.toMap(),
            evalByPly = evalByPly,
            classificationsByPly = classifications.toMap(),
            fensByPly = fensByPly
        )
    }
}
