package com.example.stockfishchess.engine

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.stockfishchess.BuildConfig
import com.example.stockfishchess.game.FenValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.exp

/**
 * Stockfish 19 native UCI_ShowWDL output: permille integers (W + D + L == 1000),
 * normalized to White's perspective inside [EngineEvaluation].
 */
data class Wdl(
    val win: Int,
    val draw: Int,
    val loss: Int
) {
    /** Expected points in [0.0, 1.0]. */
    fun expectedPoints(): Double = ((win + 0.5 * draw) / 1000.0).coerceIn(0.0, 1.0)

    /** Win percentage in [0.0, 100.0]. */
    fun winPercent(): Double = expectedPoints() * 100.0

    /** Flips perspective between White and Black. */
    fun flipped(): Wdl = Wdl(win = loss, draw = draw, loss = win)
}

data class EngineEvaluation(
    val whiteCentipawns: Int? = null,
    val mateInMovesForWhite: Int? = null,
    val isTerminalWhiteWin: Boolean = false,
    val isTerminalBlackWin: Boolean = false,
    val bestMoveUci: String? = null,
    val secondWhiteCentipawns: Int? = null,
    val secondMateInMovesForWhite: Int? = null,
    val whiteWdl: Wdl? = null,
    val secondWhiteWdl: Wdl? = null,
    val pvUci: List<String> = emptyList()
) {
    /**
     * Expected Points (0.00 = guaranteed Black win, 0.50 = equal, 1.00 = guaranteed White win).
     * Defaults to Lichess's human-calibrated logistic sigmoid (clamped to ±1000 cp) to match
     * Lichess's accuracy curve and prevent Stockfish 19's steeper 3650-Elo LTC WDL cliff from
     * over-penalizing normal human inaccuracies. Native WDL can still be queried explicitly via
     * [preferNativeWdl] = true or when only WDL is populated.
     */
    fun whiteExpectedPoints(preferNativeWdl: Boolean = false): Double {
        if (isTerminalWhiteWin) return 1.0
        if (isTerminalBlackWin) return 0.0
        if (mateInMovesForWhite != null) {
            return if (mateInMovesForWhite >= 0) 1.0 else 0.0
        }
        if ((preferNativeWdl || whiteCentipawns == null) && whiteWdl != null) {
            return whiteWdl.expectedPoints()
        }
        val cp = (whiteCentipawns ?: 0).coerceIn(-LICHESS_CP_CAP, LICHESS_CP_CAP)
        return (0.5 + 0.5 * (2.0 / (1.0 + exp(LICHESS_MULTIPLIER * cp)) - 1.0)).coerceIn(0.0, 1.0)
    }

    /**
     * Win% in [0.0, 100.0] from White's perspective.
     */
    fun whiteWinPercent(preferNativeWdl: Boolean = false): Double =
        whiteExpectedPoints(preferNativeWdl) * 100.0

    /**
     * Expected Points for the engine's 2nd-best move (from MultiPV=2), or `null` if unavailable
     * (e.g., only 1 legal move or legacy single-PV cache entry).
     */
    fun secondWhiteExpectedPoints(preferNativeWdl: Boolean = false): Double? {
        if (secondMateInMovesForWhite != null) {
            return if (secondMateInMovesForWhite >= 0) 1.0 else 0.0
        }
        if ((preferNativeWdl || secondWhiteCentipawns == null) && secondWhiteWdl != null) {
            return secondWhiteWdl.expectedPoints()
        }
        val cp = secondWhiteCentipawns ?: return null
        return (0.5 + 0.5 * (2.0 / (1.0 + exp(LICHESS_MULTIPLIER * cp.coerceIn(-LICHESS_CP_CAP, LICHESS_CP_CAP))) - 1.0))
            .coerceIn(0.0, 1.0)
    }

    fun whiteAdvantageFraction(): Float {
        if (isTerminalWhiteWin) return 1f
        if (isTerminalBlackWin) return 0f
        if (mateInMovesForWhite != null) {
            return if (mateInMovesForWhite >= 0) 1f else 0f
        }
        return whiteExpectedPoints().toFloat().coerceIn(0.04f, 0.96f)
    }

    fun isWhiteAhead(): Boolean {
        if (isTerminalWhiteWin) return true
        if (isTerminalBlackWin) return false
        if (mateInMovesForWhite != null) return mateInMovesForWhite >= 0
        return (whiteCentipawns ?: 0) >= 0
    }

    fun formattedLabel(): String {
        if (isTerminalWhiteWin) return "1-0"
        if (isTerminalBlackWin) return "0-1"
        if (mateInMovesForWhite != null) {
            val moves = abs(mateInMovesForWhite).coerceAtLeast(1)
            return if (mateInMovesForWhite > 0) "M$moves" else "-M$moves"
        }
        val cp = whiteCentipawns ?: 0
        if (cp == 0) return "0.0"
        val pawns = cp / 100.0
        return if (cp > 0) {
            String.format(Locale.US, "+%.1f", pawns)
        } else {
            String.format(Locale.US, "%.1f", pawns)
        }
    }

    companion object {
        private const val LICHESS_MULTIPLIER = -0.00368208
        private const val LICHESS_CP_CAP = 1000

        private fun parseWdlCsv(raw: String?, isBlackToMove: Boolean): Wdl? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.trim().split(",")
            if (parts.size != 3) return null
            val w = parts[0].toIntOrNull() ?: return null
            val d = parts[1].toIntOrNull() ?: return null
            val l = parts[2].toIntOrNull() ?: return null
            if (w < 0 || d < 0 || l < 0 || (w + d + l) <= 0) return null
            val stmWdl = Wdl(win = w, draw = d, loss = l)
            return if (isBlackToMove) stmWdl.flipped() else stmWdl
        }

        private fun parsePvCsv(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.trim()
                .split(",")
                .map { it.trim().lowercase() }
                .filter { it.length in 4..5 }
        }

        fun parseNativeScore(raw: String, isBlackToMove: Boolean): EngineEvaluation? {
            val segments = raw.split("|")
            val scoreSegment = segments.firstOrNull() ?: return null
            val pvList = parsePvCsv(segments.getOrNull(5))
            val bestMove = segments.getOrNull(1)?.trim()?.lowercase()?.takeIf { it.length in 4..5 }
                ?: pvList.firstOrNull()
            val secondSegment = segments.getOrNull(2)?.trim().orEmpty()
            val primaryWdl = parseWdlCsv(segments.getOrNull(3), isBlackToMove)
            val secondWdl = parseWdlCsv(segments.getOrNull(4), isBlackToMove)
            val parts = scoreSegment.split(":")
            if (parts.size != 2) return null
            val value = parts[1].toIntOrNull() ?: return null
            val sign = if (isBlackToMove) -1 else 1

            var secondCp: Int? = null
            var secondMate: Int? = null
            if (secondSegment.isNotEmpty()) {
                val secondParts = secondSegment.split(":")
                if (secondParts.size == 2) {
                    val secondVal = secondParts[1].toIntOrNull()
                    if (secondVal != null) {
                        when (secondParts[0]) {
                            "cp" -> secondCp = secondVal * sign
                            "mate" -> secondMate = if (secondVal == 0) (if (isBlackToMove) 1 else -1) else secondVal * sign
                        }
                    }
                }
            }

            return when (parts[0]) {
                "cp" -> EngineEvaluation(
                    whiteCentipawns = value * sign,
                    bestMoveUci = bestMove,
                    secondWhiteCentipawns = secondCp,
                    secondMateInMovesForWhite = secondMate,
                    whiteWdl = primaryWdl,
                    secondWhiteWdl = secondWdl,
                    pvUci = pvList
                )
                "mate" -> {
                    if (value == 0) {
                        EngineEvaluation(
                            isTerminalWhiteWin = isBlackToMove,
                            isTerminalBlackWin = !isBlackToMove,
                            bestMoveUci = bestMove,
                            secondWhiteCentipawns = secondCp,
                            secondMateInMovesForWhite = secondMate,
                            whiteWdl = primaryWdl,
                            secondWhiteWdl = secondWdl,
                            pvUci = pvList
                        )
                    } else {
                        EngineEvaluation(
                            mateInMovesForWhite = value * sign,
                            bestMoveUci = bestMove,
                            secondWhiteCentipawns = secondCp,
                            secondMateInMovesForWhite = secondMate,
                            whiteWdl = primaryWdl,
                            secondWhiteWdl = secondWdl,
                            pvUci = pvList
                        )
                    }
                }
                else -> null
            }
        }
    }
}

