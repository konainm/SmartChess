package com.example.stockfishchess.game

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.stockfishchess.nearby.NearbyProtocol
import com.example.stockfishchess.utils.PipeCodec
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

@Immutable
data class SavedGame(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val savedAtMs: Long,
    val mode: GameMode,
    val playerSide: Side,
    val engineElo: Int,
    val timeMinutes: Int,
    val whiteTimeMs: Long,
    val blackTimeMs: Long,
    val initialFen: String,
    val uciMoves: List<String>,
    val resultTag: String,
    val statusSummary: String,
    val allowHints: Boolean,
    val pieceOrientation: BoardPieceOrientation,
    val whitePlayerName: String,
    val blackPlayerName: String,
    val isImportedPgn: Boolean = false,
    val timeIncrementSeconds: Int = 0,
    val playedDate: String? = null,
    val analysisData: String? = null
) {
    fun toStandardPgn(): String {
        val safeFen = if (initialFen.isNotBlank() &&
            initialFen != Constants.startStandardFENPosition &&
            FenValidator.isValid(initialFen)
        ) {
            initialFen
        } else {
            Constants.startStandardFENPosition
        }
        val board = Board().apply {
            if (safeFen != Constants.startStandardFENPosition) {
                runCatching { loadFromFen(safeFen) }
            }
        }
        val records = mutableListOf<MoveRecord>()
        for (uci in uciMoves.take(PgnImporter.MAX_PLIES)) {
            val move = NearbyProtocol.parseUciMove(uci, board.sideToMove) ?: break
            val before = board.clone()
            val legal = runCatching { MoveGenerator.generateLegalMoves(before) }.getOrDefault(emptyList())
            if (!legal.contains(move)) break
            if (!runCatching { board.doMove(move) }.getOrDefault(false)) break
            records.add(PgnFormatter.formatMove(before, move, legal, board))
        }
        return PgnFormatter.buildStandardPgn(
            records = records,
            whiteName = whitePlayerName,
            blackName = blackPlayerName,
            resultTag = resultTag,
            eventName = title.ifBlank { "SmartChess Game" },
            dateMs = savedAtMs,
            initialFen = safeFen
        )
    }
}

object SavedGamesCodec {
    private const val VERSION = "SAVED_GAMES_V1"
    private const val MAX_SAVED_GAMES = 500
    private const val MAX_TIME_MS = 180L * 60_000L

    fun encode(games: List<SavedGame>): String {
        val sb = StringBuilder()
        sb.append(VERSION).append('\n')
        for (game in games.take(MAX_SAVED_GAMES)) {
            val fields = listOf(
                PipeCodec.escape(game.id),
                PipeCodec.escape(game.title),
                game.savedAtMs.toString(),
                game.mode.name,
                game.playerSide.name,
                game.engineElo.coerceIn(EngineStrength.MIN_ELO, EngineStrength.MAX_ELO).toString(),
                game.timeMinutes.coerceIn(0, 180).toString(),
                game.whiteTimeMs.coerceIn(0L, MAX_TIME_MS).toString(),
                game.blackTimeMs.coerceIn(0L, MAX_TIME_MS).toString(),
                PipeCodec.escape(game.initialFen),
                PipeCodec.escape(game.uciMoves.take(PgnImporter.MAX_PLIES).joinToString(",")),
                PipeCodec.escape(game.resultTag),
                PipeCodec.escape(game.statusSummary),
                if (game.allowHints) "1" else "0",
                game.pieceOrientation.name,
                PipeCodec.escape(game.whitePlayerName),
                PipeCodec.escape(game.blackPlayerName),
                if (game.isImportedPgn) "1" else "0",
                game.timeIncrementSeconds.coerceIn(0, TimeControls.MAX_INCREMENT_SECONDS).toString(),
                PipeCodec.escape(game.playedDate.orEmpty()),
                PipeCodec.escape(game.analysisData.orEmpty())
            )
            sb.append(fields.joinToString("|")).append('\n')
        }
        return sb.toString()
    }

