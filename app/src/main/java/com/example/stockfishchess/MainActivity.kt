package com.example.stockfishchess

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.stockfishchess.engine.EngineUpdater
import com.example.stockfishchess.engine.StockfishEngine
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.GameViewModel
import com.example.stockfishchess.ui.screens.CustomSetupScreen
import com.example.stockfishchess.ui.screens.GameScreen
import com.example.stockfishchess.ui.screens.GameSetupScreen
import com.example.stockfishchess.ui.screens.MainMenuScreen
import com.example.stockfishchess.ui.screens.SettingsScreen
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.example.stockfishchess.ui.theme.StockfishChessTheme
import com.example.stockfishchess.utils.SettingsManager
import com.example.stockfishchess.utils.ThemeMode
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val gameViewModel: GameViewModel by viewModels()
    private lateinit var stockfishEngine: StockfishEngine
    private lateinit var engineUpdater: EngineUpdater
    private lateinit var settingsManager: SettingsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        stockfishEngine = StockfishEngine(this)
        engineUpdater = EngineUpdater(this)
        settingsManager = SettingsManager(this)

        setContent {
            val hapticsEnabled by settingsManager.hapticsEnabledFlow.collectAsState(initial = true)
            val showCpuUsage by settingsManager.showCpuUsageFlow.collectAsState(initial = true)
            val themeMode by settingsManager.themeModeFlow.collectAsState(initial = ThemeMode.SYSTEM)
            val boardStyle by settingsManager.boardStyleFlow.collectAsState(initial = com.example.stockfishchess.utils.BoardStyle.GREEN)

            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            SideEffect {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            StockfishChessTheme(darkTheme = isDarkTheme) {
                val colors = LocalAppColors.current
                val navController = rememberNavController()
                val scope = rememberCoroutineScope()
                val haptic = LocalHapticFeedback.current

                var isEngineThinking by remember { mutableStateOf(false) }
                var searchToken by rememberSaveable { mutableIntStateOf(0) }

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

                fun playBoardMoveHaptic() {
                    val currentBoard = gameViewModel.board.value
                    val isCheck = currentBoard.getKingSquare(currentBoard.sideToMove) != Square.NONE &&
                        currentBoard.isKingAttacked
                    if (isCheck) {
                        playCheckFeedback()
                    } else {
                        playMoveFeedback()
                    }
                }

                fun triggerEngineMoveIfNeeded() {
                    if (gameViewModel.gameMode.value != GameMode.ONE_PLAYER || gameViewModel.isGameOver.value) {
                        return
                    }
                    val currentBoard = gameViewModel.board.value
                    if (currentBoard.sideToMove != gameViewModel.playerSide.value &&
                        gameViewModel.currentViewIndex.value == gameViewModel.moveHistory.value.size
                    ) {
                        val tokenAtLaunch = searchToken
                        scope.launch {
                            isEngineThinking = true
                            try {
                                val started = stockfishEngine.start()
                                if (started) {
                                    val startCalcTime = System.currentTimeMillis()
                                    val bestMoveStr = stockfishEngine.getBestMove(
                                        fen = currentBoard.fen,
                                        elo = gameViewModel.engineElo.value,
                                        whiteTimeMs = gameViewModel.timerManager.whiteTimeMs.value,
                                        blackTimeMs = gameViewModel.timerManager.blackTimeMs.value,
                                        isUnlimited = gameViewModel.timerManager.isUnlimited.value,
                                        maxThinkTimeMs = gameViewModel.engineMaxThinkTimeMs.value
                                    )
                                    val elapsed = System.currentTimeMillis() - startCalcTime
                                    val targetDelay = (1..3).random() * 1000L
                                    
                                    // Ensure the move always takes at least targetDelay.
                                    // If calculation took longer, we don't delay, so the time can go above but never below.
                                    if (elapsed < targetDelay) {
                                        kotlinx.coroutines.delay(targetDelay - elapsed)
                                    }

                                    if (bestMoveStr != null &&
                                        bestMoveStr.length >= 4 &&
                                        tokenAtLaunch == searchToken &&
                                        navController.currentDestination?.route == "game"
                                    ) {
                                        val move = parseUciMove(bestMoveStr, currentBoard.sideToMove)
                                        if (gameViewModel.makeMove(move)) {
                                            playBoardMoveHaptic()
                                        }
                                    }
                                }
                            } finally {
                                if (tokenAtLaunch == searchToken) {
                                    isEngineThinking = false
                                }
                            }
                        }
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
                            modifier = Modifier.padding(innerPadding)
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
                                    onCustomSetupClick = {
                                        playMoveFeedback()
                                        navController.navigate("custom_setup")
                                    },
                                    onSettingsClick = {
                                        playMoveFeedback()
                                        navController.navigate("settings")
                                    }
                                )
                            }

                            composable("game_setup/{mode}") { backStackEntry ->
                                val modeStr = backStackEntry.arguments?.getString("mode")
                                val is1PMode = modeStr == "1p"

                                GameSetupScreen(
                                    is1PMode = is1PMode,
                                    onFeedback = { playMoveFeedback() },
                                    onStartGame = { timeMinutes, playerColor, elo, pieceOrientation, allowHints, maxThinkTimeSeconds ->
                                        playMoveFeedback()
                                        val mode = if (is1PMode) GameMode.ONE_PLAYER else GameMode.TWO_PLAYER
                                        gameViewModel.startGame(
                                            mode = mode,
                                            timeMinutes = timeMinutes,
                                            playerColor = playerColor,
                                            elo = elo,
                                            pieceOrientation = pieceOrientation,
                                            allowHints = if (is1PMode) true else allowHints,
                                            engineMaxThinkTimeSeconds = maxThinkTimeSeconds
                                        )
                                        navController.navigate("game")
                                        if (is1PMode) {
                                            triggerEngineMoveIfNeeded()
                                        }
                                    }
                                )
                            }

                            composable("custom_setup") {
                                CustomSetupScreen(
                                    onFeedback = { playMoveFeedback() },
                                    onStartGame = { fen, playerColor, elo ->
                                        playMoveFeedback()
                                        gameViewModel.startGame(
                                            mode = GameMode.ONE_PLAYER,
                                            timeMinutes = 0,
                                            playerColor = playerColor,
                                            customFen = fen,
                                            elo = elo
                                        )
                                        navController.navigate("game")
                                        triggerEngineMoveIfNeeded()
                                    }
                                )
                            }

                            composable("game") {
                                GameScreen(
                                    viewModel = gameViewModel,
                                    isEngineThinking = isEngineThinking,
                                    showCpuUsage = showCpuUsage,
                                    boardStyle = boardStyle,
                                    onBackToMenu = {
                                        playMoveFeedback()
                                        searchToken++
                                        stockfishEngine.stop()
                                        gameViewModel.timerManager.stop()
                                        isEngineThinking = false
                                        navController.popBackStack("main_menu", false)
                                    },
                                    onMoveMade = {
                                        playBoardMoveHaptic()
                                        triggerEngineMoveIfNeeded()
                                    },
                                    onNavigationOrUndo = {
                                        playMoveFeedback()
                                    },
                                    onResignConfirmed = {
                                        searchToken++
                                        stockfishEngine.stop()
                                        isEngineThinking = false
                                        gameViewModel.resetGame()
                                        playMoveFeedback()
                                        triggerEngineMoveIfNeeded()
                                    },
                                    onHintRequested = {
                                        playMoveFeedback()
                                        scope.launch {
                                            isEngineThinking = true
                                            val started = stockfishEngine.start()
                                            if (started) {
                                                val bestMoveStr = stockfishEngine.getBestMove(
                                                    fen = gameViewModel.board.value.fen,
                                                    elo = 3650,
                                                    isUnlimited = true,
                                                    maxThinkTimeMs = 1000L
                                                )
                                                if (bestMoveStr != null && bestMoveStr.length >= 4) {
                                                    val move = parseUciMove(bestMoveStr, gameViewModel.board.value.sideToMove)
                                                    gameViewModel.setHintMove(move)
                                                }
                                            }
                                            isEngineThinking = false
                                        }
                                    }
                                )
                            }

                            composable("settings") {
                                SettingsScreen(
                                    hapticsEnabled = hapticsEnabled,
                                    showCpuUsage = showCpuUsage,
                                    themeMode = themeMode,
                                    boardStyle = boardStyle,
                                    onSaveSettings = { newHaptics, newCpu, newTheme, newBoard ->
                                        playMoveFeedback()
                                        scope.launch {
                                            settingsManager.setHapticsEnabled(newHaptics)
                                            settingsManager.setShowCpuUsage(newCpu)
                                            settingsManager.setThemeMode(newTheme)
                                            settingsManager.setBoardStyle(newBoard)
                                        }
                                    },
                                    onBack = {
                                        playMoveFeedback()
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

    private fun parseUciMove(uci: String, side: Side): Move {
        val fromSq = Square.valueOf(uci.substring(0, 2).uppercase())
        val toSq = Square.valueOf(uci.substring(2, 4).uppercase())
        if (uci.length > 4) {
            val promo = when (uci[4].lowercaseChar()) {
                'q' -> if (side == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
                'r' -> if (side == Side.WHITE) Piece.WHITE_ROOK else Piece.BLACK_ROOK
                'b' -> if (side == Side.WHITE) Piece.WHITE_BISHOP else Piece.BLACK_BISHOP
                'n' -> if (side == Side.WHITE) Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
                else -> Piece.NONE
            }
            if (promo != Piece.NONE) {
                return Move(fromSq, toSq, promo)
            }
        }
        return Move(fromSq, toSq)
    }

    override fun onDestroy() {
        super.onDestroy()
        stockfishEngine.destroy()
    }
}