@Immutable
data class LivePvLine(
    val rank: Int,
    val whiteCentipawns: Int? = null,
    val mateInMovesForWhite: Int? = null,
    val uciMoves: List<String> = emptyList(),
    val depth: Int = 0
) {
    fun formatEval(): String {
        if (mateInMovesForWhite != null) {
            val moves = abs(mateInMovesForWhite).coerceAtLeast(1)
            return if (mateInMovesForWhite >= 0) "+M$moves" else "-M$moves"
        }
        val cp = whiteCentipawns ?: 0
        val pawns = cp / 100.0
        return when {
            cp >= 10 -> String.format(Locale.US, "+%.1f", pawns)
            cp <= -10 -> String.format(Locale.US, "%.1f", pawns)
            else -> "0.0"
        }
    }

    fun isWhiteAdvantage(): Boolean {
        if (mateInMovesForWhite != null) return mateInMovesForWhite >= 0
        return (whiteCentipawns ?: 0) >= 0
    }

    fun toEngineEvaluation(secondLine: LivePvLine? = null): EngineEvaluation = EngineEvaluation(
        whiteCentipawns = whiteCentipawns,
        mateInMovesForWhite = mateInMovesForWhite,
        bestMoveUci = uciMoves.firstOrNull(),
        secondWhiteCentipawns = secondLine?.whiteCentipawns,
        secondMateInMovesForWhite = secondLine?.mateInMovesForWhite,
        pvUci = uciMoves.take(4)
    )
}