    fun decode(raw: String): List<SavedGame> {
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty() || lines.first() != VERSION) return emptyList()
        val result = mutableListOf<SavedGame>()
        for (line in lines.drop(1).take(MAX_SAVED_GAMES)) {
            val parts = PipeCodec.splitEscaped(line)
            if (parts.size < 17) continue
            val id = PipeCodec.unescape(parts[0]).ifBlank { continue }
            val title = PipeCodec.unescape(parts[1]).ifBlank { "Saved Game" }
            val savedAtMs = parts[2].toLongOrNull() ?: continue
            val mode = runCatching { GameMode.valueOf(parts[3]) }.getOrDefault(GameMode.TWO_PLAYER)
            val playerSide = if (parts[4].uppercase() == "BLACK") Side.BLACK else Side.WHITE
            val engineElo = (parts[5].toIntOrNull() ?: EngineStrength.MAX_ELO).coerceIn(EngineStrength.MIN_ELO, EngineStrength.MAX_ELO)
            val timeMinutes = (parts[6].toIntOrNull() ?: 0).coerceIn(0, 180)
            val whiteTimeMs = (parts[7].toLongOrNull() ?: 0L).coerceIn(0L, MAX_TIME_MS)
            val blackTimeMs = (parts[8].toLongOrNull() ?: 0L).coerceIn(0L, MAX_TIME_MS)
            val rawFen = PipeCodec.unescape(parts[9]).ifBlank { Constants.startStandardFENPosition }
            val initialFen = if (rawFen == Constants.startStandardFENPosition || FenValidator.isValid(rawFen)) {
                rawFen
            } else {
                Constants.startStandardFENPosition
            }
            val movesRaw = PipeCodec.unescape(parts[10])
            val uciMoves = if (movesRaw.isBlank()) {
                emptyList()
            } else {
                movesRaw.split(",").filter { it.isNotBlank() }.take(PgnImporter.MAX_PLIES)
            }
            val resultTag = PipeCodec.unescape(parts[11]).ifBlank { "*" }
            val formattedMoveCount = PgnFormatter.formatMoveCount(uciMoves.size, initialFen)
            val rawSummary = PipeCodec.unescape(parts[12]).ifBlank { formattedMoveCount }
            val statusSummary = if (uciMoves.size > 1 && rawSummary.contains("${uciMoves.size} moves")) {
                rawSummary.replace("${uciMoves.size} moves", formattedMoveCount)
            } else {
                rawSummary
            }
            val allowHints = parts[13] == "1"
            val pieceOrientation = runCatching { BoardPieceOrientation.valueOf(parts[14]) }
                .getOrDefault(BoardPieceOrientation.FACE_WHITE)
            val whiteName = PipeCodec.unescape(parts[15]).ifBlank { "White" }
            val blackName = PipeCodec.unescape(parts[16]).ifBlank { "Black" }
            val isImportedPgn = parts.getOrNull(17) == "1"
            val timeIncrementSeconds = (parts.getOrNull(18)?.toIntOrNull() ?: 0)
                .coerceIn(0, TimeControls.MAX_INCREMENT_SECONDS)
            val playedDate = parts.getOrNull(19)
                ?.let { PipeCodec.unescape(it).trim() }
                ?.takeIf { it.isNotEmpty() }
            val analysisData = parts.getOrNull(20)
                ?.let { PipeCodec.unescape(it).trim() }
                ?.takeIf { it.isNotEmpty() }

            result.add(
                SavedGame(
                    id = id,
                    title = title,
                    savedAtMs = savedAtMs,
                    mode = mode,
                    playerSide = playerSide,
                    engineElo = engineElo,
                    timeMinutes = timeMinutes,
                    whiteTimeMs = whiteTimeMs,
                    blackTimeMs = blackTimeMs,
                    initialFen = initialFen,
                    uciMoves = uciMoves,
                    resultTag = resultTag,
                    statusSummary = statusSummary,
                    allowHints = allowHints,
                    pieceOrientation = pieceOrientation,
                    whitePlayerName = whiteName,
                    blackPlayerName = blackName,
                    isImportedPgn = isImportedPgn,
                    timeIncrementSeconds = timeIncrementSeconds,
                    playedDate = playedDate,
                    analysisData = analysisData
                )
            )
        }
        return result.sortedByDescending { it.savedAtMs }
    }
}

object BundledGames {
    data class Spec(
        val stableId: String,
        val assetPath: String
    )

    val ENTRIES: List<Spec> = listOf(
        Spec(
            stableId = "bundled-chesscom-3200-vs-smartchess-3650",
            assetPath = "bundled_games/Chess.com_Maximum_3200_vs_Smart_Chess_3650.pgn"
        )
    )

