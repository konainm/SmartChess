package com.example.stockfishchess.engine

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class StockfishEngine(private val context: Context) {

    companion object {
        private const val TAG = "StockfishEngine"
        const val DEFAULT_NNUE_NAME = "nn-1a298aa575a0.nnue"
        const val ENGINE_VERSION = "sf_19"

        init {
            System.loadLibrary("stockfish_cpu")
            val libName = if (nativeHasDotProd()) "stockfish_dotprod" else "stockfish_neon"
            Log.d(TAG, "Loading native Stockfish library: $libName")
            System.loadLibrary(libName)
        }

        @JvmStatic
        private external fun nativeHasDotProd(): Boolean
    }

    private external fun nativeInit(filesDirPath: String): Boolean
    private external fun nativeLoadNetwork(networkPath: String): Boolean
    private external fun nativeGetBestMove(
        fen: String,
        elo: Int,
        whiteTimeMs: Long,
        blackTimeMs: Long,
        isUnlimited: Boolean,
        maxThinkTimeMs: Long
    ): String?
    private external fun nativeStop()
    private external fun nativeDestroy()

    @Volatile
    private var isInitialized = false

    fun isEngineAvailable(): Boolean = true

    fun getActiveNnueName(): String {
        val marker = File(context.filesDir, "active_nnue.txt")
        if (marker.exists()) {
            val file = File(marker.readText().trim())
            if (file.exists()) return file.name
        }
        return DEFAULT_NNUE_NAME
    }

    private fun ensureDefaultNnueCopied(): File {
        val nnueFile = File(context.filesDir, DEFAULT_NNUE_NAME)
        if (!nnueFile.exists() || nnueFile.length() == 0L) {
            Log.d(TAG, "Copying bundled NNUE network to ${nnueFile.absolutePath}")
            context.assets.open(DEFAULT_NNUE_NAME).use { input ->
                FileOutputStream(nnueFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
        return nnueFile
    }

    suspend fun start(): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!isInitialized) {
                ensureDefaultNnueCopied()
                val ok = nativeInit(context.filesDir.absolutePath)
                if (!ok) {
                    Log.e(TAG, "nativeInit returned false")
                    return@withContext false
                }
                val customMarker = File(context.filesDir, "active_nnue.txt")
                if (customMarker.exists()) {
                    val customPath = customMarker.readText().trim()
                    val customFile = File(customPath)
                    if (customFile.exists() && customFile.length() >= 4) {
                        val header = ByteArray(4)
                        customFile.inputStream().use { it.read(header) }
                        val ver = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
                        if (ver == 0x6A448AFA) {
                            nativeLoadNetwork(customFile.absolutePath)
                        } else {
                            Log.w(TAG, "Ignoring incompatible NNUE file $customPath")
                            customMarker.delete()
                        }
                    }
                }
                isInitialized = true
            }
            Log.d(TAG, "Stockfish JNI engine ready")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing Stockfish JNI engine", e)
            false
        }
    }

    suspend fun loadNetwork(path: String): Boolean = withContext(Dispatchers.IO) {
        if (!isInitialized) {
            start()
        }
        if (isInitialized) {
            nativeLoadNetwork(path)
        } else {
            false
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
        if (!isInitialized) {
            if (!start()) return@withContext null
        }
        Log.d(TAG, "Requesting best move for FEN: $fen (ELO $elo, unlimited=$isUnlimited, maxThinkTimeMs=$maxThinkTimeMs)")
        val move = nativeGetBestMove(fen, elo, whiteTimeMs, blackTimeMs, isUnlimited, maxThinkTimeMs ?: -1L)
        Log.d(TAG, "Best move found: $move")
        move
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