@Immutable
data class LiveMultiPvSnapshot(
    val fen: String,
    val depth: Int,
    val lines: List<LivePvLine>,
    val isFinal: Boolean = false
) {
    fun toPrimaryEvaluation(): EngineEvaluation? {
        val top = lines.firstOrNull() ?: return null
        return top.toEngineEvaluation(lines.getOrNull(1))
    }

    companion object {
        fun parseNativeStreamPayload(raw: String, fen: String): LiveMultiPvSnapshot? {
            val trimmed = raw.trim()
            val pipeIdx = trimmed.indexOf('|')
            if (pipeIdx <= 0) return null
            val isFinal = trimmed.substring(0, pipeIdx) == "1"
            val body = trimmed.substring(pipeIdx + 1)
            if (body.isEmpty()) return null

            val sp = fen.indexOf(' ')
            val isBlackToMove = sp > 0 && fen.getOrNull(sp + 1) == 'b'

            val parsedLines = mutableListOf<LivePvLine>()
            for (segment in body.split(';')) {
                val parts = segment.split(':')
                if (parts.size < 5) continue
                val rank = parts[0].toIntOrNull() ?: continue
                val kind = parts[1]
                val rawVal = parts[2].toIntOrNull() ?: continue
                val depth = parts[3].toIntOrNull() ?: continue
                val ucis = parts[4].split(',')
                    .map { it.trim().lowercase() }
                    .filter { it.length in 4..5 }
                if (ucis.isEmpty()) continue

                val signedVal = if (isBlackToMove) -rawVal else rawVal
                val line = when (kind) {
                    "mate" -> LivePvLine(
                        rank = rank,
                        mateInMovesForWhite = signedVal,
                        uciMoves = ucis,
                        depth = depth
                    )
                    "cp" -> LivePvLine(
                        rank = rank,
                        whiteCentipawns = signedVal,
                        uciMoves = ucis,
                        depth = depth
                    )
                    else -> continue
                }
                parsedLines.add(line)
            }
            if (parsedLines.isEmpty()) return null
            val sorted = parsedLines.sortedBy { it.rank }
            val topDepth = sorted.maxOf { it.depth }
            return LiveMultiPvSnapshot(
                fen = fen,
                depth = topDepth,
                lines = sorted,
                isFinal = isFinal
            )
        }
    }
}

