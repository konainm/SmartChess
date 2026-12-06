package com.example.stockfishchess.engine

import android.content.Context
import android.util.Log
import com.example.stockfishchess.BuildConfig
import com.example.stockfishchess.game.FenValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.exp

data class EngineEvaluation(
    val whiteCentipawns: Int? = null,
    val mateInMovesForWhite: Int? = null,
    val isTerminalWhiteWin: Boolean = false,
    val isTerminalBlackWin: Boolean = false,
    val bestMoveUci: String? = null,
    val secondWhiteCentipawns: Int? = null,
    val secondMateInMovesForWhite: Int? = null
) {
    /**
     * Pure Expected Points (0.00 = guaranteed Black win, 0.50 = equal, 1.00 = guaranteed White win)
     * using the standard logistic win-probability curve.
     */
    fun whiteExpectedPoints(): Double {
        if (isTerminalWhiteWin) return 1.0
        if (isTerminalBlackWin) return 0.0
        if (mateInMovesForWhite != null) {
            return if (mateInMovesForWhite >= 0) 1.0 else 0.0
        }
        val cp = (whiteCentipawns ?: 0).coerceIn(-3000, 3000)
        return (1.0 / (1.0 + exp(-0.00368208 * cp))).coerceIn(0.0, 1.0)
    }

    /**
     * Expected Points for the engine's 2nd-best move (from MultiPV=2), or `null` if unavailable
     * (e.g., only 1 legal move or legacy single-PV cache entry).
     */
    fun secondWhiteExpectedPoints(): Double? {
        if (secondMateInMovesForWhite != null) {
            return if (secondMateInMovesForWhite >= 0) 1.0 else 0.0
        }
        val cp = secondWhiteCentipawns ?: return null
        return (1.0 / (1.0 + exp(-0.00368208 * cp.coerceIn(-3000, 3000)))).coerceIn(0.0, 1.0)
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
        fun parseNativeScore(raw: String, isBlackToMove: Boolean): EngineEvaluation? {
            val segments = raw.split("|")
            val scoreSegment = segments.firstOrNull() ?: return null
            val bestMove = segments.getOrNull(1)?.trim()?.lowercase()?.takeIf { it.length in 4..5 }
            val secondSegment = segments.getOrNull(2)?.trim().orEmpty()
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
                    secondMateInMovesForWhite = secondMate
                )
                "mate" -> {
                    if (value == 0) {
                        EngineEvaluation(
                            isTerminalWhiteWin = isBlackToMove,
                            isTerminalBlackWin = !isBlackToMove,
                            bestMoveUci = bestMove,
                            secondWhiteCentipawns = secondCp,
                            secondMateInMovesForWhite = secondMate
                        )
                    } else {
                        EngineEvaluation(
                            mateInMovesForWhite = value * sign,
                            bestMoveUci = bestMove,
                            secondWhiteCentipawns = secondCp,
                            secondMateInMovesForWhite = secondMate
                        )
                    }
                }
                else -> null
            }
        }
    }
}

class StockfishEngine(private val context: Context) {

    companion object {
        private const val TAG = "StockfishEngine"
        const val DEFAULT_NNUE_NAME = "nn-1a298aa575a0.nnue"
        private const val NNUE_COPY_BUFFER_BYTES = 256 * 1024

        @Volatile
        private var nativeLibsLoaded = false

        private val nextOwnerId = AtomicLong(1L)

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
    private external fun nativeEvaluatePosition(fen: String, maxThinkTimeMs: Long): String?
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

    suspend fun evaluatePosition(
        fen: String,
        maxThinkTimeMs: Long = 260L
    ): EngineEvaluation? = withContext(Dispatchers.IO) {
        if (!FenValidator.isStructurallyValid(fen)) return@withContext null
        if (!isNativeEngineAlive() && !start()) return@withContext null
        val raw = nativeEvaluatePosition(fen, maxThinkTimeMs) ?: return@withContext null
        val sp = fen.indexOf(' ')
        val isBlackToMove = sp > 0 && fen.getOrNull(sp + 1) == 'b'
        EngineEvaluation.parseNativeScore(raw, isBlackToMove)
    }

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
