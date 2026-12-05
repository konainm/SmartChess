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
import kotlin.math.abs
import kotlin.math.exp

data class EngineEvaluation(
    val whiteCentipawns: Int? = null,
    val mateInMovesForWhite: Int? = null,
    val isTerminalWhiteWin: Boolean = false,
    val isTerminalBlackWin: Boolean = false,
    val bestMoveUci: String? = null
) {
    fun whiteAdvantageFraction(): Float {
        if (isTerminalWhiteWin) return 1f
        if (isTerminalBlackWin) return 0f
        if (mateInMovesForWhite != null) {
            return if (mateInMovesForWhite >= 0) 1f else 0f
        }
        val cp = (whiteCentipawns ?: 0).coerceIn(-2000, 2000)
        // Standard Lichess sigmoid mapping centipawns -> winning chances [0.04..0.96]
        val winningChances = 2.0 / (1.0 + exp(-0.00368208 * cp)) - 1.0
        return (0.5 + 0.5 * winningChances).toFloat().coerceIn(0.04f, 0.96f)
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
            val parts = scoreSegment.split(":")
            if (parts.size != 2) return null
            val value = parts[1].toIntOrNull() ?: return null
            val sign = if (isBlackToMove) -1 else 1
            return when (parts[0]) {
                "cp" -> EngineEvaluation(
                    whiteCentipawns = value * sign,
                    bestMoveUci = bestMove
                )
                "mate" -> {
                    if (value == 0) {
                        EngineEvaluation(
                            isTerminalWhiteWin = isBlackToMove,
                            isTerminalBlackWin = !isBlackToMove,
                            bestMoveUci = bestMove
                        )
                    } else {
                        EngineEvaluation(
                            mateInMovesForWhite = value * sign,
                            bestMoveUci = bestMove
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

    private external fun nativeInit(filesDirPath: String): Boolean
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
    private external fun nativeDestroy()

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

    suspend fun start(): Boolean = withContext(Dispatchers.IO) {
        if (isInitialized) return@withContext true
        initMutex.withLock {
            if (isInitialized) return@withLock true
            try {
                ensureNativeLibrariesLoaded()
                ensureDefaultNnueCopied()
                val ok = nativeInit(context.filesDir.absolutePath)
                if (!ok) {
                    Log.e(TAG, "nativeInit returned false")
                    return@withLock false
                }
                isInitialized = true
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Stockfish JNI engine ready")
                }
                true
            } catch (e: Exception) {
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
        if (!isInitialized && !start()) return@withContext null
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
        if (!isInitialized && !start()) return@withContext null
        val raw = nativeEvaluatePosition(fen, maxThinkTimeMs) ?: return@withContext null
        val sp = fen.indexOf(' ')
        val isBlackToMove = sp > 0 && fen.getOrNull(sp + 1) == 'b'
        EngineEvaluation.parseNativeScore(raw, isBlackToMove)
    }

    fun stop() {
        if (isInitialized) {
            nativeStop()
        }
    }

    fun destroy() {
        if (isInitialized) {
            nativeDestroy()
            isInitialized = false
        }
    }
}
