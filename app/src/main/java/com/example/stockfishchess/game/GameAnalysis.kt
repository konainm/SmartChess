package com.example.stockfishchess.game

import androidx.compose.runtime.Immutable
import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlin.math.exp
import kotlin.math.roundToInt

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
        val whiteMoveAccuracies = mutableListOf<Double>()
        val blackMoveAccuracies = mutableListOf<Double>()

        for (ply in 1..moves.size) {
            val boardBefore = boards.getOrNull(ply - 1) ?: continue
            val boardAfter = boards.getOrNull(ply) ?: continue
            val evalBefore = evalByPly.getOrNull(ply - 1) ?: EngineEvaluation(whiteCentipawns = 0)
            val evalAfter = evalByPly.getOrNull(ply) ?: EngineEvaluation(whiteCentipawns = 0)
            val evalTwoPliesAgo = if (ply >= 2) evalByPly.getOrNull(ply - 2) else null
            val move = moves[ply - 1]
            val moverSide = boardBefore.sideToMove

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
                isBookMoveOverride = ply <= bookPlyLimit
            )

            if (classification != null) {
                classifications[ply] = classification
                if (moverSide == Side.WHITE) {
                    whiteCounts[classification] = (whiteCounts[classification] ?: 0) + 1
                } else {
                    blackCounts[classification] = (blackCounts[classification] ?: 0) + 1
                }
            }

            val moveAccuracy = computeMoveAccuracy(
                moverSide = moverSide,
                evalBefore = evalBefore,
                evalAfter = evalAfter,
                classification = classification
            )
            if (moverSide == Side.WHITE) {
                whiteMoveAccuracies.add(moveAccuracy)
            } else {
                blackMoveAccuracies.add(moveAccuracy)
            }
        }

        val whiteAccuracy = aggregateAccuracy(whiteMoveAccuracies)
        val blackAccuracy = aggregateAccuracy(blackMoveAccuracies)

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

    /**
     * 10-category Expected Points move accuracy on a 0..100 scale.
     * Top engine moves and opening theory score 100.0; sub-optimal moves decay smoothly
     * with Expected Points loss, calibrated to each of the 10 move classification tiers.
     */
    internal fun computeMoveAccuracy(
        moverSide: Side,
        evalBefore: EngineEvaluation,
        evalAfter: EngineEvaluation,
        classification: MoveClassification?
    ): Double {
        when (classification) {
            MoveClassification.BOOK,
            MoveClassification.BRILLIANT,
            MoveClassification.GREAT,
            MoveClassification.BEST -> return 100.0
            else -> Unit
        }
        val beforeWhite = evalBefore.whiteExpectedPoints() * 100.0
        val afterWhite = evalAfter.whiteExpectedPoints() * 100.0
        val beforeMover = if (moverSide == Side.WHITE) beforeWhite else (100.0 - beforeWhite)
        val afterMover = if (moverSide == Side.WHITE) afterWhite else (100.0 - afterWhite)
        val winDrop = (beforeMover - afterMover).coerceAtLeast(0.0)
        val rawCurve = (103.1668 * exp(-0.04354 * winDrop) - 3.1669).coerceIn(0.0, 100.0)

        return when (classification) {
            MoveClassification.EXCELLENT -> rawCurve.coerceIn(88.0, 99.0)
            MoveClassification.GOOD -> rawCurve.coerceIn(72.0, 88.0)
            MoveClassification.INACCURACY -> rawCurve.coerceIn(50.0, 72.0)
            MoveClassification.MISTAKE -> rawCurve.coerceIn(22.0, 50.0)
            MoveClassification.MISS -> rawCurve.coerceIn(18.0, 42.0)
            MoveClassification.BLUNDER -> rawCurve.coerceIn(0.0, 22.0)
            else -> rawCurve
        }
    }

    /**
     * Blends arithmetic and harmonic means (CAPS2 / Lichess style) so blunders, misses,
     * and mistakes meaningfully lower overall game accuracy while clean games stay near 100%.
     */
    private fun aggregateAccuracy(moveAccuracies: List<Double>): Double {
        if (moveAccuracies.isEmpty()) return 0.0
        val arithmeticMean = moveAccuracies.average()
        if (arithmeticMean <= 0.0) return 0.0
        val reciprocalSum = moveAccuracies.sumOf { 1.0 / it.coerceAtLeast(5.0) }
        val harmonicMean = moveAccuracies.size / reciprocalSum
        val blended = 0.5 * arithmeticMean + 0.5 * harmonicMean
        return ((blended * 10.0).roundToInt() / 10.0).coerceIn(0.0, 100.0)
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

    fun encode(result: GameAnalysisResult): String {
        val sb = StringBuilder()
        sb.append(PREFIX_V3).append(';')
        sb.append((result.whiteAccuracy * 10.0).roundToInt()).append(',')
        sb.append((result.blackAccuracy * 10.0).roundToInt()).append(",0,0;")

        // Encode per-ply evaluations separated by ',' as <pv1>[:<bestUci>[:<pv2>]]
        for (i in result.evalByPly.indices) {
            if (i > 0) sb.append(',')
            val e = result.evalByPly[i]
            when {
                e.isTerminalWhiteWin -> sb.append('W')
                e.isTerminalBlackWin -> sb.append('B')
                e.mateInMovesForWhite != null -> sb.append('m').append(e.mateInMovesForWhite)
                else -> sb.append('c').append(e.whiteCentipawns ?: 0)
            }
            val secondToken = when {
                e.secondMateInMovesForWhite != null -> "m${e.secondMateInMovesForWhite}"
                e.secondWhiteCentipawns != null -> "c${e.secondWhiteCentipawns}"
                else -> null
            }
            val bestUci = e.bestMoveUci?.takeIf { it.isNotBlank() }
            if (bestUci != null || secondToken != null) {
                sb.append(':').append(bestUci.orEmpty())
                if (secondToken != null) {
                    sb.append(':').append(secondToken)
                }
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
        if (sections.size < 4 || (version != PREFIX_V1 && version != PREFIX_V2 && version != PREFIX_V3)) return null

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
                    secondMateInMovesForWhite = secondMate
                )
                scorePart == "B" -> EngineEvaluation(
                    isTerminalBlackWin = true,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate
                )
                scorePart.startsWith("m") -> EngineEvaluation(
                    mateInMovesForWhite = scorePart.substring(1).toIntOrNull() ?: 1,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate
                )
                scorePart.startsWith("c") -> EngineEvaluation(
                    whiteCentipawns = scorePart.substring(1).toIntOrNull() ?: 0,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate
                )
                else -> EngineEvaluation(
                    whiteCentipawns = 0,
                    bestMoveUci = bestUci,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate
                )
            }
        }

        // Legacy GA1 / GA2 payloads used the old 6-category ordinal table and old accuracy curve.
        // Re-derive the full 10-category classifications and updated accuracy directly from the saved evaluations.
        if (version != PREFIX_V3) {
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
