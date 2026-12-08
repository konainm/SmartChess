package com.example.stockfishchess

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.engine.StockfishEngine
import com.example.stockfishchess.game.GameAnalysisCodec
import com.example.stockfishchess.game.GameAnalysisRequest
import com.example.stockfishchess.game.GameAnalysisResult
import com.example.stockfishchess.game.GameAnalyzer
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.GameViewModel
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.game.MoveClassifier
import com.example.stockfishchess.game.MoveRecord
import com.example.stockfishchess.game.OpeningBook
import com.example.stockfishchess.game.SavedGame
import com.example.stockfishchess.game.SavedGamesRepository
import com.example.stockfishchess.nearby.NearbyConnectionManager
import com.example.stockfishchess.nearby.NearbyConnectionState
import com.example.stockfishchess.nearby.NearbyMessage
import com.example.stockfishchess.nearby.NearbyProtocol
import com.example.stockfishchess.online.OnlineConnectionManager
import com.example.stockfishchess.online.OnlineConnectionState
import com.example.stockfishchess.ui.screens.CustomSetupScreen
import com.example.stockfishchess.ui.screens.GameAnalysisScreen
import com.example.stockfishchess.ui.screens.GameScreen
import com.example.stockfishchess.ui.screens.GameSetupScreen
import com.example.stockfishchess.ui.screens.HostColorChoice
import com.example.stockfishchess.ui.screens.MainMenuScreen
import com.example.stockfishchess.ui.screens.NearbyLobbyScreen
import com.example.stockfishchess.ui.screens.OnlineLobbyScreen
import com.example.stockfishchess.ui.screens.SavedGamesScreen
import com.example.stockfishchess.ui.screens.SettingsScreen
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.example.stockfishchess.ui.theme.StockfishChessTheme
import com.example.stockfishchess.utils.ChessSound
import com.example.stockfishchess.utils.ChessSoundManager
import com.example.stockfishchess.utils.PgnExporter
import com.example.stockfishchess.utils.SettingsManager
import com.example.stockfishchess.utils.ThemeMode
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : ComponentActivity() {
    private val gameViewModel: GameViewModel by viewModels()
    private lateinit var stockfishEngine: StockfishEngine
    private lateinit var settingsManager: SettingsManager
    private lateinit var nearbyConnectionManager: NearbyConnectionManager
    private lateinit var onlineConnectionManager: OnlineConnectionManager
    private lateinit var savedGamesRepository: SavedGamesRepository
    private lateinit var soundManager: ChessSoundManager

    private var pendingPgnContentToSave: String? = null
    private val createPgnDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    ) { uri ->
        val pgn = pendingPgnContentToSave
        pendingPgnContentToSave = null
        if (uri != null && pgn != null) {
            lifecycleScope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(pgn.toByteArray(Charsets.UTF_8))
                        }
                    }
                }
                if (writeResult.isSuccess) {
                    Toast.makeText(this@MainActivity, "PGN saved to Files", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Could not save PGN file", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSavePgnIntent(intent)
    }

    private fun handleSavePgnIntent(intent: Intent?) {
        if (intent?.action == PgnExporter.ACTION_SAVE_PGN_TO_FILES) {
            val token = intent.getStringExtra(PgnExporter.EXTRA_SAVE_TOKEN)
            intent.action = null
            intent.removeExtra(PgnExporter.EXTRA_SAVE_TOKEN)
            val pendingSave = PgnExporter.consumePendingSave(token)
            if (pendingSave != null) {
                pendingPgnContentToSave = pendingSave.content
                createPgnDocumentLauncher.launch(pendingSave.fileName)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        stockfishEngine = StockfishEngine(this)
        settingsManager = SettingsManager(this)
        nearbyConnectionManager = NearbyConnectionManager(this)
        onlineConnectionManager = OnlineConnectionManager(this)
        savedGamesRepository = SavedGamesRepository(this)
        soundManager = ChessSoundManager(this)
        handleSavePgnIntent(intent)

        setContent {
            val soundFeedbackEnabled by settingsManager.soundFeedbackEnabledFlow.collectAsState(initial = true)
            val hapticsEnabled by settingsManager.hapticsEnabledFlow.collectAsState(initial = true)
            val showCpuUsage by settingsManager.showCpuUsageFlow.collectAsState(initial = true)
            val preMoveEnabled by settingsManager.preMoveEnabledFlow.collectAsState(initial = false)
            val themeMode by settingsManager.themeModeFlow.collectAsState(initial = ThemeMode.SYSTEM)
            var previewThemeMode by remember { mutableStateOf<ThemeMode?>(null) }
            val effectiveThemeMode = previewThemeMode ?: themeMode
            val boardStyle by settingsManager.boardStyleFlow.collectAsState(initial = com.example.stockfishchess.utils.BoardStyle.GREEN)
            val savedGames by savedGamesRepository.savedGames.collectAsState()

            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (effectiveThemeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        @Suppress("DEPRECATION")
                        window.isStatusBarContrastEnforced = false
                    }
                    window.isNavigationBarContrastEnforced = false
                }
            }

            // Pre-warm native Stockfish + NNUE and the offline ECO opening book off the main thread
            LaunchedEffect(Unit) {
                withFrameNanos { }
                launch(Dispatchers.Default) {
                    OpeningBook.size()
                }
                stockfishEngine.start()
            }

            StockfishChessTheme(darkTheme = isDarkTheme) {
                val colors = LocalAppColors.current
                val navController = rememberNavController()
                val scope = rememberCoroutineScope()
                val haptic = LocalHapticFeedback.current

                var isEngineThinking by remember { mutableStateOf(false) }
                var searchToken by rememberSaveable { mutableIntStateOf(0) }

                var sharedEvalCache by remember { mutableStateOf<Map<String, EngineEvaluation>>(emptyMap()) }
                var pendingAnalysisRequest by remember { mutableStateOf<GameAnalysisRequest?>(null) }
                var completedAnalysisResult by remember { mutableStateOf<GameAnalysisResult?>(null) }
                var isRunningGameAnalysis by remember { mutableStateOf(false) }
                var analysisProgressDone by remember { mutableIntStateOf(0) }
                var analysisProgressTotal by remember { mutableIntStateOf(0) }
                var analysisJob by remember { mutableStateOf<Job?>(null) }
                var activeAnalysisPoolId by remember { mutableStateOf(0L) }
                var lastSavedLiveGameId by remember { mutableStateOf<String?>(null) }

                fun clearSessionAnalysis() {
                    analysisJob?.cancel()
                    analysisJob = null
                    if (activeAnalysisPoolId != 0L) {
                        stockfishEngine.stopAnalysisPool(activeAnalysisPoolId)
                        activeAnalysisPoolId = 0L
                    }
                    isRunningGameAnalysis = false
                    pendingAnalysisRequest = null
                    completedAnalysisResult = null
                    lastSavedLiveGameId = null
                }

                fun matchesAnalysisRequest(
                    existing: GameAnalysisResult?,
                    target: GameAnalysisRequest
                ): Boolean = existing != null &&
                    existing.request.initialFen == target.initialFen &&
                    existing.request.uciMoves == target.uciMoves &&
                    existing.request.whiteName == target.whiteName &&
                    existing.request.blackName == target.blackName

                fun hydrateSavedGameAnalysis(savedGame: SavedGame) {
                    clearSessionAnalysis()
                    val rawAnalysis = savedGame.analysisData
                    if (rawAnalysis.isNullOrBlank()) return
                    val isEngineGame = savedGame.mode == GameMode.ONE_PLAYER && !savedGame.isImportedPgn
                    val req = GameAnalysisRequest(
                        savedGameId = savedGame.id,
                        title = savedGame.title,
                        whiteName = savedGame.whitePlayerName,
                        blackName = savedGame.blackPlayerName,
                        initialFen = savedGame.initialFen,
                        uciMoves = savedGame.uciMoves,
                        resultTag = savedGame.resultTag,
                        statusSummary = savedGame.statusSummary,
                        isEngineGame = isEngineGame,
                        engineSide = if (isEngineGame) savedGame.playerSide.flip() else null,
                        engineElo = savedGame.engineElo
                    )
                    scope.launch {
                        val decoded = withContext(Dispatchers.Default) {
                            GameAnalysisCodec.decode(rawAnalysis, req)
                        }
                        if (decoded != null && gameViewModel.getLastLoadedSavedGame()?.id == savedGame.id) {
                            pendingAnalysisRequest = req
                            completedAnalysisResult = decoded
                            sharedEvalCache = sharedEvalCache + decoded.toEvalCache()
                        }
                    }
                }

                fun startGameAnalysis(request: GameAnalysisRequest) {
                    val previousAnalysisJob = analysisJob
                    previousAnalysisJob?.cancel()
                    analysisJob = null
                    if (activeAnalysisPoolId != 0L) {
                        stockfishEngine.stopAnalysisPool(activeAnalysisPoolId)
                        activeAnalysisPoolId = 0L
                    }
                    searchToken++
                    stockfishEngine.stop()
                    isEngineThinking = false

                    val existing = completedAnalysisResult
                    if (matchesAnalysisRequest(existing, request) && existing != null) {
                        val updatedResult = if (request.savedGameId != null && existing.request.savedGameId != request.savedGameId) {
                            existing.copy(request = request)
                        } else {
                            existing
                        }
                        completedAnalysisResult = updatedResult
                        pendingAnalysisRequest = updatedResult.request
                        if (request.savedGameId != null) {
                            scope.launch {
                                val encoded = withContext(Dispatchers.Default) {
                                    GameAnalysisCodec.encode(updatedResult)
                                }
                                savedGamesRepository.updateSavedGameAnalysis(request.savedGameId, encoded)
                            }
                        }
                        if (navController.previousBackStackEntry?.destination?.route == "game_analysis") {
                            navController.popBackStack()
                        } else if (navController.currentDestination?.route != "game_analysis") {
                            navController.navigate("game_analysis")
                        }
                        return
                    }

                    pendingAnalysisRequest = request
                    completedAnalysisResult = null
                    isRunningGameAnalysis = true
                    analysisProgressDone = 0
                    analysisProgressTotal = (request.uciMoves.size + 1).coerceAtLeast(1)
                    if (navController.currentDestination?.route != "game_analysis") {
                        navController.navigate("game_analysis")
                    }

                    analysisJob = scope.launch {
                        try {
                            // Ensure any cancelled previous pool has fully torn down before opening a new one
                            previousAnalysisJob?.join()

                            val (fens, moves) = withContext(Dispatchers.Default) {
                                GameAnalyzer.buildPositions(request.initialFen, request.uciMoves)
                            }
                            val startFen = fens.firstOrNull() ?: Constants.startStandardFENPosition
                            val uciMoves = withContext(Dispatchers.Default) {
                                moves.map { NearbyProtocol.toUci(it) }
                            }
                            val bookPlyLimit = withContext(Dispatchers.Default) {
                                OpeningBook.computeBookPlyLimit(startFen, fens)
                            }
                            analysisProgressTotal = fens.size.coerceAtLeast(1)

                            // Resolve terminal positions instantly off the UI thread
                            val evalArray = arrayOfNulls<EngineEvaluation>(fens.size)
                            val nonTerminalCount = withContext(Dispatchers.Default) {
                                var count = 0
                                for (idx in fens.indices) {
                                    val b = runCatching {
                                        Board().apply { loadFromFen(fens[idx]) }
                                    }.getOrNull()
                                    val terminal = when {
                                        b == null -> null
                                        b.isMated -> {
                                            val whiteWon = b.sideToMove == Side.BLACK
                                            EngineEvaluation(
                                                isTerminalWhiteWin = whiteWon,
                                                isTerminalBlackWin = !whiteWon
                                            )
                                        }
                                        b.isStaleMate || b.isDraw -> EngineEvaluation(whiteCentipawns = 0)
                                        else -> null
                                    }
                                    if (terminal != null) {
                                        evalArray[idx] = terminal
                                    } else {
                                        count++
                                    }
                                }
                                count
                            }

                            val isTerminal = BooleanArray(fens.size) { evalArray[it] != null }
                            val completedCounter = AtomicInteger(fens.size - nonTerminalCount)
                            analysisProgressDone = completedCounter.get()

                            if (nonTerminalCount > 0) {
                                stockfishEngine.start()
                                // Chunked Overlapping Reverse-Order Parallelism:
                                // Each Threads=1 worker owns a contiguous backward chunk with its own
                                // warm 32 MB TT (cleared once at pool open) + a 1-ply boundary primer
                                // so P_{i+1} is ALWAYS warm in TT when searching P_i -> ~4x faster,
                                // full effective Depth 18-20, and 100% bit-exact deterministic.
                                val poolHashMB = 32
                                val (poolId, rawWorkerCount) = stockfishEngine.openAnalysisPool(hashMB = poolHashMB)
                                activeAnalysisPoolId = poolId
                                val maxChunks = rawWorkerCount.coerceAtLeast(1)
                                    .coerceAtMost((nonTerminalCount / 6).coerceAtLeast(1))

                                // Deterministically partition 0..fens.lastIndex into maxChunks
                                // weight-balanced contiguous chunks (book plies weight=1, deep plies weight=5)
                                val weights = IntArray(fens.size) { idx ->
                                    when {
                                        isTerminal[idx] -> 0
                                        idx < bookPlyLimit -> 1
                                        else -> 5
                                    }
                                }
                                val totalWeight = weights.sum().coerceAtLeast(1)
                                val chunks = ArrayList<IntRange>(maxChunks)
                                var chunkStart = 0
                                var cumulativeWeight = 0
                                for (c in 0 until maxChunks) {
                                    if (chunkStart > fens.lastIndex) break
                                    if (c == maxChunks - 1) {
                                        chunks.add(chunkStart..fens.lastIndex)
                                        break
                                    }
                                    val targetCum = (totalWeight.toLong() * (c + 1) / maxChunks).toInt()
                                    var end = chunkStart
                                    while (end < fens.lastIndex) {
                                        cumulativeWeight += weights[end]
                                        if (cumulativeWeight >= targetCum) break
                                        end++
                                    }
                                    chunks.add(chunkStart..end)
                                    chunkStart = end + 1
                                }

                                try {
                                    coroutineScope {
                                        for (chunkIndex in chunks.indices) {
                                            val range = chunks[chunkIndex]
                                            // Assign highest-ply chunk to worker 0 so single-chunk uses primary engine
                                            val workerIdx = chunks.lastIndex - chunkIndex
                                            launch(Dispatchers.IO) {
                                                // 1-ply overlap primer at upper boundary to warm this worker's TT
                                                // with P_{chunkEnd + 1} before stepping backward through its chunk
                                                val primerIdx = range.last + 1
                                                if (primerIdx <= fens.lastIndex && !isTerminal[primerIdx]) {
                                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                    val isPrimerEarlyBook = primerIdx < bookPlyLimit
                                                    stockfishEngine.evaluatePositionOnWorker(
                                                        poolId = poolId,
                                                        workerIndex = workerIdx,
                                                        fen = fens[primerIdx],
                                                        startFen = startFen,
                                                        uciMovesUpToPosition = uciMoves.take(primerIdx),
                                                        maxDepth = if (isPrimerEarlyBook) 12 else 18,
                                                        maxNodes = if (isPrimerEarlyBook) 100_000L else 750_000L,
                                                        hashMB = poolHashMB,
                                                        clearHashBefore = false
                                                    )
                                                }

                                                for (idx in range.last downTo range.first) {
                                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                    if (isTerminal[idx]) continue
                                                    val isEarlyBookPly = idx < bookPlyLimit
                                                    val plyDepth = if (isEarlyBookPly) 12 else 18
                                                    val plyNodes = if (isEarlyBookPly) 100_000L else 750_000L
                                                    val ucisForPly = uciMoves.take(idx)
                                                    val computed = stockfishEngine.evaluatePositionOnWorker(
                                                        poolId = poolId,
                                                        workerIndex = workerIdx,
                                                        fen = fens[idx],
                                                        startFen = startFen,
                                                        uciMovesUpToPosition = ucisForPly,
                                                        maxDepth = plyDepth,
                                                        maxNodes = plyNodes,
                                                        hashMB = poolHashMB,
                                                        clearHashBefore = false
                                                    ) ?: run {
                                                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                        stockfishEngine.evaluatePositionOnWorker(
                                                            poolId = poolId,
                                                            workerIndex = 0,
                                                            fen = fens[idx],
                                                            startFen = startFen,
                                                            uciMovesUpToPosition = ucisForPly,
                                                            maxDepth = plyDepth,
                                                            maxNodes = plyNodes,
                                                            hashMB = poolHashMB,
                                                            clearHashBefore = false
                                                        )
                                                    }
                                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                    evalArray[idx] = computed ?: EngineEvaluation(whiteCentipawns = 0)
                                                    val doneNow = completedCounter.incrementAndGet()
                                                    withContext(Dispatchers.Main) {
                                                        if (doneNow > analysisProgressDone) {
                                                            analysisProgressDone = doneNow
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } finally {
                                    withContext(NonCancellable) {
                                        if (activeAnalysisPoolId == poolId) {
                                            activeAnalysisPoolId = 0L
                                        }
                                        stockfishEngine.closeAnalysisPool(poolId)
                                    }
                                }
                            }

                            val evalByPly = evalArray.map { it ?: EngineEvaluation(whiteCentipawns = 0) }

                            val result = withContext(Dispatchers.Default) {
                                GameAnalyzer.computeResult(
                                    request = request,
                                    fensByPly = fens,
                                    moves = moves,
                                    evalByPly = evalByPly
                                )
                            }
                            sharedEvalCache = sharedEvalCache + result.toEvalCache()
                            completedAnalysisResult = result

                            val targetSavedId = request.savedGameId
                            if (targetSavedId != null) {
                                val encoded = withContext(Dispatchers.Default) {
                                    GameAnalysisCodec.encode(result)
                                }
                                savedGamesRepository.updateSavedGameAnalysis(targetSavedId, encoded)
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            if (activeAnalysisPoolId != 0L) {
                                stockfishEngine.stopAnalysisPool(activeAnalysisPoolId)
                            }
                            throw e
                        } finally {
                            if (analysisJob == kotlinx.coroutines.currentCoroutineContext()[Job]) {
                                isRunningGameAnalysis = false
                            }
                        }
                    }
                }

                var nearbyTimeMinutes by rememberSaveable { mutableIntStateOf(10) }
                var nearbyTimeIncrementSeconds by rememberSaveable { mutableIntStateOf(0) }
                var nearbyHostColor by rememberSaveable { mutableStateOf(HostColorChoice.WHITE) }
                var nearbyAllowHints by rememberSaveable { mutableStateOf(false) }
                val savedNearbyDisplayName by settingsManager.nearbyDisplayNameFlow.collectAsState(initial = null)
                var nearbyPlayerName by rememberSaveable { mutableStateOf(Build.MODEL.ifBlank { "Player" }) }
                var userEditedNearbyName by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(savedNearbyDisplayName) {
                    val persisted = savedNearbyDisplayName
                    if (!userEditedNearbyName && !persisted.isNullOrBlank()) {
                        nearbyPlayerName = persisted
                    }
                }

                LaunchedEffect(nearbyPlayerName, userEditedNearbyName) {
                    if (userEditedNearbyName) {
                        kotlinx.coroutines.delay(300L)
                        settingsManager.setNearbyDisplayName(nearbyPlayerName)
                    }
                }

                val latestNearbyTimeMinutes by rememberUpdatedState(nearbyTimeMinutes)
                val latestNearbyTimeIncrementSeconds by rememberUpdatedState(nearbyTimeIncrementSeconds)
                val latestNearbyHostColor by rememberUpdatedState(nearbyHostColor)
                val latestNearbyAllowHints by rememberUpdatedState(nearbyAllowHints)
                val latestNearbyPlayerName by rememberUpdatedState(nearbyPlayerName)
                val latestPreMoveEnabled by rememberUpdatedState(preMoveEnabled)
                val latestSoundFeedbackEnabled by rememberUpdatedState(soundFeedbackEnabled)

                fun playMoveFeedback() {
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }

                fun playCheckFeedback() {
                    if (!hapticsEnabled) return
                    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                        vm?.defaultVibrator
                    } else {
                        @Suppress("DEPRECATION")
                        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    }
                    if (vibrator != null && vibrator.hasVibrator()) {
                        val pattern = longArrayOf(0L, 45L, 60L, 80L)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                        } else {
                            @Suppress("DEPRECATION")
                            vibrator.vibrate(pattern, -1)
                        }
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }

                fun playCheckmateFeedback() {
                    if (!hapticsEnabled) return
                    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                        vm?.defaultVibrator
                    } else {
                        @Suppress("DEPRECATION")
                        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    }
                    if (vibrator != null && vibrator.hasVibrator()) {
                        val timings = longArrayOf(0L, 55L, 65L, 75L, 65L, 120L)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val effect = if (vibrator.hasAmplitudeControl()) {
                                VibrationEffect.createWaveform(
                                    timings,
                                    intArrayOf(0, 180, 0, 220, 0, 255),
                                    -1
                                )
                            } else {
                                VibrationEffect.createWaveform(timings, -1)
                            }
                            vibrator.vibrate(effect)
                        } else {
                            @Suppress("DEPRECATION")
                            vibrator.vibrate(timings, -1)
                        }
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }

                fun playDoubleVibrationFeedback() {
                    if (!hapticsEnabled) return
                    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                        vm?.defaultVibrator
                    } else {
                        @Suppress("DEPRECATION")
                        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    }
                    if (vibrator != null && vibrator.hasVibrator()) {
                        val pattern = longArrayOf(0L, 35L, 55L, 35L)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                        } else {
                            @Suppress("DEPRECATION")
                            vibrator.vibrate(pattern, -1)
                        }
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }

                fun playSound(sound: ChessSound) {
                    soundManager.play(sound, latestSoundFeedbackEnabled)
                }

                fun playGameStartSound() {
                    playSound(ChessSound.GAME_START)
                }

                fun resolveSoundForMove(
                    record: MoveRecord?,
                    resultingBoard: Board,
                    gameOverMsg: String = ""
                ): ChessSound = when {
                    record?.isCheckmate == true ||
                        resultingBoard.isMated ||
                        gameOverMsg.startsWith("Checkmate", ignoreCase = true) -> ChessSound.CHECKMATE
                    resultingBoard.isStaleMate ||
                        resultingBoard.isDraw ||
                        gameOverMsg.startsWith("Stalemate", ignoreCase = true) ||
                        gameOverMsg.startsWith("Draw", ignoreCase = true) -> ChessSound.DRAW
                    record?.isCheck == true -> ChessSound.CHECK
                    record != null && record.san.startsWith("O-O") -> ChessSound.CASTLE
                    record?.isCapture == true -> ChessSound.CAPTURE
                    else -> ChessSound.MOVE
                }

                fun playBoardMoveHaptic() {
                    val currentBoard = gameViewModel.board.value
                    val lastRecord = gameViewModel.moveRecords.value.lastOrNull()
                    val gameOverMsg = if (gameViewModel.isGameOver.value) gameViewModel.gameOverMessage.value else ""
                    playSound(resolveSoundForMove(lastRecord, currentBoard, gameOverMsg))

                    val isCheckmate = gameViewModel.isGameOver.value &&
                        gameViewModel.gameOverMessage.value.startsWith("Checkmate")
                    if (isCheckmate) {
                        playCheckmateFeedback()
                        return
                    }
                    val isCheck = currentBoard.getKingSquare(currentBoard.sideToMove) != Square.NONE &&
                        currentBoard.isKingAttacked
                    if (isCheck) {
                        playCheckFeedback()
                    } else {
                        playMoveFeedback()
                    }
                }

                fun triggerEngineMoveIfNeeded() {
                    if (gameViewModel.isReplayMode.value ||
                        gameViewModel.gameMode.value != GameMode.ONE_PLAYER ||
                        gameViewModel.isGameOver.value
                    ) {
                        return
                    }
                    val currentBoard = gameViewModel.board.value.clone()
                    if (currentBoard.sideToMove != gameViewModel.playerSide.value) {
                        stockfishEngine.stop()
                        isEngineThinking = true
                        val tokenAtLaunch = searchToken
                        scope.launch {
                            var shouldChainNextEngineMove = false
                            try {
                                val started = stockfishEngine.start()
                                if (started) {
                                    val isUnlimitedGame = gameViewModel.timerManager.isUnlimited.value
                                    val startCalcTime = System.currentTimeMillis()
                                    val bestMoveStr = stockfishEngine.getBestMove(
                                        fen = currentBoard.fen,
                                        elo = gameViewModel.engineElo.value,
                                        whiteTimeMs = gameViewModel.timerManager.whiteTimeMs.value,
                                        blackTimeMs = gameViewModel.timerManager.blackTimeMs.value,
                                        isUnlimited = isUnlimitedGame,
                                        maxThinkTimeMs = if (isUnlimitedGame) gameViewModel.engineMaxThinkTimeMs.value else null
                                    )
                                    // Keep the natural 1-3s floor only in Unlimited mode; let Bullet/Blitz/Rapid move immediately.
                                    if (isUnlimitedGame) {
                                        val elapsed = System.currentTimeMillis() - startCalcTime
                                        val targetDelay = (1..3).random() * 1000L
                                        if (elapsed < targetDelay) {
                                            kotlinx.coroutines.delay(targetDelay - elapsed)
                                        }
                                    }

                                    if (bestMoveStr != null &&
                                        tokenAtLaunch == searchToken &&
                                        navController.currentDestination?.route == "game"
                                    ) {
                                        val move = NearbyProtocol.parseUciMove(bestMoveStr, currentBoard.sideToMove)
                                        if (move != null && gameViewModel.applyEngineMove(move)) {
                                            playBoardMoveHaptic()
                                            if (latestPreMoveEnabled && gameViewModel.queuedPreMove.value != null) {
                                                kotlinx.coroutines.delay(120L)
                                                if (tokenAtLaunch == searchToken &&
                                                    navController.currentDestination?.route == "game" &&
                                                    !gameViewModel.isGameOver.value
                                                ) {
                                                    val preMoved = gameViewModel.tryExecuteQueuedPreMove()
                                                    if (preMoved != null) {
                                                        playBoardMoveHaptic()
                                                        shouldChainNextEngineMove = true
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } finally {
                                if (tokenAtLaunch == searchToken) {
                                    isEngineThinking = false
                                }
                            }
                            if (shouldChainNextEngineMove && tokenAtLaunch == searchToken) {
                                triggerEngineMoveIfNeeded()
                            }
                        }
                    }
                }

                fun sendRemoteMessage(message: NearbyMessage): Boolean = when (gameViewModel.gameMode.value) {
                    GameMode.NEARBY_TWO_PLAYER -> nearbyConnectionManager.sendMessage(message)
                    GameMode.ONLINE_TWO_PLAYER -> onlineConnectionManager.sendMessage(message)
                    else -> false
                }

                fun handleIncomingRemoteMessage(
                    mode: GameMode,
                    isHost: Boolean,
                    lobbyRoute: String,
                    message: NearbyMessage
                ) {
                    when (message) {
                        is NearbyMessage.StartGame -> {
                            // Only guests waiting in the lobby can accept a StartGame message from the host
                            if (isHost || navController.currentDestination?.route != lobbyRoute) {
                                return
                            }
                            if (mode == GameMode.ONLINE_TWO_PLAYER) {
                                onlineConnectionManager.cancelStartHandshakeTimeout()
                            } else if (mode == GameMode.NEARBY_TWO_PLAYER) {
                                nearbyConnectionManager.cancelStartHandshakeTimeout()
                            }
                            val localName = NearbyProtocol.sanitizePeerName(
                                latestNearbyPlayerName.ifBlank { Build.MODEL.ifBlank { "Player" } },
                                "Player"
                            )
                            clearSessionAnalysis()
                            gameViewModel.startGame(
                                mode = mode,
                                timeMinutes = message.timeMinutes,
                                timeIncrementSeconds = message.timeIncrementSeconds,
                                playerColor = message.guestColor,
                                allowHints = message.allowHints,
                                localPlayerName = localName,
                                opponentName = message.hostName
                            )
                            playGameStartSound()
                            navController.navigate("game")
                        }

                        is NearbyMessage.MoveMade -> {
                            if (gameViewModel.gameMode.value == mode &&
                                gameViewModel.applyRemoteMove(
                                    uci = message.uci,
                                    expectedMoveNumber = message.moveNumber,
                                    whiteTimeMs = message.whiteTimeMs,
                                    blackTimeMs = message.blackTimeMs
                                )
                            ) {
                                playBoardMoveHaptic()
                                if (latestPreMoveEnabled &&
                                    gameViewModel.queuedPreMove.value != null &&
                                    !gameViewModel.isGameOver.value
                                ) {
                                    scope.launch {
                                        kotlinx.coroutines.delay(120L)
                                        if (navController.currentDestination?.route == "game" &&
                                            gameViewModel.gameMode.value == mode &&
                                            !gameViewModel.isGameOver.value
                                        ) {
                                            val preMoved = gameViewModel.tryExecuteQueuedPreMove()
                                            if (preMoved != null) {
                                                playBoardMoveHaptic()
                                                val history = gameViewModel.moveHistory.value
                                                sendRemoteMessage(
                                                    NearbyMessage.MoveMade(
                                                        uci = NearbyProtocol.toUci(preMoved),
                                                        moveNumber = history.size,
                                                        whiteTimeMs = gameViewModel.timerManager.whiteTimeMs.value,
                                                        blackTimeMs = gameViewModel.timerManager.blackTimeMs.value
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        NearbyMessage.Resign -> {
                            if (gameViewModel.gameMode.value == mode &&
                                !gameViewModel.isGameOver.value
                            ) {
                                gameViewModel.onOpponentResigned()
                                playMoveFeedback()
                            }
                        }

                        NearbyMessage.OfferDraw -> {
                            if (gameViewModel.gameMode.value == mode &&
                                !gameViewModel.isGameOver.value &&
                                !gameViewModel.pendingDrawOfferFromOpponent.value
                            ) {
                                gameViewModel.onDrawOfferReceived()
                                playMoveFeedback()
                            }
                        }

                        NearbyMessage.AcceptDraw -> {
                            if (gameViewModel.gameMode.value == mode &&
                                gameViewModel.drawOfferSent.value
                            ) {
                                gameViewModel.onDrawAccepted()
                                playMoveFeedback()
                                playSound(ChessSound.DRAW)
                            }
                        }

                        NearbyMessage.DeclineDraw -> {
                            if (gameViewModel.gameMode.value == mode &&
                                gameViewModel.drawOfferSent.value
                            ) {
                                gameViewModel.onDrawDeclined()
                            }
                        }

                        NearbyMessage.RequestRematch -> {
                            if (gameViewModel.gameMode.value == mode &&
                                gameViewModel.isGameOver.value &&
                                !gameViewModel.pendingRematchFromOpponent.value
                            ) {
                                gameViewModel.onRematchRequestedByOpponent()
                                playMoveFeedback()
                            }
                        }

                        is NearbyMessage.AcceptRematch -> {
                            if (gameViewModel.gameMode.value == mode &&
                                gameViewModel.isGameOver.value &&
                                gameViewModel.rematchRequested.value
                            ) {
                                val expectedSwappedColor = if (gameViewModel.playerSide.value == Side.WHITE) {
                                    Side.BLACK
                                } else {
                                    Side.WHITE
                                }
                                clearSessionAnalysis()
                                // Preserve the agreed time control & hints setting rather than trusting peer-modified values
                                gameViewModel.startNearbyRematch(
                                    newPlayerColor = expectedSwappedColor,
                                    timeMinutes = gameViewModel.getLastTimeMinutes(),
                                    timeIncrementSeconds = gameViewModel.getLastTimeIncrementSeconds(),
                                    allowHints = gameViewModel.allowHints.value
                                )
                                playMoveFeedback()
                                playGameStartSound()
                            }
                        }

                        NearbyMessage.DeclineRematch -> {
                            if (gameViewModel.gameMode.value == mode &&
                                gameViewModel.rematchRequested.value
                            ) {
                                gameViewModel.onRematchDeclined()
                            }
                        }

                        NearbyMessage.Leave -> {
                            if (gameViewModel.gameMode.value == mode) {
                                gameViewModel.onOpponentDisconnected(
                                    "${gameViewModel.opponentName.value} left the match."
                                )
                            }
                        }
                    }
                }

                LaunchedEffect(nearbyConnectionManager) {
                    nearbyConnectionManager.state.collect { state ->
                        when (state) {
                            is NearbyConnectionState.Connected -> {
                                if (state.isHost) {
                                    val hostSide = latestNearbyHostColor.resolve()
                                    val guestSide = if (hostSide == Side.WHITE) Side.BLACK else Side.WHITE
                                    val hostName = latestNearbyPlayerName.trim().ifBlank { Build.MODEL.ifBlank { "Host" } }
                                    val timeMinutes = latestNearbyTimeMinutes
                                    val timeIncrementSeconds = latestNearbyTimeIncrementSeconds
                                    val allowHints = latestNearbyAllowHints

                                    nearbyConnectionManager.sendMessage(
                                        NearbyMessage.StartGame(
                                            timeMinutes = timeMinutes,
                                            guestColor = guestSide,
                                            hostName = hostName,
                                            allowHints = allowHints,
                                            timeIncrementSeconds = timeIncrementSeconds
                                        )
                                    )
                                    clearSessionAnalysis()
                                    gameViewModel.startGame(
                                        mode = GameMode.NEARBY_TWO_PLAYER,
                                        timeMinutes = timeMinutes,
                                        timeIncrementSeconds = timeIncrementSeconds,
                                        playerColor = hostSide,
                                        allowHints = allowHints,
                                        localPlayerName = hostName,
                                        opponentName = state.peerName
                                    )
                                    playGameStartSound()
                                    if (navController.currentDestination?.route != "game") {
                                        navController.navigate("game")
                                    }
                                }
                            }

                            is NearbyConnectionState.Disconnected -> {
                                val route = navController.currentDestination?.route
                                if ((route == "game" || route == "game_analysis") &&
                                    gameViewModel.gameMode.value == GameMode.NEARBY_TWO_PLAYER &&
                                    !gameViewModel.isReplayMode.value
                                ) {
                                    gameViewModel.onOpponentDisconnected(state.reason)
                                }
                            }

                            is NearbyConnectionState.Error -> {
                                val route = navController.currentDestination?.route
                                if ((route == "game" || route == "game_analysis") &&
                                    gameViewModel.gameMode.value == GameMode.NEARBY_TWO_PLAYER &&
                                    !gameViewModel.isReplayMode.value
                                ) {
                                    gameViewModel.onOpponentDisconnected(state.message)
                                }
                            }

                            else -> Unit
                        }
                    }
                }

                LaunchedEffect(nearbyConnectionManager) {
                    nearbyConnectionManager.incomingMessages.collect { message ->
                        val connState = nearbyConnectionManager.state.value as? NearbyConnectionState.Connected
                            ?: return@collect
                        handleIncomingRemoteMessage(
                            mode = GameMode.NEARBY_TWO_PLAYER,
                            isHost = connState.isHost,
                            lobbyRoute = "nearby_lobby",
                            message = message
                        )
                    }
                }

                LaunchedEffect(onlineConnectionManager) {
                    onlineConnectionManager.state.collect { state ->
                        when (state) {
                            is OnlineConnectionState.Connected -> {
                                if (state.isHost) {
                                    val hostSide = latestNearbyHostColor.resolve()
                                    val guestSide = if (hostSide == Side.WHITE) Side.BLACK else Side.WHITE
                                    val hostName = latestNearbyPlayerName.trim().ifBlank { Build.MODEL.ifBlank { "Host" } }
                                    val timeMinutes = latestNearbyTimeMinutes
                                    val timeIncrementSeconds = latestNearbyTimeIncrementSeconds
                                    val allowHints = latestNearbyAllowHints

                                    onlineConnectionManager.sendMessage(
                                        NearbyMessage.StartGame(
                                            timeMinutes = timeMinutes,
                                            guestColor = guestSide,
                                            hostName = hostName,
                                            allowHints = allowHints,
                                            timeIncrementSeconds = timeIncrementSeconds
                                        )
                                    )
                                    clearSessionAnalysis()
                                    gameViewModel.startGame(
                                        mode = GameMode.ONLINE_TWO_PLAYER,
                                        timeMinutes = timeMinutes,
                                        timeIncrementSeconds = timeIncrementSeconds,
                                        playerColor = hostSide,
                                        allowHints = allowHints,
                                        localPlayerName = hostName,
                                        opponentName = state.peerName
                                    )
                                    playGameStartSound()
                                    if (navController.currentDestination?.route != "game") {
                                        navController.navigate("game")
                                    }
                                }
                            }

                            is OnlineConnectionState.Disconnected -> {
                                val route = navController.currentDestination?.route
                                if ((route == "game" || route == "game_analysis") &&
                                    gameViewModel.gameMode.value == GameMode.ONLINE_TWO_PLAYER &&
                                    !gameViewModel.isReplayMode.value
                                ) {
                                    gameViewModel.onOpponentDisconnected(state.reason)
                                }
                            }

                            is OnlineConnectionState.Error -> {
                                val route = navController.currentDestination?.route
                                if ((route == "game" || route == "game_analysis") &&
                                    gameViewModel.gameMode.value == GameMode.ONLINE_TWO_PLAYER &&
                                    !gameViewModel.isReplayMode.value
                                ) {
                                    gameViewModel.onOpponentDisconnected(state.message)
                                }
                            }

                            else -> Unit
                        }
                    }
                }

                LaunchedEffect(onlineConnectionManager) {
                    onlineConnectionManager.incomingMessages.collect { message ->
                        val connState = onlineConnectionManager.state.value as? OnlineConnectionState.Connected
                            ?: return@collect
                        handleIncomingRemoteMessage(
                            mode = GameMode.ONLINE_TWO_PLAYER,
                            isHost = connState.isHost,
                            lobbyRoute = "online_lobby",
                            message = message
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.backgroundBrush)
                ) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = Color.Transparent
                    ) { innerPadding ->
                        NavHost(
                            navController = navController,
                            startDestination = "main_menu",
                            modifier = Modifier
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding),
                            enterTransition = {
                                fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing))
                            },
                            exitTransition = {
                                fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing))
                            },
                            popEnterTransition = {
                                fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                                    scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                                    )
                            },
                            popExitTransition = {
                                fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                                    scaleOut(
                                        targetScale = 0.94f,
                                        animationSpec = tween(150, easing = FastOutSlowInEasing)
                                    )
                            }
                        ) {
                            composable("main_menu") {
                                MainMenuScreen(
                                    on1PClick = {
                                        playMoveFeedback()
                                        navController.navigate("game_setup/1p")
                                    },
                                    on2PClick = {
                                        playMoveFeedback()
                                        navController.navigate("game_setup/2p")
                                    },
                                    onNearby2PClick = {
                                        playMoveFeedback()
                                        nearbyConnectionManager.clearError()
                                        navController.navigate("nearby_lobby")
                                    },
                                    onOnline2PClick = {
                                        playMoveFeedback()
                                        onlineConnectionManager.clearError()
                                        navController.navigate("online_lobby")
                                    },
                                    onLoadGameClick = {
                                        playMoveFeedback()
                                        savedGamesRepository.refresh()
                                        navController.navigate("saved_games")
                                    },
                                    onCustomSetupClick = {
                                        playMoveFeedback()
                                        navController.navigate("custom_setup")
                                    },
                                    onSettingsClick = {
                                        playMoveFeedback()
                                        navController.navigate("settings")
                                    },
                                    savedGamesCount = savedGames.size
                                )
                            }

                            composable("saved_games") {
                                SavedGamesScreen(
                                    savedGames = savedGames,
                                    onViewGame = { savedGame ->
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        gameViewModel.loadSavedGame(savedGame, replayOnly = true)
                                        hydrateSavedGameAnalysis(savedGame)
                                        navController.navigate("game")
                                    },
                                    onResumeGame = { savedGame ->
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        clearSessionAnalysis()
                                        gameViewModel.loadSavedGame(savedGame, replayOnly = false)
                                        playGameStartSound()
                                        navController.navigate("game")
                                        if (gameViewModel.gameMode.value == GameMode.ONE_PLAYER) {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    },
                                    onImportPgnGame = { importedGame ->
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        clearSessionAnalysis()
                                        savedGamesRepository.saveGame(importedGame)
                                        gameViewModel.loadSavedGame(importedGame, replayOnly = true)
                                        navController.navigate("game")
                                    },
                                    onExportPgn = { savedGame ->
                                        scope.launch {
                                            PgnExporter.exportAndLaunchShareSheet(
                                                context = this@MainActivity,
                                                suggestedTitle = savedGame.title,
                                                pgnProvider = { savedGame.toStandardPgn() }
                                            )
                                        }
                                    },
                                    onDeleteGame = { savedGame ->
                                        savedGamesRepository.deleteGame(savedGame.id)
                                    },
                                    onFeedback = { playMoveFeedback() },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable("nearby_lobby") {
                                NearbyLobbyScreen(
                                    connectionManager = nearbyConnectionManager,
                                    selectedTimeMinutes = nearbyTimeMinutes,
                                    selectedTimeIncrementSeconds = nearbyTimeIncrementSeconds,
                                    onTimeControlChange = { minutes, incrementSeconds ->
                                        nearbyTimeMinutes = minutes
                                        nearbyTimeIncrementSeconds = incrementSeconds
                                    },
                                    selectedHostColor = nearbyHostColor,
                                    onHostColorChange = { nearbyHostColor = it },
                                    allowHints = nearbyAllowHints,
                                    onAllowHintsChange = { nearbyAllowHints = it },
                                    playerName = nearbyPlayerName,
                                    onPlayerNameChange = {
                                        userEditedNearbyName = true
                                        nearbyPlayerName = it
                                    },
                                    onFeedback = { playMoveFeedback() },
                                    onBack = {
                                        nearbyConnectionManager.stopBrowsing()
                                        navController.popBackStack()
                                    }
                                )
                            }

                            composable("online_lobby") {
                                OnlineLobbyScreen(
                                    connectionManager = onlineConnectionManager,
                                    selectedTimeMinutes = nearbyTimeMinutes,
                                    selectedTimeIncrementSeconds = nearbyTimeIncrementSeconds,
                                    onTimeControlChange = { minutes, incrementSeconds ->
                                        nearbyTimeMinutes = minutes
                                        nearbyTimeIncrementSeconds = incrementSeconds
                                    },
                                    selectedHostColor = nearbyHostColor,
                                    onHostColorChange = { nearbyHostColor = it },
                                    allowHints = nearbyAllowHints,
                                    onAllowHintsChange = { nearbyAllowHints = it },
                                    playerName = nearbyPlayerName,
                                    onPlayerNameChange = {
                                        userEditedNearbyName = true
                                        nearbyPlayerName = it
                                    },
                                    onFeedback = { playMoveFeedback() },
                                    onBack = {
                                        onlineConnectionManager.cancelHostingOrJoining()
                                        navController.popBackStack()
                                    }
                                )
                            }

                            composable("game_setup/{mode}") { backStackEntry ->
                                val modeStr = backStackEntry.arguments?.getString("mode")
                                val is1PMode = modeStr == "1p"

                                GameSetupScreen(
                                    is1PMode = is1PMode,
                                    onFeedback = { playMoveFeedback() },
                                    onBack = { navController.popBackStack() },
                                    onStartGame = { timeMinutes, timeIncrementSeconds, playerColor, elo, pieceOrientation, allowHints, maxThinkTimeSeconds ->
                                        playMoveFeedback()
                                        clearSessionAnalysis()
                                        val mode = if (is1PMode) GameMode.ONE_PLAYER else GameMode.TWO_PLAYER
                                        gameViewModel.startGame(
                                            mode = mode,
                                            timeMinutes = timeMinutes,
                                            timeIncrementSeconds = timeIncrementSeconds,
                                            playerColor = playerColor,
                                            elo = elo,
                                            pieceOrientation = pieceOrientation,
                                            allowHints = if (is1PMode) true else allowHints,
                                            engineMaxThinkTimeSeconds = maxThinkTimeSeconds
                                        )
                                        playGameStartSound()
                                        navController.navigate("game")
                                        if (is1PMode) {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    }
                                )
                            }

                            composable("custom_setup") {
                                CustomSetupScreen(
                                    boardStyle = boardStyle,
                                    onFeedback = { playMoveFeedback() },
                                    onBack = { navController.popBackStack() },
                                    onStartGame = { fen, isEngineGame, playerColor, elo ->
                                        playMoveFeedback()
                                        clearSessionAnalysis()
                                        gameViewModel.startGame(
                                            mode = if (isEngineGame) GameMode.ONE_PLAYER else GameMode.TWO_PLAYER,
                                            timeMinutes = 0,
                                            playerColor = playerColor,
                                            customFen = fen,
                                            elo = elo
                                        )
                                        playGameStartSound()
                                        navController.navigate("game")
                                        if (isEngineGame) {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    }
                                )
                            }

                            composable("game") {
                                val isReplayMode by gameViewModel.isReplayMode.collectAsState()
                                val isPlayPositionSession by gameViewModel.isPlayPositionSession.collectAsState()
                                val isGameOverState by gameViewModel.isGameOver.collectAsState()
                                val isAnalysisActive = isReplayMode || isPlayPositionSession

                                LaunchedEffect(isGameOverState) {
                                    if (isGameOverState && isEngineThinking) {
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                    }
                                }
                                val displayedBoardFen by gameViewModel.displayedBoardFen.collectAsState()
                                val currentViewIndex by gameViewModel.currentViewIndex.collectAsState()
                                val moveHistory by gameViewModel.moveHistory.collectAsState()
                                val latestViewIndex by rememberUpdatedState(currentViewIndex)
                                val latestEngineThinking by rememberUpdatedState(isEngineThinking)
                                val latestRunningGameAnalysis by rememberUpdatedState(isRunningGameAnalysis)

                                var moveClassifications by remember { mutableStateOf<Map<Int, MoveClassification>>(emptyMap()) }
                                var forcedPlies by remember { mutableStateOf<Set<Int>>(emptySet()) }
                                var isEvaluatingReplay by remember { mutableStateOf(false) }

                                val currentFens = gameViewModel.getAllFens()
                                val currentInitialFen = currentFens.firstOrNull() ?: Constants.startStandardFENPosition
                                val currentUciMoves = remember(moveHistory) {
                                    moveHistory.map { NearbyProtocol.toUci(it) }
                                }
                                val hasCompletedAnalysis = completedAnalysisResult != null &&
                                    completedAnalysisResult!!.request.initialFen == currentInitialFen &&
                                    completedAnalysisResult!!.request.uciMoves == currentUciMoves

                                val replayEvaluation = if (isAnalysisActive) {
                                    sharedEvalCache[displayedBoardFen] ?: if (isPlayPositionSession && currentViewIndex > 0) {
                                        sharedEvalCache[currentFens.getOrNull(currentViewIndex - 1)]
                                    } else {
                                        null
                                    }
                                } else {
                                    null
                                }

                                LaunchedEffect(isAnalysisActive, moveHistory, isEngineThinking, isRunningGameAnalysis, completedAnalysisResult) {
                                    if (!isAnalysisActive || isRunningGameAnalysis) {
                                        if (!isAnalysisActive) {
                                            moveClassifications = emptyMap()
                                            forcedPlies = emptySet()
                                        }
                                        isEvaluatingReplay = false
                                        return@LaunchedEffect
                                    }

                                    val fens = gameViewModel.getAllFens()
                                    val movesSnapshot = moveHistory.toList()
                                    if (fens.isEmpty()) {
                                        forcedPlies = emptySet()
                                        return@LaunchedEffect
                                    }

                                    val initialFen = fens.firstOrNull()
                                    val localCache = sharedEvalCache.toMutableMap()
                                    val localClassifications = mutableMapOf<Int, MoveClassification>()
                                    val localForcedPlies = mutableSetOf<Int>()
                                    // Parse each FEN into a Board at most once, completely off the Main thread
                                    val parsedBoards = arrayOfNulls<com.github.bhlangonijr.chesslib.Board>(fens.size)

                                    fun boardAt(index: Int): com.github.bhlangonijr.chesslib.Board? {
                                        if (index !in fens.indices) return null
                                        parsedBoards[index]?.let { return it }
                                        val loaded = runCatching {
                                            com.github.bhlangonijr.chesslib.Board().apply { loadFromFen(fens[index]) }
                                        }.getOrNull()
                                        parsedBoards[index] = loaded
                                        return loaded
                                    }

                                    val (uciMoves, bookPlyLimit) = withContext(Dispatchers.Default) {
                                        val ucis = movesSnapshot.map { NearbyProtocol.toUci(it) }
                                        val bookLimit = OpeningBook.computeBookPlyLimit(initialFen, fens)
                                        // 1. Tag opening book moves, forced (only-legal) moves & terminal positions off the UI thread
                                        for (ply in 1..bookLimit.coerceAtMost(movesSnapshot.size)) {
                                            localClassifications[ply] = MoveClassification.BOOK
                                        }
                                        for (ply in 1..movesSnapshot.size) {
                                            val boardBefore = boardAt(ply - 1) ?: continue
                                            if (MoveClassifier.isForcedMove(boardBefore)) {
                                                localForcedPlies.add(ply)
                                            }
                                        }
                                        for (idx in fens.indices) {
                                            val fen = fens[idx]
                                            if (fen !in localCache) {
                                                val b = boardAt(idx) ?: continue
                                                if (b.isMated) {
                                                    val whiteWon = b.sideToMove == Side.BLACK
                                                    localCache[fen] = EngineEvaluation(
                                                        isTerminalWhiteWin = whiteWon,
                                                        isTerminalBlackWin = !whiteWon
                                                    )
                                                } else if (b.isStaleMate || b.isDraw) {
                                                    localCache[fen] = EngineEvaluation(whiteCentipawns = 0)
                                                }
                                            }
                                        }
                                        ucis to bookLimit
                                    }

                                    fun classifyPlyOnBackground(ply: Int) {
                                        if (ply !in 1..movesSnapshot.size) return
                                        val beforeFen = fens.getOrNull(ply - 1) ?: return
                                        val afterFen = fens.getOrNull(ply) ?: return
                                        val evalBefore = localCache[beforeFen] ?: return
                                        val evalAfter = localCache[afterFen] ?: return
                                        val evalTwoPliesAgo = if (ply >= 2) {
                                            fens.getOrNull(ply - 2)?.let { localCache[it] }
                                        } else {
                                            null
                                        }

                                        val boardBefore = boardAt(ply - 1) ?: return
                                        val boardAfter = boardAt(ply) ?: return
                                        val previousMove = if (ply >= 2) movesSnapshot.getOrNull(ply - 2) else null
                                        val previousClassification = if (ply >= 2) localClassifications[ply - 1] else null
                                        val classification = MoveClassifier.classify(
                                            plyIndex = ply,
                                            initialFen = initialFen,
                                            uciMovesUpToPly = uciMoves.take(ply),
                                            boardBefore = boardBefore,
                                            boardAfter = boardAfter,
                                            move = movesSnapshot[ply - 1],
                                            evalBefore = evalBefore,
                                            evalAfter = evalAfter,
                                            evalTwoPliesAgo = evalTwoPliesAgo,
                                            isBookMoveOverride = ply <= bookPlyLimit,
                                            previousMove = previousMove,
                                            previousClassification = previousClassification
                                        )
                                        if (classification != null) {
                                            localClassifications[ply] = classification
                                        } else {
                                            localClassifications.remove(ply)
                                        }
                                    }

                                    // Classify any plies already available from cache off the UI thread
                                    withContext(Dispatchers.Default) {
                                        for (ply in 1..movesSnapshot.size) {
                                            classifyPlyOnBackground(ply)
                                        }
                                    }
                                    sharedEvalCache = localCache.toMap()
                                    moveClassifications = localClassifications.toMap()
                                    forcedPlies = localForcedPlies.toSet()

                                    // 2. Priority-driven Stockfish analysis loop (viewed position first, then full game)
                                    // Pause background evaluation while Stockfish is actively calculating a live move or hint.
                                    if (isEngineThinking) {
                                        isEvaluatingReplay = false
                                        return@LaunchedEffect
                                    }
                                    isEvaluatingReplay = true
                                    try {
                                        while (true) {
                                            val viewIdx = latestViewIndex.coerceIn(0, fens.lastIndex)
                                            val priorityIndices = buildList {
                                                add(viewIdx)
                                                if (viewIdx > 0) add(viewIdx - 1)
                                                if (viewIdx > 1) add(viewIdx - 2)
                                                if (viewIdx < fens.lastIndex) add(viewIdx + 1)
                                                for (i in 0..fens.lastIndex) add(i)
                                            }
                                            val nextIdx = priorityIndices.firstOrNull { idx ->
                                                fens[idx] !in localCache
                                            } ?: break

                                            val fen = fens[nextIdx]
                                            val eval = stockfishEngine.evaluatePosition(
                                                fen = fen,
                                                startFen = initialFen ?: Constants.startStandardFENPosition,
                                                uciMovesUpToPosition = uciMoves.take(nextIdx),
                                                maxDepth = 14,
                                                maxNodes = 150_000L,
                                                hashMB = 16,
                                                clearHashBefore = true
                                            )
                                            if (eval != null) {
                                                localCache[fen] = eval
                                                withContext(Dispatchers.Default) {
                                                    classifyPlyOnBackground(nextIdx)
                                                    classifyPlyOnBackground(nextIdx + 1)
                                                    classifyPlyOnBackground(nextIdx + 2)
                                                }
                                                sharedEvalCache = localCache.toMap()
                                                moveClassifications = localClassifications.toMap()
                                            } else {
                                                // Don't poison the cache with a fake 0.0 if evaluation was interrupted
                                                break
                                            }
                                        }
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        if (!latestEngineThinking &&
                                            !latestRunningGameAnalysis &&
                                            (gameViewModel.isReplayMode.value || gameViewModel.isPlayPositionSession.value)
                                        ) {
                                            stockfishEngine.stop()
                                        }
                                        throw e
                                    } finally {
                                        isEvaluatingReplay = false
                                    }
                                }

                                GameScreen(
                                    viewModel = gameViewModel,
                                    isEngineThinking = isEngineThinking,
                                    replayEvaluation = replayEvaluation,
                                    isEvaluatingReplay = isEvaluatingReplay && replayEvaluation == null,
                                    moveClassifications = moveClassifications,
                                    forcedPlies = forcedPlies,
                                    hasCompletedAnalysis = hasCompletedAnalysis,
                                    showCpuUsage = showCpuUsage,
                                    preMoveEnabled = preMoveEnabled,
                                    boardStyle = boardStyle,
                                    onBackToMenu = {
                                        val wasPlayPosition = gameViewModel.isPlayPositionSession.value
                                        searchToken++
                                        stockfishEngine.stop()
                                        gameViewModel.timerManager.stop()
                                        when (gameViewModel.gameMode.value) {
                                            GameMode.NEARBY_TWO_PLAYER -> nearbyConnectionManager.disconnect(notifyPeer = true)
                                            GameMode.ONLINE_TWO_PLAYER -> onlineConnectionManager.disconnect(notifyPeer = true)
                                            else -> Unit
                                        }
                                        isEngineThinking = false
                                        if (wasPlayPosition && gameViewModel.returnToReplayViewer()) {
                                            // Returned seamlessly to the Analysis Viewer for this game
                                        } else {
                                            val prevRoute = navController.previousBackStackEntry?.destination?.route
                                            if (prevRoute != "game_analysis") {
                                                clearSessionAnalysis()
                                            }
                                            if (prevRoute == "nearby_lobby") {
                                                nearbyConnectionManager.clearError()
                                            }
                                            if (prevRoute == "online_lobby") {
                                                onlineConnectionManager.clearError()
                                            }
                                            if (!navController.popBackStack()) {
                                                navController.popBackStack("main_menu", false)
                                            }
                                        }
                                    },
                                    onResumeFromReplay = {
                                        playMoveFeedback()
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        if (gameViewModel.resumeFromReplay()) {
                                            playGameStartSound()
                                            if (gameViewModel.gameMode.value == GameMode.ONE_PLAYER) {
                                                triggerEngineMoveIfNeeded()
                                            }
                                        }
                                    },
                                    onPlayPositionFromReplay = { selectedMode, selectedColor, selectedElo ->
                                        playMoveFeedback()
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        if (gameViewModel.playFromCurrentReplayPosition(
                                                mode = selectedMode,
                                                playerColor = selectedColor,
                                                elo = selectedElo
                                            )
                                        ) {
                                            playGameStartSound()
                                            if (selectedMode == GameMode.ONE_PLAYER) {
                                                triggerEngineMoveIfNeeded()
                                            }
                                        }
                                    },
                                    onShowReplayBestMove = {
                                        playMoveFeedback()
                                        val currentBoard = gameViewModel.displayedBoard.value
                                        val fen = currentBoard.fen
                                        val cachedBestUci = sharedEvalCache[fen]?.bestMoveUci
                                        if (cachedBestUci != null) {
                                            val move = NearbyProtocol.parseUciMove(cachedBestUci, currentBoard.sideToMove)
                                            if (move != null) {
                                                gameViewModel.setHintMove(move)
                                            }
                                        } else {
                                            scope.launch {
                                                isEngineThinking = true
                                                try {
                                                    val eval = stockfishEngine.evaluatePosition(
                                                        fen = fen,
                                                        startFen = currentInitialFen,
                                                        uciMovesUpToPosition = currentUciMoves.take(currentViewIndex),
                                                        maxDepth = 16,
                                                        maxNodes = 300_000L,
                                                        hashMB = 16,
                                                        clearHashBefore = true
                                                    )
                                                    if (eval != null) {
                                                        sharedEvalCache = sharedEvalCache + (fen to eval)
                                                        val bestUci = eval.bestMoveUci
                                                        if (bestUci != null && gameViewModel.displayedBoard.value.fen == fen) {
                                                            val move = NearbyProtocol.parseUciMove(bestUci, currentBoard.sideToMove)
                                                            if (move != null) {
                                                                gameViewModel.setHintMove(move)
                                                            }
                                                        }
                                                    }
                                                } finally {
                                                    isEngineThinking = false
                                                }
                                            }
                                        }
                                    },
                                    onAnalyzeGame = {
                                        playMoveFeedback()
                                        val loaded = gameViewModel.getLastLoadedSavedGame()
                                        val persistedId = when {
                                            gameViewModel.isReplayMode.value && loaded != null && savedGames.any { it.id == loaded.id } -> loaded.id
                                            !gameViewModel.isReplayMode.value && lastSavedLiveGameId != null && savedGames.any { it.id == lastSavedLiveGameId } -> lastSavedLiveGameId
                                            else -> null
                                        }
                                        val request = gameViewModel.buildAnalysisRequest(persistedSavedGameId = persistedId)
                                        startGameAnalysis(request)
                                    },
                                    onBackToAnalysis = {
                                        playMoveFeedback()
                                        if (completedAnalysisResult != null) {
                                            if (navController.previousBackStackEntry?.destination?.route == "game_analysis") {
                                                navController.popBackStack()
                                            } else {
                                                navController.navigate("game_analysis")
                                            }
                                        }
                                    },
                                    onMoveMade = {
                                        playBoardMoveHaptic()
                                        if (gameViewModel.gameMode.value.isRemoteMultiplayer) {
                                            val history = gameViewModel.moveHistory.value
                                            val lastMove = history.lastOrNull()
                                            if (lastMove != null) {
                                                sendRemoteMessage(
                                                    NearbyMessage.MoveMade(
                                                        uci = NearbyProtocol.toUci(lastMove),
                                                        moveNumber = history.size,
                                                        whiteTimeMs = gameViewModel.timerManager.whiteTimeMs.value,
                                                        blackTimeMs = gameViewModel.timerManager.blackTimeMs.value
                                                    )
                                                )
                                            }
                                        } else {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    },
                                    onNavigationOrUndo = {
                                        playMoveFeedback()
                                    },
                                    onMoveNavigated = { targetIndex, previousIndex ->
                                        playMoveFeedback()
                                        if (targetIndex != previousIndex) {
                                            val sound = if (targetIndex == 0 || targetIndex == previousIndex - 1) {
                                                ChessSound.MOVE
                                            } else {
                                                val record = gameViewModel.moveRecords.value.getOrNull(targetIndex - 1)
                                                val boardAtTarget = gameViewModel.displayedBoard.value
                                                val atEnd = targetIndex == gameViewModel.moveHistory.value.size
                                                val msg = if (atEnd && gameViewModel.isGameOver.value) {
                                                    gameViewModel.gameOverMessage.value
                                                } else {
                                                    ""
                                                }
                                                resolveSoundForMove(record, boardAtTarget, msg)
                                            }
                                            playSound(sound)
                                        }
                                    },
                                    onBlockedPastMoveTap = {
                                        playDoubleVibrationFeedback()
                                    },
                                    onUndoMove = {
                                        playMoveFeedback()
                                        if (isEngineThinking) {
                                            searchToken++
                                            stockfishEngine.stop()
                                            isEngineThinking = false
                                        }
                                        gameViewModel.undoMove()
                                    },
                                    onResignConfirmed = {
                                        playMoveFeedback()
                                        if (gameViewModel.isPlayPositionSession.value) {
                                            searchToken++
                                            stockfishEngine.stop()
                                            gameViewModel.timerManager.stop()
                                            gameViewModel.clearPreMove()
                                            isEngineThinking = false
                                            if (!gameViewModel.returnToReplayViewer()) {
                                                navController.popBackStack()
                                            }
                                        } else when (gameViewModel.gameMode.value) {
                                            GameMode.NEARBY_TWO_PLAYER, GameMode.ONLINE_TWO_PLAYER -> {
                                                sendRemoteMessage(NearbyMessage.Resign)
                                                gameViewModel.resignNearbyGame()
                                            }
                                            GameMode.ONE_PLAYER, GameMode.TWO_PLAYER -> {
                                                searchToken++
                                                stockfishEngine.stop()
                                                isEngineThinking = false
                                                gameViewModel.resignPassAndPlayGame()
                                            }
                                        }
                                    },
                                    onResumePassAndPlay = {
                                        playMoveFeedback()
                                        gameViewModel.resumePassAndPlayGame()
                                        if (gameViewModel.gameMode.value == GameMode.ONE_PLAYER) {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    },
                                    onNewGame = {
                                        playMoveFeedback()
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        clearSessionAnalysis()
                                        gameViewModel.resetGame()
                                        playGameStartSound()
                                        triggerEngineMoveIfNeeded()
                                    },
                                    onSwapSidesAndMove = {
                                        playMoveFeedback()
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        if (gameViewModel.swapSidesWithEngine() != null) {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    },
                                    onSaveGame = { title ->
                                        playMoveFeedback()
                                        val baseSnapshot = gameViewModel.createSavedGameSnapshot(title)
                                        val matchingAnalysis = completedAnalysisResult?.takeIf {
                                            it.request.initialFen == baseSnapshot.initialFen &&
                                                it.request.uciMoves == baseSnapshot.uciMoves
                                        }
                                        val snapshot = if (matchingAnalysis != null) {
                                            baseSnapshot.copy(analysisData = GameAnalysisCodec.encode(matchingAnalysis))
                                        } else {
                                            baseSnapshot
                                        }
                                        savedGamesRepository.saveGame(snapshot)
                                        if (!gameViewModel.isReplayMode.value) {
                                            lastSavedLiveGameId = snapshot.id
                                        }
                                        if (matchingAnalysis != null) {
                                            completedAnalysisResult = matchingAnalysis.copy(
                                                request = matchingAnalysis.request.copy(savedGameId = snapshot.id)
                                            )
                                        }
                                    },
                                    onExportPgn = {
                                        val title = gameViewModel.buildDefaultSaveTitle()
                                        scope.launch {
                                            PgnExporter.exportAndLaunchShareSheet(
                                                context = this@MainActivity,
                                                suggestedTitle = title,
                                                pgnProvider = { gameViewModel.exportCurrentGamePgn() }
                                            )
                                        }
                                    },
                                    onOfferDraw = {
                                        playMoveFeedback()
                                        if (sendRemoteMessage(NearbyMessage.OfferDraw)) {
                                            gameViewModel.onDrawOfferSent()
                                        }
                                    },
                                    onAcceptDraw = {
                                        playMoveFeedback()
                                        playSound(ChessSound.DRAW)
                                        sendRemoteMessage(NearbyMessage.AcceptDraw)
                                        gameViewModel.onDrawAccepted()
                                    },
                                    onDeclineDraw = {
                                        playMoveFeedback()
                                        sendRemoteMessage(NearbyMessage.DeclineDraw)
                                        gameViewModel.dismissIncomingDrawOffer()
                                    },
                                    onRequestRematch = {
                                        playMoveFeedback()
                                        if (sendRemoteMessage(NearbyMessage.RequestRematch)) {
                                            gameViewModel.onRematchRequestedByLocal()
                                        }
                                    },
                                    onAcceptRematch = {
                                        playMoveFeedback()
                                        val myNewColor = if (gameViewModel.playerSide.value == Side.WHITE) Side.BLACK else Side.WHITE
                                        val opponentNewColor = if (myNewColor == Side.WHITE) Side.BLACK else Side.WHITE
                                        val timeMinutes = gameViewModel.getLastTimeMinutes()
                                        val timeIncrementSeconds = gameViewModel.getLastTimeIncrementSeconds()
                                        val allowHints = gameViewModel.allowHints.value
                                        sendRemoteMessage(
                                            NearbyMessage.AcceptRematch(
                                                guestColor = opponentNewColor,
                                                timeMinutes = timeMinutes,
                                                allowHints = allowHints,
                                                timeIncrementSeconds = timeIncrementSeconds
                                            )
                                        )
                                        clearSessionAnalysis()
                                        gameViewModel.startNearbyRematch(
                                            newPlayerColor = myNewColor,
                                            timeMinutes = timeMinutes,
                                            timeIncrementSeconds = timeIncrementSeconds,
                                            allowHints = allowHints
                                        )
                                        playGameStartSound()
                                    },
                                    onDeclineRematch = {
                                        playMoveFeedback()
                                        sendRemoteMessage(NearbyMessage.DeclineRematch)
                                        gameViewModel.dismissIncomingRematch()
                                    },
                                    onHintRequested = {
                                        if (gameViewModel.currentViewIndex.value == gameViewModel.moveHistory.value.size) {
                                            playMoveFeedback()
                                            val hintFen = gameViewModel.board.value.fen
                                            val hintSide = gameViewModel.board.value.sideToMove
                                            stockfishEngine.stop()
                                            isEngineThinking = true
                                            scope.launch {
                                                val started = stockfishEngine.start()
                                                if (started) {
                                                    val bestMoveStr = stockfishEngine.getBestMove(
                                                        fen = hintFen,
                                                        elo = 3650,
                                                        isUnlimited = true,
                                                        maxThinkTimeMs = 1000L
                                                    )
                                                    if (bestMoveStr != null &&
                                                        gameViewModel.board.value.fen == hintFen &&
                                                        gameViewModel.currentViewIndex.value == gameViewModel.moveHistory.value.size
                                                    ) {
                                                        val move = NearbyProtocol.parseUciMove(bestMoveStr, hintSide)
                                                        if (move != null) {
                                                            gameViewModel.setHintMove(move)
                                                        }
                                                    }
                                                }
                                                isEngineThinking = false
                                            }
                                        }
                                    }
                                )
                            }

                            composable("game_analysis") {
                                val savedIdForReview = completedAnalysisResult?.request?.savedGameId
                                val canDeleteSavedAnalysis = savedIdForReview != null &&
                                    savedGames.any { it.id == savedIdForReview }
                                GameAnalysisScreen(
                                    request = pendingAnalysisRequest,
                                    result = completedAnalysisResult,
                                    isAnalyzing = isRunningGameAnalysis,
                                    analyzedPositions = analysisProgressDone,
                                    totalPositions = analysisProgressTotal,
                                    canDeleteSavedAnalysis = canDeleteSavedAnalysis,
                                    onDeleteAnalysis = {
                                        playMoveFeedback()
                                        val existing = completedAnalysisResult ?: return@GameAnalysisScreen
                                        val targetId = existing.request.savedGameId ?: return@GameAnalysisScreen
                                        savedGamesRepository.updateSavedGameAnalysis(targetId, null)
                                        gameViewModel.clearLastLoadedSavedGameAnalysis(targetId)
                                        sharedEvalCache = sharedEvalCache - existing.fensByPly.toSet()
                                        completedAnalysisResult = null
                                        pendingAnalysisRequest = null
                                        navController.popBackStack()
                                    },
                                    onMoveCategoryClick = { targetPly ->
                                        playMoveFeedback()
                                        val result = completedAnalysisResult ?: return@GameAnalysisScreen
                                        sharedEvalCache = sharedEvalCache + result.toEvalCache()
                                        gameViewModel.enterReplayViewerFromAnalysis(result, targetPly = targetPly)
                                        navController.navigate("game")
                                    },
                                    onReviewClick = {
                                        playMoveFeedback()
                                        val result = completedAnalysisResult ?: return@GameAnalysisScreen
                                        sharedEvalCache = sharedEvalCache + result.toEvalCache()
                                        gameViewModel.enterReplayViewerFromAnalysis(result)
                                        navController.navigate("game")
                                    },
                                    onCancelAnalysis = {
                                        analysisJob?.cancel()
                                        analysisJob = null
                                        if (activeAnalysisPoolId != 0L) {
                                            stockfishEngine.stopAnalysisPool(activeAnalysisPoolId)
                                            activeAnalysisPoolId = 0L
                                        } else {
                                            stockfishEngine.stopAnalysisPool(0L)
                                        }
                                        isRunningGameAnalysis = false
                                        navController.popBackStack()
                                    },
                                    onFeedback = { playMoveFeedback() },
                                    onBack = {
                                        playMoveFeedback()
                                        navController.popBackStack()
                                    }
                                )
                            }

                            composable("settings") {
                                SettingsScreen(
                                    soundFeedbackEnabled = soundFeedbackEnabled,
                                    hapticsEnabled = hapticsEnabled,
                                    showCpuUsage = showCpuUsage,
                                    preMoveEnabled = preMoveEnabled,
                                    themeMode = themeMode,
                                    boardStyle = boardStyle,
                                    onPreviewSound = {
                                        soundManager.play(ChessSound.MOVE, enabled = true)
                                    },
                                    onThemeModePreview = { previewThemeMode = it },
                                    onSaveSettings = { newSound, newHaptics, newCpu, newPreMove, newTheme, newBoard ->
                                        previewThemeMode = newTheme
                                        scope.launch {
                                            settingsManager.updateAll(
                                                soundFeedbackEnabled = newSound,
                                                hapticsEnabled = newHaptics,
                                                showCpuUsage = newCpu,
                                                preMoveEnabled = newPreMove,
                                                themeMode = newTheme,
                                                boardStyle = newBoard
                                            )
                                            previewThemeMode = null
                                        }
                                    },
                                    onBack = {
                                        navController.popBackStack()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isChangingConfigurations) {
            stockfishEngine.stop()
        } else {
            nearbyConnectionManager.disconnect(notifyPeer = true)
            nearbyConnectionManager.release()
            onlineConnectionManager.disconnect(notifyPeer = true)
            onlineConnectionManager.release()
            soundManager.release()
            stockfishEngine.destroy()
        }
    }
}