class StockfishEngine(private val context: Context) {
    fun interface MultiPvCallback {
        fun onUpdate(encoded: String)
    }

    companion object {
        private const val TAG = "StockfishEngine"
        const val DEFAULT_NNUE_NAME = "nn-1a298aa575a0.nnue"
        private const val NNUE_COPY_BUFFER_BYTES = 256 * 1024

        @Volatile
        private var nativeLibsLoaded = false

        private val nextOwnerId = AtomicLong(1L)
        private val nextPoolId = AtomicLong(1L)

        @Synchronized
        private fun ensureNativeLibrariesLoaded() {
            if (nativeLibsLoaded) return
            System.loadLibrary("stockfish_cpu")
            val libName = if (nativeHasDotProd()) "stockfish_dotprod" else "stockfish_neon"
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Loading native Stockfish library: $libName")
            }
            System.loadLibrary(libName)
            nativeLibsLoaded = true
        }

        @JvmStatic
        private external fun nativeHasDotProd(): Boolean
    }

    private val ownerId: Long = nextOwnerId.getAndIncrement()

    private external fun nativeInit(filesDirPath: String, ownerId: Long): Boolean
    private external fun nativeIsReady(): Boolean
    private external fun nativeGetBestMove(
        fen: String,
        elo: Int,
        whiteTimeMs: Long,
        blackTimeMs: Long,
        isUnlimited: Boolean,
        maxThinkTimeMs: Long
    ): String?
    private external fun nativePrepareAnalysis(hashMB: Int)
    private external fun nativeOpenAnalysisPool(poolId: Long, hashMB: Int): Int
    private external fun nativeStopAnalysisPool(poolId: Long)
    private external fun nativeCloseAnalysisPool(poolId: Long)
    private external fun nativeEvaluateOnWorker(
        poolId: Long,
        workerIndex: Int,
        startFen: String,
        movesSpaceSeparated: String,
        maxDepth: Int,
        maxNodes: Long,
        hashMB: Int,
        clearHashBefore: Boolean
    ): String?
    private external fun nativeEvaluatePosition(
        startFen: String,
        movesSpaceSeparated: String,
        maxDepth: Int,
        maxNodes: Long,
        hashMB: Int,
        clearHashBefore: Boolean
    ): String?
    private external fun nativeGetLiveHint(
        startFen: String,
        movesSpaceSeparated: String,
        maxDepth: Int,
        maxNodes: Long
    ): String?
    private external fun nativeStreamMultiPv(
        startFen: String,
        movesSpaceSeparated: String,
        multiPv: Int,
        maxDepth: Int,
        maxNodes: Long,
        callback: MultiPvCallback
    )
    private external fun nativeStop()
    private external fun nativeDestroy(ownerId: Long)

    private val initMutex = Mutex()

    @Volatile
    private var isInitialized = false

    private fun ensureDefaultNnueCopied(): File {
        val nnueFile = File(context.filesDir, DEFAULT_NNUE_NAME)
        if (!nnueFile.exists() || nnueFile.length() == 0L) {
            val tmpFile = File(context.filesDir, "$DEFAULT_NNUE_NAME.tmp")
            context.assets.open(DEFAULT_NNUE_NAME).use { input ->
                FileOutputStream(tmpFile).use { output ->
                    input.copyTo(output, bufferSize = NNUE_COPY_BUFFER_BYTES)
                    output.fd.sync()
                }
            }
            if (!tmpFile.renameTo(nnueFile)) {
                tmpFile.copyTo(nnueFile, overwrite = true)
                tmpFile.delete()
            }
        }
        return nnueFile
    }

    private fun isNativeEngineAlive(): Boolean =
        isInitialized && nativeLibsLoaded && runCatching { nativeIsReady() }.getOrDefault(false)

    suspend fun start(): Boolean = withContext(Dispatchers.IO) {
        if (isNativeEngineAlive()) return@withContext true
        initMutex.withLock {
            if (isNativeEngineAlive()) return@withLock true
            try {
                ensureNativeLibrariesLoaded()
                ensureDefaultNnueCopied()
                val ok = nativeInit(context.filesDir.absolutePath, ownerId)
                if (!ok) {
                    isInitialized = false
                    Log.e(TAG, "nativeInit returned false")
                    return@withLock false
                }
                isInitialized = true
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Stockfish JNI engine ready (owner=$ownerId)")
                }
                true
            } catch (e: Exception) {
                isInitialized = false
                Log.e(TAG, "Error initializing Stockfish JNI engine", e)
                false
            }
        }
    }

    suspend fun getBestMove(
        fen: String,
        elo: Int = 3650,
        whiteTimeMs: Long = 0L,
        blackTimeMs: Long = 0L,
        isUnlimited: Boolean = true,
        maxThinkTimeMs: Long? = null
    ): String? = withContext(Dispatchers.IO) {
        if (!FenValidator.isStructurallyValid(fen)) return@withContext null
        if (!isNativeEngineAlive() && !start()) return@withContext null
        val move = nativeGetBestMove(fen, elo, whiteTimeMs, blackTimeMs, isUnlimited, maxThinkTimeMs ?: -1L)
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Best move found: $move")
        }
        move
    }

    suspend fun prepareDeterministicAnalysis(hashMB: Int = 64) = withContext(Dispatchers.IO) {
        if (!isNativeEngineAlive() && !start()) return@withContext
        nativePrepareAnalysis(hashMB)
    }

    /**
     * Opens a generation-isolated parallel pool of independent single-threaded (`Threads = 1`)
     * Stockfish 19 workers sized safely for the device's RAM & CPU cores (up to 4 workers on
     * 10GB+ devices). Returns `(poolId, workerCount)`.
     */
    suspend fun openAnalysisPool(hashMB: Int = 16): Pair<Long, Int> = withContext(Dispatchers.IO) {
        if (!isNativeEngineAlive() && !start()) return@withContext (0L to 0)
        val poolId = nextPoolId.getAndIncrement()
        poolId to nativeOpenAnalysisPool(poolId, hashMB)
    }

    /**
     * Signals all workers belonging to [poolId] (or any active pool when `0L`) to stop immediately.
     */
    fun stopAnalysisPool(poolId: Long = 0L) {
        if (isNativeEngineAlive()) {
            nativeStopAnalysisPool(poolId)
        }
    }

    /**
     * Stops and destroys all temporary analysis workers created by [openAnalysisPool],
     * immediately releasing their native memory while keeping the primary engine alive.
     */
    suspend fun closeAnalysisPool(poolId: Long = 0L) = withContext(Dispatchers.IO) {
        if (isNativeEngineAlive()) {
            nativeCloseAnalysisPool(poolId)
        }
    }

    suspend fun evaluatePositionOnWorker(
        poolId: Long,
        workerIndex: Int,
        fen: String,
        startFen: String = fen,
        uciMovesUpToPosition: List<String> = emptyList(),
        maxDepth: Int = 18,
        maxNodes: Long = 750_000L,
        hashMB: Int = 32,
        clearHashBefore: Boolean = false
    ): EngineEvaluation? = withContext(Dispatchers.IO) {
        if (poolId <= 0L) return@withContext null
        if (!FenValidator.isStructurallyValid(fen)) return@withContext null
        if (!FenValidator.isStructurallyValid(startFen)) return@withContext null
        if (!isNativeEngineAlive()) return@withContext null
        val movesArg = if (uciMovesUpToPosition.isEmpty()) "" else uciMovesUpToPosition.joinToString(" ")
        val raw = nativeEvaluateOnWorker(
            poolId = poolId,
            workerIndex = workerIndex,
            startFen = startFen,
            movesSpaceSeparated = movesArg,
            maxDepth = maxDepth,
            maxNodes = maxNodes,
            hashMB = hashMB,
            clearHashBefore = clearHashBefore
        ) ?: return@withContext null
        val sp = fen.indexOf(' ')
        val isBlackToMove = sp > 0 && fen.getOrNull(sp + 1) == 'b'
        EngineEvaluation.parseNativeScore(raw, isBlackToMove)
    }

    suspend fun evaluatePosition(
        fen: String,
        startFen: String = fen,
        uciMovesUpToPosition: List<String> = emptyList(),
        maxDepth: Int = 14,
        maxNodes: Long = 150_000L,
        hashMB: Int = 16,
        clearHashBefore: Boolean = true
    ): EngineEvaluation? = withContext(Dispatchers.IO) {
        if (!FenValidator.isStructurallyValid(fen)) return@withContext null
        if (!FenValidator.isStructurallyValid(startFen)) return@withContext null
        if (!isNativeEngineAlive() && !start()) return@withContext null
        val movesArg = if (uciMovesUpToPosition.isEmpty()) "" else uciMovesUpToPosition.joinToString(" ")
        val raw = nativeEvaluatePosition(
            startFen = startFen,
            movesSpaceSeparated = movesArg,
            maxDepth = maxDepth,
            maxNodes = maxNodes,
            hashMB = hashMB,
            clearHashBefore = clearHashBefore
        ) ?: return@withContext null
        val sp = fen.indexOf(' ')
        val isBlackToMove = sp > 0 && fen.getOrNull(sp + 1) == 'b'
        EngineEvaluation.parseNativeScore(raw, isBlackToMove)
    }

    /**
     * Multi-core `MultiPV = 1` best-move search for live gameplay Hints (using all CPU cores and
     * the existing optimal hash table with full move-history repetition context and stop safety).
     */
    suspend fun getLiveHint(
        startFen: String,
        uciMovesUpToPosition: List<String> = emptyList(),
        maxDepth: Int = 20,
        maxNodes: Long = 3_000_000L
    ): String? = withContext(Dispatchers.IO) {
        if (!FenValidator.isStructurallyValid(startFen)) return@withContext null
        if (!isNativeEngineAlive() && !start()) return@withContext null
        val movesArg = if (uciMovesUpToPosition.isEmpty()) "" else uciMovesUpToPosition.joinToString(" ")
        nativeGetLiveHint(
            startFen = startFen,
            movesSpaceSeparated = movesArg,
            maxDepth = maxDepth,
            maxNodes = maxNodes
        )?.trim()?.lowercase()?.takeIf { it.length in 4..5 }
    }

    /**
     * Streams progressive multi-core Stockfish 19 MultiPV snapshots (default top 3 lines up to
     * Depth 22 / 6M nodes) for interactive Game Review exploration. Cancelling collection stops
     * the native search immediately.
     */
    fun streamMultiPv(
        fen: String,
        startFen: String = fen,
        uciMovesUpToPosition: List<String> = emptyList(),
        multiPv: Int = 3,
        maxDepth: Int = 22,
        maxNodes: Long = 6_000_000L
    ): Flow<LiveMultiPvSnapshot> = callbackFlow {
        if (!FenValidator.isStructurallyValid(fen) || !FenValidator.isStructurallyValid(startFen)) {
            close()
            return@callbackFlow
        }
        if (!isNativeEngineAlive() && !start()) {
            close()
            return@callbackFlow
        }
        val movesArg = if (uciMovesUpToPosition.isEmpty()) "" else uciMovesUpToPosition.joinToString(" ")
        val callback = MultiPvCallback { encoded ->
            val snapshot = LiveMultiPvSnapshot.parseNativeStreamPayload(encoded, fen)
            if (snapshot != null) {
                trySend(snapshot)
            }
        }
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null && isNativeEngineAlive()) {
                nativeStop()
            }
        }
        try {
            nativeStreamMultiPv(
                startFen = startFen,
                movesSpaceSeparated = movesArg,
                multiPv = multiPv.coerceIn(1, 3),
                maxDepth = maxDepth.coerceIn(1, 30),
                maxNodes = maxNodes.coerceIn(10_000L, 12_000_000L),
                callback = callback
            )
        } finally {
            cancelHandle?.dispose()
            close()
        }
    }.flowOn(Dispatchers.IO)

    fun stop() {
        if (isNativeEngineAlive()) {
            nativeStop()
        }
    }

    fun destroy() {
        if (isInitialized && nativeLibsLoaded) {
            nativeDestroy(ownerId)
            isInitialized = false
        }
    }
}
