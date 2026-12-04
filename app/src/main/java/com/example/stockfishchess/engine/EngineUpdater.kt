package com.example.stockfishchess.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class UpdateResult(
    val success: Boolean,
    val message: String,
    val updatedNetworkPath: String? = null
)

class EngineUpdater(private val context: Context) {
    private val client = OkHttpClient()

    companion object {
        // Stockfish 19 NNUE format version (from nnue_common.h)
        private const val COMPATIBLE_NNUE_VERSION = 0x6A448AFA
    }

    suspend fun checkAndUpdateEngine(onProgress: (Int) -> Unit): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val releaseReq = Request.Builder()
                .url("https://api.github.com/repos/official-stockfish/Stockfish/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()

            val releaseResp = client.newCall(releaseReq).execute()
            val latestTag = if (releaseResp.isSuccessful) {
                val json = JSONObject(releaseResp.body?.string() ?: "{}")
                json.optString("tag_name", StockfishEngine.ENGINE_VERSION)
            } else {
                StockfishEngine.ENGINE_VERSION
            }
            releaseResp.close()

            // Check evaluate.h of the latest release tag (not unstable master)
            val evalReq = Request.Builder()
                .url("https://raw.githubusercontent.com/official-stockfish/Stockfish/$latestTag/src/evaluate.h")
                .build()
            val evalResp = client.newCall(evalReq).execute()
            var latestNetName: String? = null
            if (evalResp.isSuccessful) {
                val bodyText = evalResp.body?.string() ?: ""
                val match = Regex("""nn-[a-z0-9]{12}\.nnue""").find(bodyText)
                latestNetName = match?.value
            }
            evalResp.close()

            val activeMarker = File(context.filesDir, "active_nnue.txt")
            val currentNetName = if (activeMarker.exists()) {
                File(activeMarker.readText().trim()).name
            } else {
                StockfishEngine.DEFAULT_NNUE_NAME
            }

            if (latestNetName != null && latestNetName != currentNetName) {
                val tempFile = File(context.filesDir, "$latestNetName.tmp")
                val netFile = File(context.filesDir, latestNetName)
                val downloadUrl = "https://tests.stockfishchess.org/api/nn/$latestNetName"
                val netReq = Request.Builder().url(downloadUrl).build()
                val netResp = client.newCall(netReq).execute()
                if (netResp.isSuccessful) {
                    val body = netResp.body
                    if (body != null) {
                        val contentLength = body.contentLength()
                        body.byteStream().use { input ->
                            FileOutputStream(tempFile).use { output ->
                                val buffer = ByteArray(8 * 1024)
                                var bytesRead: Int
                                var totalBytes = 0L
                                while (input.read(buffer).also { bytesRead = it } != -1) {
                                    output.write(buffer, 0, bytesRead)
                                    totalBytes += bytesRead
                                    if (contentLength > 0) {
                                        val progress = ((totalBytes * 100) / contentLength).toInt()
                                        withContext(Dispatchers.Main) { onProgress(progress) }
                                    }
                                }
                            }
                        }
                        netResp.close()

                        if (isCompatibleNnue(tempFile)) {
                            tempFile.renameTo(netFile)
                            activeMarker.writeText(netFile.absolutePath)
                            return@withContext UpdateResult(
                                success = true,
                                message = "Updated NNUE network to $latestNetName (Latest release: $latestTag).",
                                updatedNetworkPath = netFile.absolutePath
                            )
                        } else {
                            tempFile.delete()
                            return@withContext UpdateResult(
                                success = true,
                                message = "New Stockfish release $latestTag is out (uses a newer NNUE format). Currently running ${StockfishEngine.ENGINE_VERSION}."
                            )
                        }
                    }
                }
                netResp.close()
            }

            val statusMsg = if (latestTag == StockfishEngine.ENGINE_VERSION) {
                "Stockfish is up to date ($latestTag, NNUE $currentNetName)."
            } else {
                "Latest Stockfish release on GitHub is $latestTag (Installed: ${StockfishEngine.ENGINE_VERSION}, NNUE: $currentNetName)."
            }

            return@withContext UpdateResult(success = true, message = statusMsg)
        } catch (e: Exception) {
            return@withContext UpdateResult(
                success = false,
                message = "Update check failed: ${e.localizedMessage ?: "Network error"}"
            )
        }
    }

    private fun isCompatibleNnue(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return try {
            val header = ByteArray(4)
            file.inputStream().use { it.read(header) }
            val version = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).int
            version == COMPATIBLE_NNUE_VERSION
        } catch (_: Exception) {
            false
        }
    }
}