    /**
     * Merges any bundled PGN games into [existingGames] once per installation.
     * - When [alreadySeeded] is true, returns [existingGames] unchanged so user deletions persist.
     * - Skips any bundled game whose ID or exact starting position + move list already exists.
     */
    fun seedIfNeeded(
        existingGames: List<SavedGame>,
        alreadySeeded: Boolean,
        loadPgn: (assetPath: String) -> String?,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<List<SavedGame>, Boolean> {
        if (alreadySeeded) return existingGames to false

        val additions = mutableListOf<SavedGame>()
        for ((index, spec) in ENTRIES.withIndex()) {
            val rawPgn = loadPgn(spec.assetPath) ?: continue
            val parsed = PgnImporter.parseToSavedGame(rawPgn).getOrNull() ?: continue
            val alreadyPresent = existingGames.any { existing ->
                existing.id == spec.stableId ||
                    (existing.initialFen == parsed.initialFen && existing.uciMoves == parsed.uciMoves)
            }
            if (!alreadyPresent) {
                additions.add(
                    parsed.copy(
                        id = spec.stableId,
                        savedAtMs = nowMs + index
                    )
                )
            }
        }
        if (additions.isEmpty()) return existingGames to false

        val merged = (existingGames + additions).sortedByDescending { it.savedAtMs }
        return merged to true
    }
}

class SavedGamesRepository(context: Context) {
    companion object {
        private const val MAX_STORAGE_BYTES = 4 * 1024 * 1024L // 4 MB
        private const val MAX_STORED_GAMES = 500
    }

    private val appContext = context.applicationContext
    private val storageFile = File(appContext.filesDir, "saved_games_v1.dat")
    private val bundledSeedMarkerFile = File(appContext.filesDir, "bundled_games_seeded_v1.flag")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ioMutex = Mutex()
    private val _savedGames = MutableStateFlow<List<SavedGame>>(emptyList())
    val savedGames: StateFlow<List<SavedGame>> = _savedGames.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        ioScope.launch {
            ioMutex.withLock {
                val loaded = runCatching {
                    if (!storageFile.exists() || storageFile.length() > MAX_STORAGE_BYTES) {
                        return@runCatching emptyList()
                    }
                    val raw = storageFile.readText(StandardCharsets.UTF_8)
                    val decoded = SavedGamesCodec.decode(raw)
                    if (decoded.isEmpty() && raw.isNotBlank() && !raw.trimStart().startsWith("SAVED_GAMES_V1")) {
                        val backupFile = File(storageFile.parentFile, "${storageFile.name}.corrupt.bak")
                        runCatching { storageFile.copyTo(backupFile, overwrite = true) }
                    }
                    decoded
                }.getOrDefault(emptyList())

                val alreadySeeded = bundledSeedMarkerFile.exists()
                val (finalGames, didSeed) = BundledGames.seedIfNeeded(
                    existingGames = loaded,
                    alreadySeeded = alreadySeeded,
                    loadPgn = { assetPath ->
                        runCatching {
                            appContext.assets.open(assetPath).bufferedReader(StandardCharsets.UTF_8).use {
                                it.readText()
                            }
                        }.getOrNull()
                    }
                )
                if (!alreadySeeded) {
                    if (didSeed) {
                        persistBlocking(finalGames.take(MAX_STORED_GAMES))
                    }
                    runCatching {
                        bundledSeedMarkerFile.writeText("1", StandardCharsets.UTF_8)
                    }
                }
                _savedGames.value = finalGames.take(MAX_STORED_GAMES)
            }
        }
    }

    fun saveGame(game: SavedGame) {
        val updated = (_savedGames.value.filterNot { it.id == game.id } + game)
            .sortedByDescending { it.savedAtMs }
            .take(MAX_STORED_GAMES)
        _savedGames.value = updated
        ioScope.launch {
            ioMutex.withLock {
                persistBlocking(_savedGames.value)
            }
        }
    }

    fun updateSavedGameAnalysis(gameId: String, encodedAnalysis: String?) {
        val current = _savedGames.value
        val existing = current.firstOrNull { it.id == gameId } ?: return
        val updated = current.map {
            if (it.id == gameId) existing.copy(analysisData = encodedAnalysis) else it
        }
        _savedGames.value = updated
        ioScope.launch {
            ioMutex.withLock {
                persistBlocking(_savedGames.value)
            }
        }
    }

    fun deleteGame(id: String) {
        val updated = _savedGames.value.filterNot { it.id == id }
        _savedGames.value = updated
        ioScope.launch {
            ioMutex.withLock {
                persistBlocking(_savedGames.value)
            }
        }
    }

    private fun persistBlocking(games: List<SavedGame>) {
        val encodedBytes = SavedGamesCodec.encode(games).toByteArray(StandardCharsets.UTF_8)
        runCatching {
            val tmpFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
            FileOutputStream(tmpFile).use { out ->
                out.write(encodedBytes)
                out.fd.sync()
            }
            if (!tmpFile.renameTo(storageFile)) {
                FileOutputStream(storageFile).use { out ->
                    out.write(encodedBytes)
                    out.fd.sync()
                }
                tmpFile.delete()
            }
        }
    }
}
