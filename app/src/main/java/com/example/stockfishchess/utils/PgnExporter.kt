package com.example.stockfishchess.utils

import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.chooser.ChooserAction
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.stockfishchess.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

object PgnExporter {
    const val ACTION_SAVE_PGN_TO_FILES = "com.example.smartchess.ACTION_SAVE_PGN_TO_FILES"
    const val EXTRA_SAVE_TOKEN = "extra_save_token"

    data class PendingPgnSave(
        val content: String,
        val fileName: String,
        val createdAtMs: Long
    )

    private const val PENDING_SAVE_TTL_MS = 5 * 60 * 1000L // 5 minutes
    private const val CACHE_PRUNE_AGE_MS = 60 * 60 * 1000L // 1 hour
    private const val MAX_PENDING_SAVES = 8
    private val INVALID_FILENAME_CHARS = Regex("[^a-zA-Z0-9._\\- ]")
    private val WHITESPACE_RUN = Regex("\\s+")
    private val MULTI_DOT = Regex("\\.{2,}")
    private val MULTI_UNDERSCORE = Regex("_+")
    private val secureRandom = SecureRandom()
    private val pendingSaves = ConcurrentHashMap<String, PendingPgnSave>()

    fun sanitizeFileName(rawTitle: String): String {
        val withoutExt = rawTitle.trim().let {
            if (it.endsWith(".pgn", ignoreCase = true)) it.dropLast(4) else it
        }
        val cleaned = withoutExt
            .replace(INVALID_FILENAME_CHARS, "_")
            .replace(WHITESPACE_RUN, "_")
            .replace(MULTI_DOT, "_")
            .replace(MULTI_UNDERSCORE, "_")
            .trim('_', '.')
            .ifBlank { "SmartChess_Game" }
            .take(48)
            .trimEnd('.', '_')
            .ifBlank { "SmartChess_Game" }
        return "$cleaned.pgn"
    }

    /**
     * Registers an in-process one-time save payload behind a 128-bit cryptographic nonce so
     * external apps cannot spoof [ACTION_SAVE_PGN_TO_FILES] intents into [MainActivity].
     */
    internal fun registerPendingSave(pgnContent: String, fileName: String): String {
        pruneExpiredPendingSaves()
        while (pendingSaves.size >= MAX_PENDING_SAVES) {
            val oldest = pendingSaves.entries.minByOrNull { it.value.createdAtMs }?.key ?: break
            pendingSaves.remove(oldest)
        }
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        pendingSaves[token] = PendingPgnSave(
            content = pgnContent,
            fileName = sanitizeFileName(fileName),
            createdAtMs = System.currentTimeMillis()
        )
        return token
    }

    fun consumePendingSave(token: String?): PendingPgnSave? {
        if (token.isNullOrBlank()) return null
        pruneExpiredPendingSaves()
        val entry = pendingSaves.remove(token) ?: return null
        val age = System.currentTimeMillis() - entry.createdAtMs
        return if (age in 0..PENDING_SAVE_TTL_MS) entry else null
    }

    private fun pruneExpiredPendingSaves() {
        val now = System.currentTimeMillis()
        val iterator = pendingSaves.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value.createdAtMs > PENDING_SAVE_TTL_MS) {
                iterator.remove()
            }
        }
    }

    private fun pruneStaleExportFiles(pgnDir: File) {
        val cutoff = System.currentTimeMillis() - CACHE_PRUNE_AGE_MS
        pgnDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    /**
     * Generates PGN text and writes the cached export file off the main thread, then launches
     * the system share sheet on [Dispatchers.Main].
     */
    suspend fun exportAndLaunchShareSheet(
        context: Context,
        suggestedTitle: String,
        pgnProvider: () -> String
    ) {
        val fileName = sanitizeFileName(suggestedTitle)
        val prepared = withContext(Dispatchers.IO) {
            val pgnContent = runCatching { pgnProvider() }.getOrNull() ?: return@withContext null
            val pgnFile = runCatching {
                val pgnDir = File(context.cacheDir, "pgn").apply { mkdirs() }
                pruneStaleExportFiles(pgnDir)
                val candidate = File(pgnDir, fileName)
                val canonicalDir = pgnDir.canonicalFile
                val canonicalFile = candidate.canonicalFile
                check(canonicalFile.parentFile == canonicalDir) { "Export path escaped pgn cache dir" }
                canonicalFile.writeText(pgnContent, StandardCharsets.UTF_8)
                canonicalFile
            }.getOrNull() ?: return@withContext null
            pgnContent to pgnFile
        }
        withContext(Dispatchers.Main) {
            if (prepared == null) {
                Toast.makeText(context, "Could not prepare PGN export", Toast.LENGTH_SHORT).show()
                return@withContext
            }
            val (pgnContent, pgnFile) = prepared
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pgnFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                putExtra(Intent.EXTRA_TITLE, fileName)
                if (pgnContent.length <= 200_000) {
                    putExtra(Intent.EXTRA_TEXT, pgnContent)
                }
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, fileName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export PGN").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val saveToken = registerPendingSave(pgnContent, fileName)
                val saveIntent = Intent(context, MainActivity::class.java).apply {
                    action = ACTION_SAVE_PGN_TO_FILES
                    putExtra(EXTRA_SAVE_TOKEN, saveToken)
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    1001,
                    saveIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val saveAction = ChooserAction.Builder(
                    Icon.createWithResource(context, android.R.drawable.ic_menu_save),
                    "Save to Files",
                    pendingIntent
                ).build()
                chooser.putExtra(Intent.EXTRA_CHOOSER_CUSTOM_ACTIONS, arrayOf(saveAction))
            }
            context.startActivity(chooser)
        }
    }
}
