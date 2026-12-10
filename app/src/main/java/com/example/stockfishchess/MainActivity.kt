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
import androidx.compose.runtime.produceState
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
import com.example.stockfishchess.engine.LiveMultiPvSnapshot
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
import com.example.stockfishchess.game.VariationClassificationResult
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
                var activeHintJob by remember { mutableStateOf<Job?>(null) }
                val activeForegroundEngineRequests = remember { AtomicInteger(0) }

                var sharedEvalCache by remember { mutableStateOf<Map<String, EngineEvaluation>>(emptyMap()) }
                var liveHintCache by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
                var liveMultiPvCache by remember { mutableStateOf<Map<String, LiveMultiPvSnapshot>>(emptyMap()) }
                var pendingAnalysisRequest by remember { mutableStateOf<GameAnalysisRequest?>(null) }
                var completedAnalysisResult by remember { mutableStateOf<GameAnalysisResult?>(null) }
                var isRunningGameAnalysis by remember { mutableStateOf(false) }
                var analysisError by remember { mutableStateOf<String?>(null) }
                var analysisProgressDone by remember { mutableIntStateOf(0) }
                var analysisProgressTotal by remember { mutableIntStateOf(0) }
                var analysisJob by remember { mutableStateOf<Job?>(null) }
                var activeAnalysisPoolId by remember { mutableStateOf(0L) }
                var lastSavedLiveGameId by remember { mutableStateOf<String?>(null) }

                fun cancelForegroundSearch() {
                    activeHintJob?.cancel()
                    activeHintJob = null
                    searchToken++
                    stockfishEngine.stop()
                    isEngineThinking = false
                }

                fun clearSessionAnalysis() {
                    activeHintJob?.cancel()
                    activeHintJob = null
                    analysisJob?.cancel()
                    analysisJob = null
                    if (activeAnalysisPoolId != 0L) {
                        stockfishEngine.stopAnalysisPool(activeAnalysisPoolId)
                        activeAnalysisPoolId = 0L
                    }
                    isRunningGameAnalysis = false
                    analysisError = null
                    pendingAnalysisRequest = null
                    completedAnalysisResult = null
                    sharedEvalCache = emptyMap()
                    liveHintCache = emptyMap()
                    liveMultiPvCache = emptyMap()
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
                    cancelForegroundSearch()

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
                    analysisError = null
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
                                // Device-Independent Chunked Overlapping Reverse-Order Parallelism:
                                // Always partition into the same logical chunks (up to 4, independent of
                                // device worker count), clear the 64 MB TT at the start of every chunk,
                                // prime each seam with P_{range.last + 1}, and evaluate every non-terminal
                                // ply (including opening book) at uniform Depth 20 / 2,000,000 nodes.
                                // This eliminates both cross-device chunk drift and the opening-book
                                // depth cliff while staying bit-exact across 1-, 2-, and 4-worker phones.
                                val poolHashMB = 64
                                val analysisDepth = 20
                                val analysisNodes = 2_000_000L
                                val (poolId, rawWorkerCount) = stockfishEngine.openAnalysisPool(hashMB = poolHashMB)
                                activeAnalysisPoolId = poolId

                                val chunks = GameAnalyzer.partitionAnalysisChunks(
                                    isTerminal = isTerminal,
                                    maxLogicalChunks = 4
                                )
                                val activeWorkers = rawWorkerCount.coerceIn(1, chunks.size.coerceAtLeast(1))
                                val nextChunkClaim = AtomicInteger(0)

                                try {
                                    coroutineScope {
                                        for (workerIdx in 0 until activeWorkers) {
                                            launch(Dispatchers.IO) {
                                                while (true) {
                                                    val claim = nextChunkClaim.getAndIncrement()
                                                    if (claim >= chunks.size) break
                                                    // Highest-ply chunks first so single-chunk runs on worker 0
                                                    val chunkIndex = chunks.lastIndex - claim
                                                    val range = chunks[chunkIndex]
                                                    // Reset this worker's 64 MB TT at the start of every chunk so
                                                    // 1-, 2-, and 4-worker devices observe identical TT state.
                                                    var needsFreshHash = true

                                                    // 1-ply overlap primer at upper boundary to warm this chunk's TT
                                                    // with P_{range.last + 1} before stepping backward through it.
                                                    val primerIdx = range.last + 1
                                                    if (primerIdx <= fens.lastIndex && !isTerminal[primerIdx]) {
                                                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                        stockfishEngine.evaluatePositionOnWorker(
                                                            poolId = poolId,
                                                            workerIndex = workerIdx,
                                                            fen = fens[primerIdx],
                                                            startFen = startFen,
                                                            uciMovesUpToPosition = uciMoves.take(primerIdx),
                                                            maxDepth = analysisDepth,
                                                            maxNodes = analysisNodes,
                                                            hashMB = poolHashMB,
                                                            clearHashBefore = needsFreshHash
                                                        )
                                                        needsFreshHash = false
                                                    }

                                                    for (idx in range.last downTo range.first) {
                                                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                        if (isTerminal[idx]) continue
                                                        val ucisForPly = uciMoves.take(idx)
                                                        val computed = stockfishEngine.evaluatePositionOnWorker(
                                                            poolId = poolId,
                                                            workerIndex = workerIdx,
                                                            fen = fens[idx],
                                                            startFen = startFen,
                                                            uciMovesUpToPosition = ucisForPly,
                                                            maxDepth = analysisDepth,
                                                            maxNodes = analysisNodes,
                                                            hashMB = poolHashMB,
                                                            clearHashBefore = needsFreshHash
                                                        ) ?: run {
                                                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                            if (workerIdx != 0) {
                                                                stockfishEngine.evaluatePositionOnWorker(
                                                                    poolId = poolId,
                                                                    workerIndex = 0,
                                                                    fen = fens[idx],
                                                                    startFen = startFen,
                                                                    uciMovesUpToPosition = ucisForPly,
                                                                    maxDepth = analysisDepth,
                                                                    maxNodes = analysisNodes,
                                                                    hashMB = poolHashMB,
                                                                    clearHashBefore = true
                                                                )
                                                            } else {
                                                                null
                                                            }
                                                        }
                                                        needsFreshHash = false
                                                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                                        if (computed == null) {
                                                            throw IllegalStateException("Engine evaluation interrupted on move ${idx + 1}. Please retry.")
                                                        }
                                                        evalArray[idx] = computed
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

                            val evalByPly = evalArray.mapIndexed { idx, evaluation ->
                                evaluation ?: throw IllegalStateException("Missing engine evaluation at ply $idx. Please retry.")
                            }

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
                        } catch (e: Exception) {
                            if (activeAnalysisPoolId != 0L) {
                                stockfishEngine.stopAnalysisPool(activeAnalysisPoolId)
                            }
                            analysisError = e.message ?: "Game analysis could not be completed. Please try again."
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
                ): ChessSound = ChessSound.resolveForMove(record, resultingBoard, gameOverMsg)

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
                        activeHintJob?.cancel()
                        activeHintJob = null
                        activeForegroundEngineRequests.incrementAndGet()
                        val tokenAtLaunch = ++searchToken
                        stockfishEngine.stop()
                        isEngineThinking = true
                        val engineMoveJob = scope.launch {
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
                        engineMoveJob.invokeOnCompletion { activeForegroundEngineRequests.decrementAndGet() }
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
                                        cancelForegroundSearch()
                                        gameViewModel.loadSavedGame(savedGame, replayOnly = true)
                                        hydrateSavedGameAnalysis(savedGame)
                                        navController.navigate("game")
                                    },
                                    onResumeGame = { savedGame ->
                                        cancelForegroundSearch()
                                        clearSessionAnalysis()
                                        gameViewModel.loadSavedGame(savedGame, replayOnly = false)
                                        playGameStartSound()
                                        navController.navigate("game")
                                        if (gameViewModel.gameMode.value == GameMode.ONE_PLAYER) {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    },
                                    onImportPgnGame = { importedGame ->
                                        cancelForegroundSearch()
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
                                val variationState by gameViewModel.variationState.collectAsState()
                                val isPlayPositionSession by gameViewModel.isPlayPositionSession.collectAsState()
                                val isGameOverState by gameViewModel.isGameOver.collectAsState()
                                val isAnalysisActive = isReplayMode || isPlayPositionSession

                                LaunchedEffect(isGameOverState) {
                                    if (isGameOverState && (isEngineThinking || activeHintJob?.isActive == true)) {
                                        cancelForegroundSearch()
                                    }
                                }
                                val displayedBoardFen by gameViewModel.displayedBoardFen.collectAsState()
                                val currentViewIndex by gameViewModel.currentViewIndex.collectAsState()
                                val moveHistory by gameViewModel.moveHistory.collectAsState()
                                val latestViewIndex by rememberUpdatedState(currentViewIndex)
                                val latestEngineThinking by rememberUpdatedState(isEngineThinking)
                                val latestRunningGameAnalysis by rememberUpdatedState(isRunningGameAnalysis)

                                var isEngineLinesTabActive by rememberSaveable { mutableStateOf(false) }
                                val isInVariation = isReplayMode && variationState != null
                                LaunchedEffect(isInVariation) {
                                    isEngineLinesTabActive = isInVariation
                                }
                                var liveMultiPvSnapshot by remember { mutableStateOf<LiveMultiPvSnapshot?>(null) }
                                var isStreamingMultiPv by remember { mutableStateOf(false) }

                                var moveClassifications by remember { mutableStateOf<Map<Int, MoveClassification>>(emptyMap()) }
                                var forcedPlies by remember { mutableStateOf<Set<Int>>(emptySet()) }
                                var isEvaluatingReplay by remember { mutableStateOf(false) }

                                val currentFens = gameViewModel.getAllFens()
                                val currentInitialFen = currentFens.firstOrNull() ?: Constants.startStandardFENPosition
                                val currentUciMoves = remember(moveHistory) {
                                    moveHistory.map { NearbyProtocol.toUci(it) }
                                }
                                val activeCompletedAnalysis = completedAnalysisResult?.takeIf {
                                    it.request.initialFen == currentInitialFen &&
                                        it.request.uciMoves == currentUciMoves
                                }
                                val hasCompletedAnalysis = activeCompletedAnalysis != null

                                val isDisplayedTerminal = remember(displayedBoardFen) {
                                    val b = gameViewModel.displayedBoard.value
                                    b.isMated || b.isStaleMate || b.isDraw
                                }
                                val variationBadgeMinDepth = 12
                                val wantVariationAnalysis = isInVariation &&
                                    !isRunningGameAnalysis &&
                                    !isEngineThinking
                                val wantLiveMultiPv = wantVariationAnalysis && !isDisplayedTerminal

                                val activeLiveEval = liveMultiPvSnapshot
                                    ?.takeIf { it.fen == displayedBoardFen }
                                    ?.toPrimaryEvaluation()
                                    ?: liveMultiPvCache[displayedBoardFen]?.toPrimaryEvaluation()

                                val replayEvaluation = if (isAnalysisActive) {
                                    if (variationState != null) {
                                        val b = gameViewModel.displayedBoard.value
                                        when {
                                            b.isMated -> EngineEvaluation(
                                                isTerminalWhiteWin = b.sideToMove == Side.BLACK,
                                                isTerminalBlackWin = b.sideToMove == Side.WHITE
                                            )
                                            b.isStaleMate || b.isDraw -> EngineEvaluation(whiteCentipawns = 0)
                                            else -> activeLiveEval ?: sharedEvalCache[displayedBoardFen]
                                        }
                                    } else {
                                        activeCompletedAnalysis?.evalByPly?.getOrNull(currentViewIndex)
                                            ?: sharedEvalCache[displayedBoardFen]
                                            ?: activeLiveEval
                                            ?: if (isPlayPositionSession && currentViewIndex > 0) {
                                                sharedEvalCache[currentFens.getOrNull(currentViewIndex - 1)]
                                            } else {
                                                null
                                            }
                                    }
                                } else {
                                    null
                                }

                                // Real-time multi-core MultiPV=3 stream + missing-predecessor eval
                                // backfill while exploring a what-if variation in Game Review.
                                LaunchedEffect(
                                    wantVariationAnalysis,
                                    wantLiveMultiPv,
                                    displayedBoardFen,
                                    variationState?.anchorPly,
                                    variationState?.cursor,
                                    variationState?.fens,
                                    isEngineThinking,
                                    isRunningGameAnalysis
                                ) {
                                    if (!wantVariationAnalysis) {
                                        isStreamingMultiPv = false
                                        return@LaunchedEffect
                                    }
                                    val activeVar = variationState ?: run {
                                        isStreamingMultiPv = false
                                        return@LaunchedEffect
                                    }
                                    val cachedDisplayed = if (wantLiveMultiPv) liveMultiPvCache[displayedBoardFen] else null
                                    liveMultiPvSnapshot = cachedDisplayed

                                    val startFen = currentInitialFen
                                    val mainPrefixUcis = currentUciMoves.take(
                                        activeVar.anchorPly.coerceIn(0, currentUciMoves.size)
                                    )

                                    fun hasCachedEvalForVarIndex(varIdx: Int): Boolean {
                                        val fen = activeVar.fens.getOrNull(varIdx) ?: return true
                                        if (varIdx == 0 && activeCompletedAnalysis?.evalByPly?.getOrNull(activeVar.anchorPly) != null) {
                                            return true
                                        }
                                        if (fen in sharedEvalCache) return true
                                        val cachedPv = liveMultiPvCache[fen]
                                        return cachedPv != null && (cachedPv.depth >= variationBadgeMinDepth || cachedPv.isFinal)
                                    }

                                    suspend fun ensureEvalForVarIndex(varIdx: Int): Boolean {
                                        if (hasCachedEvalForVarIndex(varIdx)) return true
                                        val fen = activeVar.fens.getOrNull(varIdx) ?: return true
                                        val isTerminal = withContext(Dispatchers.Default) {
                                            runCatching {
                                                val b = Board().apply { loadFromFen(fen) }
                                                b.isMated || b.isStaleMate || b.isDraw
                                            }.getOrDefault(false)
                                        }
                                        if (isTerminal) return true
                                        val varUcis = activeVar.moves.take(varIdx).map { NearbyProtocol.toUci(it) }
                                        val eval = stockfishEngine.evaluatePosition(
                                            fen = fen,
                                            startFen = startFen,
                                            uciMovesUpToPosition = mainPrefixUcis + varUcis,
                                            maxDepth = 16,
                                            maxNodes = 350_000L,
                                            hashMB = 32,
                                            clearHashBefore = true
                                        )
                                        if (eval != null) {
                                            sharedEvalCache = sharedEvalCache + (fen to eval)
                                            return true
                                        }
                                        return false
                                    }

                                    try {
                                        // 1. Guarantee the immediate predecessor has an eval so the current
                                        //    variation move badge appears as soon as the live stream stabilizes
                                        //    (or immediately for terminal checkmate/stalemate variation moves).
                                        if (activeVar.cursor > 0 && !hasCachedEvalForVarIndex(activeVar.cursor - 1)) {
                                            isStreamingMultiPv = wantLiveMultiPv
                                            ensureEvalForVarIndex(activeVar.cursor - 1)
                                        }

                                        // 2. Stream live Top-3 MultiPV lines for the displayed variation position.
                                        if (wantLiveMultiPv && (cachedDisplayed == null || !cachedDisplayed.isFinal)) {
                                            val (_, historyUcis) = gameViewModel.getDisplayedPositionHistory()
                                            isStreamingMultiPv = true
                                            stockfishEngine.streamMultiPv(
                                                fen = displayedBoardFen,
                                                startFen = startFen,
                                                uciMovesUpToPosition = historyUcis,
                                                multiPv = 3,
                                                maxDepth = 22,
                                                maxNodes = 6_000_000L
                                            ).collect { snapshot ->
                                                if (gameViewModel.displayedBoardFen.value == snapshot.fen) {
                                                    val currentSnap = liveMultiPvSnapshot
                                                    if (currentSnap == null ||
                                                        currentSnap.fen != snapshot.fen ||
                                                        snapshot.depth >= currentSnap.depth ||
                                                        snapshot.isFinal
                                                    ) {
                                                        liveMultiPvSnapshot = snapshot
                                                    }
                                                }
                                                if (snapshot.depth >= variationBadgeMinDepth || snapshot.isFinal) {
                                                    val existing = liveMultiPvCache[snapshot.fen]
                                                    if (existing == null ||
                                                        snapshot.depth > existing.depth ||
                                                        (snapshot.isFinal && !existing.isFinal)
                                                    ) {
                                                        val updated = if (liveMultiPvCache.size >= 128 && snapshot.fen !in liveMultiPvCache) {
                                                            liveMultiPvCache.entries.drop(1).associate { it.key to it.value } +
                                                                (snapshot.fen to snapshot)
                                                        } else {
                                                            liveMultiPvCache + (snapshot.fen to snapshot)
                                                        }
                                                        liveMultiPvCache = updated
                                                    }
                                                }
                                            }
                                        }
                                        isStreamingMultiPv = false

                                        // 3. Backfill any skipped variation plies (e.g. rapid multi-move clicks)
                                        //    so every What-if chip receives its move classification badge.
                                        for (idx in 0..activeVar.moves.size) {
                                            if (idx == activeVar.cursor && wantLiveMultiPv) continue
                                            if (!hasCachedEvalForVarIndex(idx)) {
                                                if (!ensureEvalForVarIndex(idx)) break
                                            }
                                        }
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        if (activeForegroundEngineRequests.get() == 0 &&
                                            !latestEngineThinking &&
                                            !latestRunningGameAnalysis
                                        ) {
                                            stockfishEngine.stop()
                                        }
                                        throw e
                                    } finally {
                                        isStreamingMultiPv = false
                                    }
                                }

                                val variationLiveBadgeSnapshot = liveMultiPvSnapshot?.takeIf {
                                    it.fen == displayedBoardFen && (it.depth >= variationBadgeMinDepth || it.isFinal)
                                }
                                val variationClassificationResult by produceState(
                                    initialValue = VariationClassificationResult(emptyMap(), emptySet()),
                                    isInVariation,
                                    variationState,
                                    variationLiveBadgeSnapshot,
                                    liveMultiPvCache,
                                    sharedEvalCache,
                                    activeCompletedAnalysis,
                                    moveClassifications
                                ) {
                                    val activeVar = if (isInVariation) variationState else null
                                    if (activeVar == null) {
                                        value = VariationClassificationResult(emptyMap(), emptySet())
                                        return@produceState
                                    }
                                    val fensSnapshot = gameViewModel.getAllFens()
                                    val movesSnapshot = moveHistory.toList()
                                    val mainClassSnapshot = moveClassifications
                                    val completedSnapshot = activeCompletedAnalysis
                                    val sharedSnapshot = sharedEvalCache
                                    val pvCacheSnapshot = liveMultiPvCache
                                    val liveSnap = variationLiveBadgeSnapshot

                                    value = withContext(Dispatchers.Default) {
                                        MoveClassifier.classifyVariation(
                                            initialFen = fensSnapshot.firstOrNull(),
                                            mainFens = fensSnapshot,
                                            mainMoves = movesSnapshot,
                                            mainClassifications = mainClassSnapshot,
                                            variation = activeVar,
                                            evalLookup = { globalPly, fen ->
                                                if (globalPly <= activeVar.anchorPly) {
                                                    completedSnapshot?.evalByPly?.getOrNull(globalPly)
                                                        ?: sharedSnapshot[fen]
                                                        ?: pvCacheSnapshot[fen]
                                                            ?.takeIf { it.depth >= variationBadgeMinDepth || it.isFinal }
                                                            ?.toPrimaryEvaluation()
                                                } else {
                                                    liveSnap?.takeIf { it.fen == fen }?.toPrimaryEvaluation()
                                                        ?: pvCacheSnapshot[fen]
                                                            ?.takeIf { it.depth >= variationBadgeMinDepth || it.isFinal }
                                                            ?.toPrimaryEvaluation()
                                                        ?: sharedSnapshot[fen]
                                                }
                                            }
                                        )
                                    }
                                }

                                LaunchedEffect(isAnalysisActive, moveHistory, isEngineThinking, isRunningGameAnalysis, completedAnalysisResult, isInVariation) {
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
                                    val matchingCompleted = completedAnalysisResult?.takeIf {
                                        it.request.initialFen == (initialFen ?: Constants.startStandardFENPosition) &&
                                            it.fensByPly.size == fens.size &&
                                            it.request.uciMoves == movesSnapshot.map { m -> NearbyProtocol.toUci(m) }
                                    }
                                    if (matchingCompleted != null) {
                                        val completedForced = withContext(Dispatchers.Default) {
                                            MoveClassifier.findForcedPlies(fens, movesSnapshot.size)
                                        }
                                        // Use the exact per-ply classifications & evaluations from Game Analysis
                                        // as the single source of truth (no FEN-collision or depth drift).
                                        sharedEvalCache = sharedEvalCache + matchingCompleted.toEvalCache()
                                        moveClassifications = matchingCompleted.classificationsByPly
                                        forcedPlies = completedForced
                                        isEvaluatingReplay = false
                                        return@LaunchedEffect
                                    }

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
                                    // Pause background evaluation while Stockfish is calculating a live move, hint,
                                    // or streaming live MultiPV=3 lines.
                                    if (isEngineThinking || isInVariation) {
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
                                                maxDepth = 16,
                                                maxNodes = 350_000L,
                                                hashMB = 32,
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
                                        if (activeForegroundEngineRequests.get() == 0 &&
                                            !latestEngineThinking &&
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
                                    isEvaluatingReplay = (isEvaluatingReplay || isStreamingMultiPv) && replayEvaluation == null,
                                    moveClassifications = moveClassifications,
                                    forcedPlies = forcedPlies,
                                    variationClassifications = variationClassificationResult.classificationsByCursor,
                                    variationForcedCursors = variationClassificationResult.forcedCursors,
                                    hasCompletedAnalysis = hasCompletedAnalysis,
                                    liveMultiPvSnapshot = liveMultiPvSnapshot,
                                    isStreamingMultiPv = isStreamingMultiPv,
                                    isEngineLinesTabActive = isEngineLinesTabActive,
                                    onEngineLinesTabChange = { isEngineLinesTabActive = it },
                                    onVariationMoveMade = { record ->
                                        val resultingBoard = gameViewModel.displayedBoard.value
                                        playSound(resolveSoundForMove(record, resultingBoard))
                                        when {
                                            record.isCheckmate || resultingBoard.isMated -> playCheckmateFeedback()
                                            record.isCheck -> playCheckFeedback()
                                            else -> playMoveFeedback()
                                        }
                                    },
                                    onVariationNavigated = { targetCursor, previousCursor, record ->
                                        playMoveFeedback()
                                        if (targetCursor != previousCursor) {
                                            if (activeHintJob?.isActive == true) {
                                                cancelForegroundSearch()
                                            }
                                            val sound = if (targetCursor == 0 || targetCursor == previousCursor - 1) {
                                                ChessSound.MOVE
                                            } else {
                                                resolveSoundForMove(record, gameViewModel.displayedBoard.value)
                                            }
                                            playSound(sound)
                                        }
                                    },
                                    showCpuUsage = showCpuUsage,
                                    preMoveEnabled = preMoveEnabled,
                                    boardStyle = boardStyle,
                                    onBackToMenu = {
                                        val wasPlayPosition = gameViewModel.isPlayPositionSession.value
                                        cancelForegroundSearch()
                                        gameViewModel.timerManager.stop()
                                        when (gameViewModel.gameMode.value) {
                                            GameMode.NEARBY_TWO_PLAYER -> nearbyConnectionManager.disconnect(notifyPeer = true)
                                            GameMode.ONLINE_TWO_PLAYER -> onlineConnectionManager.disconnect(notifyPeer = true)
                                            else -> Unit
                                        }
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
                                        cancelForegroundSearch()
                                        if (gameViewModel.resumeFromReplay()) {
                                            playGameStartSound()
                                            if (gameViewModel.gameMode.value == GameMode.ONE_PLAYER) {
                                                triggerEngineMoveIfNeeded()
                                            }
                                        }
                                    },
                                    onPlayPositionFromReplay = { selectedMode, selectedColor, selectedElo ->
                                        playMoveFeedback()
                                        cancelForegroundSearch()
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
                                        val activeVar = gameViewModel.variationState.value
                                        val viewIdx = gameViewModel.currentViewIndex.value
                                        val currentBoard = gameViewModel.displayedBoard.value.clone()
                                        if (!currentBoard.isMated && !currentBoard.isStaleMate && !currentBoard.isDraw) {
                                            val fen = currentBoard.fen
                                            val (startFenForViewer, historyUcis) = gameViewModel.getDisplayedPositionHistory()
                                            val cachedMove = if (activeVar != null) {
                                                MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = liveMultiPvSnapshot?.takeIf { it.fen == fen }?.lines?.firstOrNull()?.uciMoves?.firstOrNull()
                                                        ?: liveMultiPvCache[fen]?.lines?.firstOrNull()?.uciMoves?.firstOrNull()
                                                        ?: sharedEvalCache[fen]?.bestMoveUci
                                                )
                                            } else {
                                                MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = activeCompletedAnalysis?.evalByPly?.getOrNull(viewIdx)?.bestMoveUci
                                                ) ?: MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = sharedEvalCache[fen]?.bestMoveUci
                                                ) ?: MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = liveMultiPvSnapshot?.takeIf { it.fen == fen }?.lines?.firstOrNull()?.uciMoves?.firstOrNull()
                                                )
                                            }
                                            if (cachedMove != null) {
                                                gameViewModel.setHintMove(cachedMove)
                                            } else {
                                                activeHintJob?.cancel()
                                                activeForegroundEngineRequests.incrementAndGet()
                                                val tokenAtLaunch = ++searchToken
                                                stockfishEngine.stop()
                                                isEngineThinking = true
                                                val bestMoveJob = scope.launch {
                                                    try {
                                                        val started = stockfishEngine.start()
                                                        if (started) {
                                                            if (activeVar != null) {
                                                                val hintUci = stockfishEngine.getLiveHint(
                                                                    startFen = startFenForViewer,
                                                                    uciMovesUpToPosition = historyUcis,
                                                                    maxDepth = 20,
                                                                    maxNodes = 3_000_000L
                                                                )
                                                                if (hintUci != null && tokenAtLaunch == searchToken) {
                                                                    val legalMove = MoveClassifier.resolveLegalBestMove(
                                                                        board = currentBoard,
                                                                        uci = hintUci
                                                                    )
                                                                    if (legalMove != null && gameViewModel.displayedBoard.value.fen == fen) {
                                                                        gameViewModel.setHintMove(legalMove)
                                                                    }
                                                                }
                                                            } else {
                                                                // Use the exact same deterministic MultiPV=2 config as the Game Viewer
                                                                // badge loop so the Best Move arrow and move badges always agree.
                                                                val eval = stockfishEngine.evaluatePosition(
                                                                    fen = fen,
                                                                    startFen = startFenForViewer,
                                                                    uciMovesUpToPosition = historyUcis,
                                                                    maxDepth = 16,
                                                                    maxNodes = 350_000L,
                                                                    hashMB = 32,
                                                                    clearHashBefore = true
                                                                )
                                                                if (eval != null && tokenAtLaunch == searchToken) {
                                                                    sharedEvalCache = sharedEvalCache + (fen to eval)
                                                                    val legalMove = MoveClassifier.resolveLegalBestMove(
                                                                        board = currentBoard,
                                                                        uci = eval.bestMoveUci
                                                                    )
                                                                    if (legalMove != null &&
                                                                        gameViewModel.displayedBoard.value.fen == fen &&
                                                                        gameViewModel.currentViewIndex.value == viewIdx
                                                                    ) {
                                                                        gameViewModel.setHintMove(legalMove)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    } finally {
                                                        if (tokenAtLaunch == searchToken) {
                                                            isEngineThinking = false
                                                        }
                                                    }
                                                }
                                                bestMoveJob.invokeOnCompletion { activeForegroundEngineRequests.decrementAndGet() }
                                                activeHintJob = bestMoveJob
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
                                        if (activeHintJob?.isActive == true) {
                                            cancelForegroundSearch()
                                        }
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
                                            if (activeHintJob?.isActive == true) {
                                                cancelForegroundSearch()
                                            }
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
                                        if (isEngineThinking || activeHintJob?.isActive == true) {
                                            cancelForegroundSearch()
                                        }
                                        gameViewModel.undoMove()
                                    },
                                    onResignConfirmed = {
                                        playMoveFeedback()
                                        if (gameViewModel.isPlayPositionSession.value) {
                                            cancelForegroundSearch()
                                            gameViewModel.timerManager.stop()
                                            gameViewModel.clearPreMove()
                                            if (!gameViewModel.returnToReplayViewer()) {
                                                navController.popBackStack()
                                            }
                                        } else when (gameViewModel.gameMode.value) {
                                            GameMode.NEARBY_TWO_PLAYER, GameMode.ONLINE_TWO_PLAYER -> {
                                                sendRemoteMessage(NearbyMessage.Resign)
                                                gameViewModel.resignNearbyGame()
                                            }
                                            GameMode.ONE_PLAYER, GameMode.TWO_PLAYER -> {
                                                cancelForegroundSearch()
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
                                        cancelForegroundSearch()
                                        clearSessionAnalysis()
                                        gameViewModel.resetGame()
                                        playGameStartSound()
                                        triggerEngineMoveIfNeeded()
                                    },
                                    onSwapSidesAndMove = {
                                        playMoveFeedback()
                                        cancelForegroundSearch()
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
                                        val viewIdx = gameViewModel.currentViewIndex.value
                                        val moveHistorySnapshot = gameViewModel.moveHistory.value
                                        val isViewingLatest = viewIdx == moveHistorySnapshot.size
                                        val currentBoard = gameViewModel.displayedBoard.value.clone()
                                        val remoteHintAllowed = !gameViewModel.gameMode.value.isRemoteMultiplayer ||
                                            (!gameViewModel.peerDisconnected.value &&
                                                (!isViewingLatest || gameViewModel.board.value.sideToMove == gameViewModel.playerSide.value))
                                        if (!gameViewModel.isGameOver.value &&
                                            remoteHintAllowed &&
                                            !currentBoard.isMated &&
                                            !currentBoard.isStaleMate &&
                                            !currentBoard.isDraw
                                        ) {
                                            playMoveFeedback()
                                            val hintFen = currentBoard.fen
                                            val allFens = gameViewModel.getAllFens()
                                            val startFenForHint = allFens.firstOrNull() ?: Constants.startStandardFENPosition
                                            val ucisUpToView = moveHistorySnapshot.take(viewIdx).map { NearbyProtocol.toUci(it) }
                                            val historyKey = "$startFenForHint|${ucisUpToView.joinToString(" ")}"
                                            val isPlayPosition = gameViewModel.isPlayPositionSession.value

                                            val cachedMove = if (isPlayPosition) {
                                                MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = activeCompletedAnalysis?.evalByPly?.getOrNull(viewIdx)?.bestMoveUci
                                                ) ?: MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = sharedEvalCache[hintFen]?.bestMoveUci
                                                ) ?: MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = liveHintCache[historyKey]
                                                )
                                            } else {
                                                MoveClassifier.resolveLegalBestMove(
                                                    board = currentBoard,
                                                    uci = liveHintCache[historyKey]
                                                )
                                            }

                                            if (cachedMove != null) {
                                                gameViewModel.setHintMove(cachedMove)
                                            } else {
                                                activeHintJob?.cancel()
                                                activeForegroundEngineRequests.incrementAndGet()
                                                val tokenAtLaunch = ++searchToken
                                                stockfishEngine.stop()
                                                isEngineThinking = true
                                                val hintJob = scope.launch {
                                                    try {
                                                        val started = stockfishEngine.start()
                                                        if (started) {
                                                            val resolvedBestUci = if (isPlayPosition) {
                                                                // In Play Position mode (live move badges), share the exact
                                                                // deterministic MultiPV=2 viewer config and cache so playing
                                                                // the Hint always agrees with the resulting move badge.
                                                                val eval = stockfishEngine.evaluatePosition(
                                                                    fen = hintFen,
                                                                    startFen = startFenForHint,
                                                                    uciMovesUpToPosition = ucisUpToView,
                                                                    maxDepth = 16,
                                                                    maxNodes = 350_000L,
                                                                    hashMB = 32,
                                                                    clearHashBefore = true
                                                                )
                                                                if (eval != null && tokenAtLaunch == searchToken) {
                                                                    sharedEvalCache = sharedEvalCache + (hintFen to eval)
                                                                    eval.bestMoveUci
                                                                } else {
                                                                    null
                                                                }
                                                            } else {
                                                                // In live gameplay, run multi-core MultiPV=1 Depth 20 / 3M nodes
                                                                // on the primary engine's existing hash table (~0.2-0.4s, zero
                                                                // thread/hash thrashing against 1P Engine moves).
                                                                stockfishEngine.getLiveHint(
                                                                    startFen = startFenForHint,
                                                                    uciMovesUpToPosition = ucisUpToView,
                                                                    maxDepth = 20,
                                                                    maxNodes = 3_000_000L
                                                                )
                                                            }
                                                            if (resolvedBestUci != null && tokenAtLaunch == searchToken) {
                                                                val legalMove = MoveClassifier.resolveLegalBestMove(
                                                                    board = currentBoard,
                                                                    uci = resolvedBestUci
                                                                )
                                                                if (legalMove != null) {
                                                                    liveHintCache = liveHintCache + (historyKey to resolvedBestUci)
                                                                    if (gameViewModel.displayedBoard.value.fen == hintFen &&
                                                                        gameViewModel.currentViewIndex.value == viewIdx
                                                                    ) {
                                                                        gameViewModel.setHintMove(legalMove)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    } finally {
                                                        if (tokenAtLaunch == searchToken) {
                                                            isEngineThinking = false
                                                        }
                                                    }
                                                }
                                                hintJob.invokeOnCompletion { activeForegroundEngineRequests.decrementAndGet() }
                                                activeHintJob = hintJob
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
                                    errorMessage = analysisError,
                                    canDeleteSavedAnalysis = canDeleteSavedAnalysis,
                                    onRetryAnalysis = {
                                        val req = pendingAnalysisRequest ?: return@GameAnalysisScreen
                                        startGameAnalysis(req)
                                    },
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
