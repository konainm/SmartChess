package com.example.stockfishchess.ui.screens

import android.os.Process
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.engine.LiveMultiPvSnapshot
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.EngineStrength
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.GameViewModel
import com.example.stockfishchess.game.MaterialTracker
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.game.MoveRecord
import com.example.stockfishchess.game.OpeningBook
import com.example.stockfishchess.game.PgnFormatter
import com.example.stockfishchess.game.PreMoveHelper
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.components.ChessBoard
import com.example.stockfishchess.ui.components.EngineStrengthSlider
import com.example.stockfishchess.ui.components.ExpandPanelIconButton
import com.example.stockfishchess.ui.components.ForcedMoveBadge
import com.example.stockfishchess.ui.components.MoveClassificationBadge
import com.example.stockfishchess.ui.components.PieceView
import com.example.stockfishchess.ui.components.ReviewBottomCard
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Rank
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val MoreVertIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MoreVert",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 8f)
            curveTo(13.1f, 8f, 14f, 7.1f, 14f, 6f)
            curveTo(14f, 4.9f, 13.1f, 4f, 12f, 4f)
            curveTo(10.9f, 4f, 10f, 4.9f, 10f, 6f)
            curveTo(10f, 7.1f, 10.9f, 8f, 12f, 8f)
            close()
            moveTo(12f, 10f)
            curveTo(10.9f, 10f, 10f, 10.9f, 10f, 12f)
            curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f)
            curveTo(13.1f, 14f, 14f, 13.1f, 14f, 12f)
            curveTo(14f, 10.9f, 13.1f, 10f, 12f, 10f)
            close()
            moveTo(12f, 16f)
            curveTo(10.9f, 16f, 10f, 16.9f, 10f, 18f)
            curveTo(10f, 19.1f, 10.9f, 20f, 12f, 20f)
            curveTo(13.1f, 20f, 14f, 19.1f, 14f, 18f)
            curveTo(14f, 16.9f, 13.1f, 16f, 12f, 16f)
            close()
        }
    }.build()
}

private val SaveMenuIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SaveMenu",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(17f, 3f)
            horizontalLineTo(5f)
            curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineTo(19f)
            curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f)
            horizontalLineTo(19f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
            verticalLineTo(7f)
            lineTo(17f, 3f)
            close()
            moveTo(12f, 19f)
            curveTo(10.34f, 19f, 9f, 17.66f, 9f, 16f)
            curveTo(9f, 14.34f, 10.34f, 13f, 12f, 13f)
            curveTo(13.66f, 13f, 15f, 14.34f, 15f, 16f)
            curveTo(15f, 17.66f, 13.66f, 19f, 12f, 19f)
            close()
            moveTo(15f, 9f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineTo(15f)
            verticalLineTo(9f)
            close()
        }
    }.build()
}

private val ExportShareMenuIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ExportShareMenu",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(18f, 16.08f)
            curveTo(17.24f, 16.08f, 16.56f, 16.38f, 16.04f, 16.85f)
            lineTo(8.91f, 12.7f)
            curveTo(8.96f, 12.47f, 9f, 12.24f, 9f, 12f)
            curveTo(9f, 11.76f, 8.96f, 11.53f, 8.91f, 11.3f)
            lineTo(15.96f, 7.19f)
            curveTo(16.5f, 7.69f, 17.21f, 8f, 18f, 8f)
            curveTo(19.66f, 8f, 21f, 6.66f, 21f, 5f)
            curveTo(21f, 3.34f, 19.66f, 2f, 18f, 2f)
            curveTo(16.34f, 2f, 15f, 3.34f, 15f, 5f)
            curveTo(15f, 5.24f, 15.04f, 5.47f, 15.09f, 5.7f)
            lineTo(8.04f, 9.81f)
            curveTo(7.5f, 9.31f, 6.79f, 9f, 6f, 9f)
            curveTo(4.34f, 9f, 3f, 10.34f, 3f, 12f)
            curveTo(3f, 13.66f, 4.34f, 15f, 6f, 15f)
            curveTo(6.79f, 15f, 7.5f, 14.69f, 8.04f, 14.19f)
            lineTo(15.16f, 18.35f)
            curveTo(15.11f, 18.56f, 15.08f, 18.78f, 15.08f, 19f)
            curveTo(15.08f, 20.61f, 16.39f, 21.92f, 18f, 21.92f)
            curveTo(19.61f, 21.92f, 20.92f, 20.61f, 20.92f, 19f)
            curveTo(20.92f, 17.39f, 19.61f, 16.08f, 18f, 16.08f)
            close()
        }
    }.build()
}

@Composable
fun GameScreen(
    viewModel: GameViewModel,
    isEngineThinking: Boolean = false,
    replayEvaluation: EngineEvaluation? = null,
    isEvaluatingReplay: Boolean = false,
    moveClassifications: Map<Int, MoveClassification> = emptyMap(),
    forcedPlies: Set<Int> = emptySet(),
    variationClassifications: Map<Int, MoveClassification> = emptyMap(),
    variationForcedCursors: Set<Int> = emptySet(),
    hasCompletedAnalysis: Boolean = false,
    liveMultiPvSnapshot: LiveMultiPvSnapshot? = null,
    isStreamingMultiPv: Boolean = false,
    isEngineLinesTabActive: Boolean = false,
    onEngineLinesTabChange: (Boolean) -> Unit = {},
    onVariationMoveMade: (MoveRecord) -> Unit = {},
    onVariationNavigated: (targetCursor: Int, previousCursor: Int, record: MoveRecord?) -> Unit = { _, _, _ -> },
    showCpuUsage: Boolean = true,
    preMoveEnabled: Boolean = false,
    boardStyle: com.example.stockfishchess.utils.BoardStyle = com.example.stockfishchess.utils.BoardStyle.GREEN,
    onBackToMenu: () -> Unit,
    onMoveMade: () -> Unit,
    onNavigationOrUndo: () -> Unit = {},
    onMoveNavigated: (targetIndex: Int, previousIndex: Int) -> Unit = { _, _ -> },
    onBlockedPastMoveTap: () -> Unit = {},
    onUndoMove: () -> Unit = {},
    onResignConfirmed: () -> Unit = {},
    onResumePassAndPlay: () -> Unit = {},
    onNewGame: () -> Unit = {},
    onResumeFromReplay: () -> Unit = {},
    onPlayPositionFromReplay: (mode: GameMode, playerColor: Side, elo: Int) -> Unit = { _, _, _ -> },
    onShowReplayBestMove: () -> Unit = {},
    onAnalyzeGame: () -> Unit = {},
    onBackToAnalysis: () -> Unit = {},
    onSwapSidesAndMove: () -> Unit = {},
    onSaveGame: (title: String) -> Unit = {},
    onExportPgn: () -> Unit = {},
    onHintRequested: () -> Unit = {},
    onOfferDraw: () -> Unit = {},
    onAcceptDraw: () -> Unit = {},
    onDeclineDraw: () -> Unit = {},
    onRequestRematch: () -> Unit = {},
    onAcceptRematch: () -> Unit = {},
    onDeclineRematch: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    val isGameOver by viewModel.isGameOver.collectAsState()
    val isPassAndPlayResigned by viewModel.isPassAndPlayResigned.collectAsState()
    val gameOverMessage by viewModel.gameOverMessage.collectAsState()
    val gameEndStampConsumed by viewModel.gameEndStampConsumed.collectAsState()
    val gameMode by viewModel.gameMode.collectAsState()
    val playerSide by viewModel.playerSide.collectAsState()

    val liveBoard by viewModel.board.collectAsState()
    val displayedBoard by viewModel.displayedBoard.collectAsState()
    val displayedBoardFen by viewModel.displayedBoardFen.collectAsState()
    val moveHistory by viewModel.moveHistory.collectAsState()
    val moveRecords by viewModel.moveRecords.collectAsState()
    val currentViewIndex by viewModel.currentViewIndex.collectAsState()
    val pieceOrientationIn2P by viewModel.pieceOrientationIn2P.collectAsState()
    val hintMove by viewModel.hintMove.collectAsState()
    val queuedPreMove by viewModel.queuedPreMove.collectAsState()
    val allowHints by viewModel.allowHints.collectAsState()

    val localPlayerName by viewModel.localPlayerName.collectAsState()
    val opponentName by viewModel.opponentName.collectAsState()
    val peerDisconnected by viewModel.peerDisconnected.collectAsState()
    val pendingDrawOfferFromOpponent by viewModel.pendingDrawOfferFromOpponent.collectAsState()
    val drawOfferSent by viewModel.drawOfferSent.collectAsState()
    val pendingRematchFromOpponent by viewModel.pendingRematchFromOpponent.collectAsState()
    val rematchRequested by viewModel.rematchRequested.collectAsState()
    val nearbyNotice by viewModel.nearbyNotice.collectAsState()
    val disconnectAlertReason by viewModel.disconnectAlertReason.collectAsState()
    val isReplayMode by viewModel.isReplayMode.collectAsState()
    val variationState by viewModel.variationState.collectAsState()
    val isExploringVariation = isReplayMode && variationState != null
    val isPlayPositionSession by viewModel.isPlayPositionSession.collectAsState()
    val showLiveAnalysis = isReplayMode || isPlayPositionSession
    val canResumeFromReplay by viewModel.canResumeFromReplay.collectAsState()
    val replayWhiteLabel by viewModel.replayWhiteLabel.collectAsState()
    val replayBlackLabel by viewModel.replayBlackLabel.collectAsState()

    val isNearbyMode = gameMode.isRemoteMultiplayer

    var selectedSquare by rememberSaveable { mutableStateOf<Square?>(null) }
    var pendingPromotion by remember { mutableStateOf<PendingPromotion?>(null) }
    var showExitConfirmationDialog by rememberSaveable { mutableStateOf(false) }
    var showResignConfirmationDialog by rememberSaveable { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    var saveTitleInput by rememberSaveable { mutableStateOf("") }
    var showPlayPositionDialog by rememberSaveable { mutableStateOf(false) }
    var showMoveHistoryDialog by rememberSaveable { mutableStateOf(false) }
    var playPositionMode by rememberSaveable { mutableStateOf(GameMode.ONE_PLAYER) }
    var playPositionColor by rememberSaveable { mutableStateOf(Side.WHITE) }
    var playPositionElo by rememberSaveable { mutableIntStateOf(EngineStrength.MAX_ELO) }
    val coroutineScope = rememberCoroutineScope()

    // Initialize board orientation on entering screen/mode and on Nearby rematch color swap,
    // while intentionally NOT auto-flipping on Swap Sides in 1P vs Engine mode.
    val initialFlipped = (gameMode == GameMode.ONE_PLAYER || isNearbyMode) && playerSide == Side.BLACK
    var isFlipped by rememberSaveable(gameMode, isReplayMode, if (isNearbyMode) playerSide else null) {
        mutableStateOf(initialFlipped)
    }

    val isCheckmate = isGameOver && gameOverMessage.startsWith("Checkmate")
    val isStalemate = isGameOver && gameOverMessage.startsWith("Stalemate")
    val isDraw = isGameOver && (isStalemate || gameOverMessage.startsWith("Draw", ignoreCase = true))
    val isTimeout = isGameOver && gameOverMessage.startsWith("Time Out", ignoreCase = true)
    val isOpponentResignedWin = isNearbyMode && isGameOver && gameOverMessage.contains("resigned. You win!")

    fun resolveWinnerSubtitle(whiteWon: Boolean, localWon: Boolean): String {
        val fallbackSideWinner = if (whiteWon) "White Wins" else "Black Wins"
        return when (gameMode) {
            GameMode.ONE_PLAYER -> if (localWon) "Player Wins" else "Engine Wins"
            GameMode.TWO_PLAYER -> fallbackSideWinner
            GameMode.NEARBY_TWO_PLAYER, GameMode.ONLINE_TWO_PLAYER -> {
                if (localWon) {
                    val named = localPlayerName.trim()
                        .takeIf { it.isNotBlank() && !it.equals("You", ignoreCase = true) }
                    if (named != null) "$named Wins" else fallbackSideWinner
                } else {
                    val named = opponentName.trim()
                        .takeIf { it.isNotBlank() && !it.equals("Opponent", ignoreCase = true) }
                    if (named != null) "$named Wins" else fallbackSideWinner
                }
            }
        }
    }

    val gameEndStampSpec: GameEndStampSpec? = when {
        isReplayMode || !isGameOver || gameEndStampConsumed -> null
        isCheckmate -> {
            val whiteWon = gameOverMessage.contains("White wins", ignoreCase = true)
            val localWon = when (gameMode) {
                GameMode.TWO_PLAYER -> true
                GameMode.ONE_PLAYER, GameMode.NEARBY_TWO_PLAYER, GameMode.ONLINE_TWO_PLAYER ->
                    (playerSide == Side.WHITE && whiteWon) || (playerSide == Side.BLACK && !whiteWon)
            }
            val tone = if (gameMode == GameMode.TWO_PLAYER || localWon) {
                GameEndStampTone.WIN
            } else {
                GameEndStampTone.DEFEAT
            }
            GameEndStampSpec(
                title = "CHECKMATE",
                subtitle = resolveWinnerSubtitle(whiteWon = whiteWon, localWon = localWon),
                tone = tone,
                enableImpactPulse = true
            )
        }
        isTimeout -> {
            val whiteWon = gameOverMessage.contains("White wins", ignoreCase = true)
            val localWon = when (gameMode) {
                GameMode.TWO_PLAYER -> true
                GameMode.ONE_PLAYER, GameMode.NEARBY_TWO_PLAYER, GameMode.ONLINE_TWO_PLAYER ->
                    (playerSide == Side.WHITE && whiteWon) || (playerSide == Side.BLACK && !whiteWon)
            }
            val title = when (gameMode) {
                GameMode.ONE_PLAYER -> if (localWon) "ENGINE TIMED OUT" else "YOUR TIME'S UP"
                GameMode.TWO_PLAYER -> if (whiteWon) "BLACK TIMED OUT" else "WHITE TIMED OUT"
                GameMode.NEARBY_TWO_PLAYER, GameMode.ONLINE_TWO_PLAYER ->
                    if (localWon) "OPPONENT TIMED OUT" else "YOUR TIME'S UP"
            }
            val tone = if (gameMode == GameMode.TWO_PLAYER || localWon) {
                GameEndStampTone.WIN
            } else {
                GameEndStampTone.DEFEAT
            }
            GameEndStampSpec(
                title = title,
                subtitle = resolveWinnerSubtitle(whiteWon = whiteWon, localWon = localWon),
                tone = tone,
                enableImpactPulse = true
            )
        }
        isOpponentResignedWin -> {
            val whiteWon = playerSide == Side.WHITE
            GameEndStampSpec(
                title = "OPPONENT RESIGNED",
                subtitle = resolveWinnerSubtitle(whiteWon = whiteWon, localWon = true),
                tone = GameEndStampTone.WIN,
                enableImpactPulse = false
            )
        }
        isDraw -> {
            val subtitle = when {
                isStalemate -> "Stalemate"
                gameOverMessage.contains("agreed", ignoreCase = true) -> "By Agreement"
                gameOverMessage.contains("Insufficient", ignoreCase = true) -> "Insufficient Material"
                gameOverMessage.contains("repetition", ignoreCase = true) -> "Threefold Repetition"
                gameOverMessage.contains("50-move", ignoreCase = true) -> "50-Move Rule"
                else -> "Game Drawn"
            }
            GameEndStampSpec(
                title = "DRAW",
                subtitle = subtitle,
                tone = GameEndStampTone.DRAW,
                enableImpactPulse = false
            )
        }
        else -> null
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(isTimeout, isReplayMode, gameEndStampConsumed) {
        if (isTimeout && !isReplayMode && !gameEndStampConsumed) {
            onNavigationOrUndo()
        }
    }

    LaunchedEffect(nearbyNotice) {
        val notice = nearbyNotice
        if (notice != null) {
            snackbarHostState.showSnackbar(
                message = notice,
                duration = SnackbarDuration.Short
            )
            viewModel.clearNearbyNotice()
        }
    }

    val handleBackClick: () -> Unit = {
        onNavigationOrUndo()
        if (isGameOver || isReplayMode || isPlayPositionSession) {
            onBackToMenu()
        } else {
            showExitConfirmationDialog = true
        }
    }

    val handleSwapSides: () -> Unit = {
        showOverflowMenu = false
        selectedSquare = null
        val newSideName = if (playerSide == Side.WHITE) "Black" else "White"
        onSwapSidesAndMove()
        coroutineScope.launch {
            snackbarHostState.showSnackbar(
                message = "Swapped Sides: You play as $newSideName now.",
                duration = SnackbarDuration.Short
            )
        }
    }

    BackHandler(enabled = true) {
        if (isGameOver || isReplayMode || isPlayPositionSession) {
            onBackToMenu()
        } else {
            showExitConfirmationDialog = true
        }
    }

    val engineElo by viewModel.engineElo.collectAsState()
    val engineTitle = "Engine (${EngineStrength.formatCompactLabel(engineElo)})"
    val hasImportedPlayPositionLabels = isPlayPositionSession &&
        replayWhiteLabel != null &&
        replayBlackLabel != null
    val blackLabel = when {
        (isReplayMode || hasImportedPlayPositionLabels) && replayBlackLabel != null -> replayBlackLabel!!
        gameMode == GameMode.ONE_PLAYER && playerSide == Side.WHITE -> engineTitle
        isNearbyMode && playerSide == Side.BLACK -> "$localPlayerName (Black)"
        isNearbyMode -> "$opponentName (Black)"
        else -> "Black"
    }
    val whiteLabel = when {
        (isReplayMode || hasImportedPlayPositionLabels) && replayWhiteLabel != null -> replayWhiteLabel!!
        gameMode == GameMode.ONE_PLAYER && playerSide == Side.BLACK -> engineTitle
        isNearbyMode && playerSide == Side.WHITE -> "$localPlayerName (White)"
        isNearbyMode -> "$opponentName (White)"
        else -> "White"
    }
    val blackRoleSuffix = if (hasImportedPlayPositionLabels) {
        if (gameMode == GameMode.ONE_PLAYER && playerSide == Side.WHITE) "Engine (Black)" else "Player (Black)"
    } else {
        null
    }
    val whiteRoleSuffix = if (hasImportedPlayPositionLabels) {
        if (gameMode == GameMode.ONE_PLAYER && playerSide == Side.BLACK) "Engine (White)" else "Player (White)"
    } else {
        null
    }
    val isViewingPastMove = !isReplayMode && !isGameOver && currentViewIndex < moveHistory.size

    LaunchedEffect(isViewingPastMove) {
        if (!isViewingPastMove &&
            snackbarHostState.currentSnackbarData?.visuals?.actionLabel == "Latest"
        ) {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    val isPlayersTurn = when {
        isReplayMode || isGameOver || isViewingPastMove -> false
        gameMode == GameMode.ONE_PLAYER -> liveBoard.sideToMove == playerSide
        gameMode.isRemoteMultiplayer -> liveBoard.sideToMove == playerSide && !peerDisconnected
        else -> true
    }

    val materialState = remember(displayedBoardFen, moveRecords, currentViewIndex) {
        MaterialTracker.compute(displayedBoard, moveRecords, currentViewIndex)
    }

    val topTimeFlow = if (isFlipped) viewModel.timerManager.whiteTimeMs else viewModel.timerManager.blackTimeMs
    val finalOutcomes: Pair<PlayerOutcomeBadge, PlayerOutcomeBadge>? = remember(
        isReplayMode,
        moveHistory.size,
        liveBoard,
        isGameOver,
        gameOverMessage,
        playerSide
    ) {
        if (!isReplayMode || moveHistory.isEmpty()) {
            null
        } else {
            val resultTag = viewModel.getLastLoadedSavedGame()?.resultTag
            when {
                liveBoard.isMated -> {
                    if (liveBoard.sideToMove == Side.BLACK) {
                        PlayerOutcomeBadge.WON to PlayerOutcomeBadge.LOST
                    } else {
                        PlayerOutcomeBadge.LOST to PlayerOutcomeBadge.WON
                    }
                }
                liveBoard.isStaleMate || liveBoard.isDraw -> {
                    PlayerOutcomeBadge.DRAW to PlayerOutcomeBadge.DRAW
                }
                resultTag == "1-0" || gameOverMessage.contains("White wins", ignoreCase = true) -> {
                    PlayerOutcomeBadge.WON to PlayerOutcomeBadge.LOST
                }
                resultTag == "0-1" || gameOverMessage.contains("Black wins", ignoreCase = true) -> {
                    PlayerOutcomeBadge.LOST to PlayerOutcomeBadge.WON
                }
                resultTag == "1/2-1/2" ||
                    gameOverMessage.contains("Draw", ignoreCase = true) ||
                    gameOverMessage.contains("Stalemate", ignoreCase = true) -> {
                    PlayerOutcomeBadge.DRAW to PlayerOutcomeBadge.DRAW
                }
                gameOverMessage.contains("You win", ignoreCase = true) -> {
                    if (playerSide == Side.WHITE) {
                        PlayerOutcomeBadge.WON to PlayerOutcomeBadge.LOST
                    } else {
                        PlayerOutcomeBadge.LOST to PlayerOutcomeBadge.WON
                    }
                }
                else -> null
            }
        }
    }
    val whiteOutcome = finalOutcomes?.first
    val blackOutcome = finalOutcomes?.second

    val topLabel = if (isFlipped) whiteLabel else blackLabel
    val topRoleSuffix = if (isFlipped) whiteRoleSuffix else blackRoleSuffix
    val topActive = !isGameOver && liveBoard.sideToMove == (if (isFlipped) Side.WHITE else Side.BLACK)
    val topCapturedPieces = if (isFlipped) materialState.capturedByWhite else materialState.capturedByBlack
    val topMaterialAdvantage = if (isFlipped) materialState.whiteAdvantage else materialState.blackAdvantage
    val topOutcome = if (isFlipped) whiteOutcome else blackOutcome

    val bottomTimeFlow = if (isFlipped) viewModel.timerManager.blackTimeMs else viewModel.timerManager.whiteTimeMs
    val bottomLabel = if (isFlipped) blackLabel else whiteLabel
    val bottomRoleSuffix = if (isFlipped) blackRoleSuffix else whiteRoleSuffix
    val bottomActive = !isGameOver && liveBoard.sideToMove == (if (isFlipped) Side.BLACK else Side.WHITE)
    val bottomCapturedPieces = if (isFlipped) materialState.capturedByBlack else materialState.capturedByWhite
    val bottomMaterialAdvantage = if (isFlipped) materialState.blackAdvantage else materialState.whiteAdvantage
    val bottomOutcome = if (isFlipped) blackOutcome else whiteOutcome

    val listState = rememberLazyListState()
    val movePairs = remember(moveRecords) {
        moveRecords.chunked(2)
    }

    LaunchedEffect(movePairs.size, currentViewIndex) {
        if (movePairs.isNotEmpty()) {
            val targetRow = if (currentViewIndex <= 0) 0 else ((currentViewIndex - 1) / 2).coerceIn(0, movePairs.lastIndex)
            listState.animateScrollToItem(targetRow)
        }
    }

    val currentMoveClassification = when {
        !showLiveAnalysis -> null
        isExploringVariation -> variationState?.cursor?.takeIf { it > 0 }?.let { variationClassifications[it] }
        currentViewIndex > 0 -> moveClassifications[currentViewIndex]
        else -> null
    }
    val isCurrentMoveForced = when {
        !showLiveAnalysis -> false
        isExploringVariation -> variationState?.cursor?.let { it > 0 && it in variationForcedCursors } == true
        else -> currentViewIndex > 0 && currentViewIndex in forcedPlies
    }

    val currentOpeningName by produceState<String?>(
        initialValue = null,
        displayedBoardFen,
        currentViewIndex,
        moveHistory.size
    ) {
        val allFens = viewModel.getAllFens()
        value = withContext(Dispatchers.Default) {
            OpeningBook.latestOpeningName(allFens.firstOrNull(), allFens, currentViewIndex)
        }
    }

    val isDisplayedPositionTerminal = remember(displayedBoardFen) {
        displayedBoard.isMated || displayedBoard.isStaleMate || displayedBoard.isDraw
    }
    val terminalDisplayedStatus = remember(displayedBoardFen) {
        when {
            displayedBoard.isMated -> if (displayedBoard.sideToMove == Side.WHITE) {
                "Checkmate • Black wins"
            } else {
                "Checkmate • White wins"
            }
            displayedBoard.isStaleMate -> "Stalemate • Draw"
            displayedBoard.isDraw -> "Draw"
            else -> null
        }
    }
    val canExploreBoard = isReplayMode && !isDisplayedPositionTerminal

    val isDisplayedInCheck = remember(displayedBoardFen) {
        displayedBoard.getKingSquare(displayedBoard.sideToMove) != Square.NONE &&
            displayedBoard.isKingAttacked
    }
    val liveBoardFen = liveBoard.fen
    val isLiveInCheck = remember(liveBoardFen) {
        liveBoard.getKingSquare(liveBoard.sideToMove) != Square.NONE &&
            liveBoard.isKingAttacked
    }
    val initialGameFen = viewModel.getAllFens().firstOrNull()
    val viewedFullMove = PgnFormatter.fullMoveCount(currentViewIndex, initialGameFen)
    val totalFullMoves = PgnFormatter.fullMoveCount(moveHistory.size, initialGameFen)

    val isInCheck = if (isReplayMode) isDisplayedInCheck else isLiveInCheck
    val anchorFullMove = variationState?.let {
        PgnFormatter.fullMoveCount(it.anchorPly, initialGameFen)
    } ?: viewedFullMove
    val statusText = when {
        isExploringVariation -> {
            val lastSan = variationState?.lastRecord?.san.orEmpty()
            when {
                terminalDisplayedStatus != null -> "Exploring • $terminalDisplayedStatus"
                isDisplayedInCheck -> "Exploring • $lastSan • Check! (from Move $anchorFullMove)"
                else -> "Exploring • $lastSan (from Move $anchorFullMove)"
            }
        }
        isReplayMode && currentOpeningName != null -> "Move $viewedFullMove/$totalFullMoves • $currentOpeningName"
        isReplayMode -> "Move $viewedFullMove/$totalFullMoves"
        isCheckmate -> gameOverMessage
        isDraw -> gameOverMessage
        isTimeout -> gameOverMessage
        isPassAndPlayResigned -> gameOverMessage
        isNearbyMode && peerDisconnected -> gameOverMessage.ifBlank { "$opponentName disconnected" }
        isNearbyMode && isGameOver -> gameOverMessage
        isEngineThinking -> "Engine is thinking..."
        isViewingPastMove -> {
            val liveTurnPrefix = when {
                isNearbyMode && liveBoard.sideToMove == playerSide ->
                    if (isLiveInCheck) "Your turn • Check!" else "Your turn"
                isNearbyMode ->
                    if (isLiveInCheck) "$opponentName's turn • Check!" else "Waiting for $opponentName"
                gameMode == GameMode.ONE_PLAYER && liveBoard.sideToMove == playerSide ->
                    if (isLiveInCheck) "Your turn • Check!" else "Your turn"
                else -> {
                    val sideName = liveBoard.sideToMove.name.lowercase().replaceFirstChar { it.uppercase() }
                    if (isLiveInCheck) "$sideName to move • Check!" else "$sideName to move"
                }
            }
            "$liveTurnPrefix • Move $viewedFullMove/$totalFullMoves"
        }
        isNearbyMode && liveBoard.sideToMove == playerSide -> if (isLiveInCheck) "Your turn • Check!" else "Your turn"
        isNearbyMode -> if (isLiveInCheck) "$opponentName's turn • Check!" else "Waiting for $opponentName..."
        isLiveInCheck && !isGameOver -> {
            val sideName = liveBoard.sideToMove.name.lowercase().replaceFirstChar { it.uppercase() }
            "$sideName to move • Check!"
        }
        else -> {
            val sideName = liveBoard.sideToMove.name.lowercase().replaceFirstChar { it.uppercase() }
            "$sideName to move"
        }
    }

    val canPreMoveNow = preMoveEnabled &&
        !isReplayMode &&
        !isGameOver &&
        (gameMode == GameMode.ONE_PLAYER || (gameMode.isRemoteMultiplayer && !peerDisconnected)) &&
        currentViewIndex == moveHistory.size &&
        displayedBoard.sideToMove != playerSide

    LaunchedEffect(displayedBoardFen, isPlayersTurn, isGameOver, isReplayMode) {
        selectedSquare = null
        pendingPromotion = null
    }

    LaunchedEffect(preMoveEnabled) {
        if (!preMoveEnabled && queuedPreMove != null) {
            viewModel.clearPreMove()
        }
    }

    val canUndo = moveHistory.isNotEmpty() &&
        !(gameMode == GameMode.ONE_PLAYER && moveHistory.size == 1 && liveBoard.sideToMove == playerSide)

    val lastMove = if (isExploringVariation) {
        variationState?.lastMove
    } else if (currentViewIndex > 0) {
        moveHistory.getOrNull(currentViewIndex - 1)
    } else {
        null
    }
    val legalTargetSquares = remember(
        displayedBoardFen,
        selectedSquare,
        isPlayersTurn,
        isEngineThinking,
        canPreMoveNow,
        canExploreBoard,
        playerSide
    ) {
        when {
            selectedSquare == null -> emptySet()
            canExploreBoard -> viewModel.getLegalTargets(selectedSquare)
            isPlayersTurn && !isEngineThinking -> viewModel.getLegalTargets(selectedSquare)
            canPreMoveNow -> PreMoveHelper.getPreMoveTargets(displayedBoard, selectedSquare!!, playerSide)
            else -> emptySet()
        }
    }

    val handleReplayVariationMove: (Move) -> Unit = { move ->
        val wasOnMainLine = viewModel.variationState.value == null
        val prevIdx = viewModel.currentViewIndex.value
        val record = viewModel.playVariationMove(move)
        if (record != null) {
            onVariationMoveMade(record)
            if (viewModel.variationState.value != null) {
                onEngineLinesTabChange(true)
            } else if (wasOnMainLine && viewModel.currentViewIndex.value != prevIdx) {
                onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
            }
        }
    }

    val handlePlayPvFirstMove: (String) -> Unit = { uci ->
        val wasOnMainLine = viewModel.variationState.value == null
        val prevIdx = viewModel.currentViewIndex.value
        val record = viewModel.playVariationUciMove(uci)
        if (record != null) {
            selectedSquare = null
            onVariationMoveMade(record)
            if (viewModel.variationState.value != null) {
                onEngineLinesTabChange(true)
            } else if (wasOnMainLine && viewModel.currentViewIndex.value != prevIdx) {
                onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
            }
        }
    }

    val onPromotionPieceSelected: (Piece) -> Unit = { promoPiece ->
        val pending = pendingPromotion
        pendingPromotion = null
        if (pending != null) {
            val move = Move(pending.from, pending.to, promoPiece)
            if (isReplayMode) {
                handleReplayVariationMove(move)
            } else if (viewModel.makeMove(move)) {
                onMoveMade()
            }
        }
    }

    val onSquareClick: (Square) -> Unit = { square ->
        if (pendingPromotion != null) {
            // Wait for the user to select a promotion piece from the anchored popup
        } else if (queuedPreMove != null) {
            // Tapping anywhere on the board cancels the currently queued pre-move
            viewModel.clearPreMove()
            selectedSquare = null
            onNavigationOrUndo()
        } else if (canExploreBoard) {
            val clickedPiece = displayedBoard.getPiece(square)
            if (selectedSquare == null) {
                if (clickedPiece.name.startsWith(displayedBoard.sideToMove.name)) {
                    selectedSquare = square
                }
            } else if (selectedSquare == square) {
                selectedSquare = null
            } else if (clickedPiece.name.startsWith(displayedBoard.sideToMove.name)) {
                selectedSquare = square
            } else {
                val fromSq = selectedSquare!!
                val movingPiece = displayedBoard.getPiece(fromSq)
                val isPromotion = (movingPiece == Piece.WHITE_PAWN && square.rank == Rank.RANK_8) ||
                    (movingPiece == Piece.BLACK_PAWN && square.rank == Rank.RANK_1)
                if (isPromotion && square in legalTargetSquares) {
                    pendingPromotion = PendingPromotion(
                        from = fromSq,
                        to = square,
                        side = displayedBoard.sideToMove
                    )
                    onNavigationOrUndo()
                    selectedSquare = null
                } else {
                    handleReplayVariationMove(Move(fromSq, square))
                    selectedSquare = null
                }
            }
        } else if (isViewingPastMove) {
            selectedSquare = null
            onBlockedPastMoveTap()
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "Viewing an earlier move. Return to the latest move to play.",
                    actionLabel = "Latest",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    val prevIdx = viewModel.currentViewIndex.value
                    val latestIdx = viewModel.moveHistory.value.size
                    selectedSquare = null
                    viewModel.navigateToMove(latestIdx)
                    onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                }
            }
        } else if (isPlayersTurn && !isEngineThinking) {
            val clickedPiece = displayedBoard.getPiece(square)
            if (selectedSquare == null) {
                if (clickedPiece.name.startsWith(displayedBoard.sideToMove.name)) {
                    selectedSquare = square
                }
            } else if (selectedSquare == square) {
                selectedSquare = null
            } else if (clickedPiece.name.startsWith(displayedBoard.sideToMove.name)) {
                selectedSquare = square
            } else {
                val fromSq = selectedSquare!!
                val movingPiece = displayedBoard.getPiece(fromSq)
                val isPromotion = (movingPiece == Piece.WHITE_PAWN && square.rank == Rank.RANK_8) ||
                    (movingPiece == Piece.BLACK_PAWN && square.rank == Rank.RANK_1)
                if (isPromotion && square in legalTargetSquares) {
                    pendingPromotion = PendingPromotion(
                        from = fromSq,
                        to = square,
                        side = displayedBoard.sideToMove
                    )
                    onNavigationOrUndo()
                    selectedSquare = null
                } else {
                    val move = Move(fromSq, square)
                    if (viewModel.makeMove(move)) {
                        onMoveMade()
                    }
                    selectedSquare = null
                }
            }
        } else if (canPreMoveNow) {
            val clickedPiece = displayedBoard.getPiece(square)
            val isOwnPiece = clickedPiece != Piece.NONE && clickedPiece.pieceSide == playerSide
            if (selectedSquare == null) {
                if (isOwnPiece) {
                    selectedSquare = square
                }
            } else if (selectedSquare == square) {
                selectedSquare = null
            } else {
                val fromSq = selectedSquare!!
                val targets = PreMoveHelper.getPreMoveTargets(displayedBoard, fromSq, playerSide)
                if (square in targets) {
                    val preMove = PreMoveHelper.buildPreMove(displayedBoard, fromSq, square, playerSide)
                    if (viewModel.setPreMove(preMove)) {
                        onNavigationOrUndo()
                    }
                    selectedSquare = null
                } else if (isOwnPiece) {
                    selectedSquare = square
                } else {
                    selectedSquare = null
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
    ) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        val fontScale = LocalDensity.current.fontScale
        val isWideLayout = availableWidth > availableHeight && availableWidth >= 560.dp

        if (isWideLayout) {
            val needsFullScroll = availableHeight < 250.dp
            val boardSize = minOf(availableHeight - 24.dp, availableWidth * 0.50f).coerceAtLeast(200.dp)
            val rightPaneWidth = (availableWidth - boardSize - 48.dp).coerceAtLeast(200.dp)
            val useAdaptiveControls = fontScale >= 1.2f || rightPaneWidth < 340.dp
            val usePgnDialog = useAdaptiveControls || availableHeight < 440.dp
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (needsFullScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(boardSize)
                        .clip(RoundedCornerShape(12.dp))
                        .border(2.dp, colors.boardBorder, RoundedCornerShape(12.dp))
                ) {
                    ChessBoard(
                        board = displayedBoard,
                        boardFen = displayedBoardFen,
                        selectedSquare = selectedSquare,
                        lastMove = lastMove,
                        hintMove = hintMove,
                        preMove = if (canPreMoveNow) queuedPreMove else null,
                        isPreMoveSelection = canPreMoveNow && selectedSquare != null,
                        moveIndex = if (isExploringVariation) {
                            variationState!!.anchorPly + variationState!!.cursor
                        } else {
                            currentViewIndex
                        },
                        moveClassification = currentMoveClassification,
                        isForcedMove = isCurrentMoveForced,
                        legalTargetSquares = legalTargetSquares,
                        pieceOrientation = if (gameMode == GameMode.TWO_PLAYER) pieceOrientationIn2P else BoardPieceOrientation.FACE_WHITE,
                        isFlipped = isFlipped,
                        boardStyle = boardStyle,
                        onSquareClick = onSquareClick,
                        modifier = Modifier.fillMaxSize()
                    )
                    pendingPromotion?.let { pending ->
                        PawnPromotionColumnOverlay(
                            pending = pending,
                            boardSize = boardSize,
                            isFlipped = isFlipped,
                            pieceOrientation = if (gameMode == GameMode.TWO_PLAYER) pieceOrientationIn2P else BoardPieceOrientation.FACE_WHITE,
                            onSelectPiece = onPromotionPieceSelected
                        )
                    }
                }

                val canFitRightPaneWithoutScroll = !needsFullScroll && availableHeight >= 390.dp && !usePgnDialog
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            when {
                                needsFullScroll -> Modifier
                                canFitRightPaneWithoutScroll -> Modifier.fillMaxHeight()
                                else -> Modifier
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppBackButtonRow(
                        onBack = handleBackClick,
                        trailingContent = {
                            GameOverflowMenu(
                                expanded = showOverflowMenu,
                                showSaveOption = !isReplayMode,
                                onExpand = {
                                    onNavigationOrUndo()
                                    showOverflowMenu = true
                                },
                                onDismiss = { showOverflowMenu = false },
                                onSaveClick = {
                                    showOverflowMenu = false
                                    onNavigationOrUndo()
                                    saveTitleInput = viewModel.buildDefaultSaveTitle()
                                    showSaveDialog = true
                                },
                                onExportPgnClick = {
                                    showOverflowMenu = false
                                    onNavigationOrUndo()
                                    onExportPgn()
                                }
                            )
                        }
                    )

                    TimerView(
                        timeFlow = topTimeFlow,
                        label = topLabel,
                        roleSuffix = topRoleSuffix,
                        isActive = !isReplayMode && topActive,
                        showTimer = !showLiveAnalysis,
                        outcomeBadge = topOutcome,
                        capturedPieces = topCapturedPieces,
                        materialAdvantage = topMaterialAdvantage
                    )

                    if (gameMode == GameMode.ONE_PLAYER && showCpuUsage && !showLiveAnalysis) {
                        Spacer(modifier = Modifier.height(6.dp))
                        EngineCpuBar()
                    }

                    if (showLiveAnalysis) {
                        Spacer(modifier = Modifier.height(6.dp))
                        EngineEvaluationBar(
                            evaluation = replayEvaluation,
                            isEvaluating = isEvaluatingReplay
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TurnStatusText(
                        statusText = statusText,
                        isCheckmate = isCheckmate || isDraw || isTimeout || isOpponentResignedWin || isPassAndPlayResigned,
                        isInCheck = isInCheck && !isGameOver,
                        isEngineThinking = isEngineThinking
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    TimerView(
                        timeFlow = bottomTimeFlow,
                        label = bottomLabel,
                        roleSuffix = bottomRoleSuffix,
                        isActive = !isReplayMode && bottomActive,
                        showTimer = !showLiveAnalysis,
                        outcomeBadge = bottomOutcome,
                        capturedPieces = bottomCapturedPieces,
                        materialAdvantage = bottomMaterialAdvantage
                    )

                    if (!isReplayMode) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OpeningBookLabel(openingName = currentOpeningName)
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    GameControlRow(
                        currentViewIndex = if (isExploringVariation) variationState!!.cursor else currentViewIndex,
                        moveHistorySize = if (isExploringVariation) variationState!!.moves.size else moveHistory.size,
                        isEngineThinking = isEngineThinking,
                        isGameOver = isGameOver,
                        isPassAndPlayResigned = isPassAndPlayResigned,
                        isPlayPositionSession = isPlayPositionSession,
                        isReplayMode = isReplayMode,
                        isEngineMode = gameMode == GameMode.ONE_PLAYER,
                        canUndo = canUndo,
                        canResumeFromReplay = canResumeFromReplay,
                        canPlayPosition = isReplayMode && !isDisplayedPositionTerminal,
                        canShowBestMove = isReplayMode && !isDisplayedPositionTerminal && !isEngineThinking,
                        isBestMoveShown = isReplayMode && hintMove != null,
                        canRequestHint = !isEngineThinking &&
                            !isDisplayedPositionTerminal &&
                            (!isNearbyMode || (!peerDisconnected && (currentViewIndex < moveHistory.size || isPlayersTurn))),
                        isHintShown = !isReplayMode && hintMove != null,
                        hasCompletedAnalysis = hasCompletedAnalysis,
                        isNearbyMode = isNearbyMode,
                        isPlayersTurn = isPlayersTurn,
                        peerDisconnected = peerDisconnected,
                        drawOfferSent = drawOfferSent,
                        rematchRequested = rematchRequested,
                        onNavigate = { target ->
                            selectedSquare = null
                            if (isExploringVariation) {
                                val prevCursor = viewModel.variationState.value?.cursor ?: 0
                                viewModel.navigateVariationTo(target)
                                val nextVar = viewModel.variationState.value
                                val nextCursor = nextVar?.cursor ?: 0
                                onVariationNavigated(nextCursor, prevCursor, nextVar?.lastRecord)
                            } else {
                                val prevIdx = viewModel.currentViewIndex.value
                                viewModel.navigateToMove(target)
                                onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                            }
                        },
                        onUndo = {
                            selectedSquare = null
                            onUndoMove()
                        },
                        onSwapSides = handleSwapSides,
                        onOfferDraw = {
                            onOfferDraw()
                        },
                        onResign = {
                            onNavigationOrUndo()
                            showResignConfirmationDialog = true
                        },
                        onNewGame = {
                            selectedSquare = null
                            onNewGame()
                        },
                        onResumePassAndPlay = {
                            selectedSquare = null
                            onResumePassAndPlay()
                        },
                        onResumeFromReplay = {
                            selectedSquare = null
                            onResumeFromReplay()
                        },
                        onPlayPosition = {
                            onNavigationOrUndo()
                            playPositionMode = GameMode.ONE_PLAYER
                            playPositionColor = displayedBoard.sideToMove
                            showPlayPositionDialog = true
                        },
                        onShowReplayBestMove = {
                            if (hintMove != null) {
                                viewModel.setHintMove(null)
                                onNavigationOrUndo()
                            } else {
                                onShowReplayBestMove()
                            }
                        },
                        onAnalyzeGame = {
                            selectedSquare = null
                            viewModel.markGameEndStampConsumed()
                            onAnalyzeGame()
                        },
                        onBackToAnalysis = {
                            selectedSquare = null
                            viewModel.markGameEndStampConsumed()
                            onBackToAnalysis()
                        },
                        onRequestRematch = onRequestRematch,
                        onFlipBoard = {
                            isFlipped = !isFlipped
                            onNavigationOrUndo()
                        },
                        allowHints = allowHints,
                        onHint = {
                            if (hintMove != null) {
                                viewModel.setHintMove(null)
                                onNavigationOrUndo()
                            } else {
                                onHintRequested()
                            }
                        },
                        useAdaptiveGrid = useAdaptiveControls,
                        showPgnButton = usePgnDialog,
                        onOpenMoveHistory = {
                            onNavigationOrUndo()
                            showMoveHistoryDialog = true
                        }
                    )

                    if (!usePgnDialog) {
                        Spacer(modifier = Modifier.height(8.dp))

                        val bottomCardModifier = if (canFitRightPaneWithoutScroll) {
                            Modifier.weight(1f).fillMaxWidth()
                        } else {
                            Modifier.height(160.dp).fillMaxWidth()
                        }
                        if (isExploringVariation) {
                            ReviewBottomCard(
                                isLinesTabActive = isEngineLinesTabActive,
                                onTabChange = { linesActive ->
                                    onNavigationOrUndo()
                                    onEngineLinesTabChange(linesActive)
                                },
                                variationState = variationState,
                                variationClassifications = if (showLiveAnalysis) variationClassifications else emptyMap(),
                                variationForcedCursors = if (showLiveAnalysis) variationForcedCursors else emptySet(),
                                displayedBoardFen = displayedBoardFen,
                                isDisplayedTerminal = isDisplayedPositionTerminal,
                                terminalStatusText = terminalDisplayedStatus,
                                liveMultiPvSnapshot = liveMultiPvSnapshot,
                                isStreamingMultiPv = isStreamingMultiPv,
                                onPlayPvFirstMove = handlePlayPvFirstMove,
                                onNavigateVariation = { targetCursor ->
                                    val prevCursor = viewModel.variationState.value?.cursor ?: 0
                                    selectedSquare = null
                                    viewModel.navigateVariationTo(targetCursor)
                                    val nextVar = viewModel.variationState.value
                                    val nextCursor = nextVar?.cursor ?: 0
                                    onVariationNavigated(nextCursor, prevCursor, nextVar?.lastRecord)
                                },
                                onExitVariation = {
                                    selectedSquare = null
                                    viewModel.exitVariation()
                                    onNavigationOrUndo()
                                },
                                onExpandClick = {
                                    onNavigationOrUndo()
                                    showMoveHistoryDialog = true
                                },
                                movesContent = {
                                    MoveHistoryTableContent(
                                        movePairs = movePairs,
                                        currentViewIndex = if (isExploringVariation) -1 else currentViewIndex,
                                        moveClassifications = if (showLiveAnalysis) moveClassifications else emptyMap(),
                                        forcedPlies = if (showLiveAnalysis) forcedPlies else emptySet(),
                                        onMoveClick = { targetIndex ->
                                            val prevIdx = viewModel.currentViewIndex.value
                                            selectedSquare = null
                                            viewModel.navigateToMove(targetIndex)
                                            onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                                        },
                                        listState = listState
                                    )
                                },
                                modifier = bottomCardModifier
                            )
                        } else {
                            MoveHistoryCard(
                                movePairs = movePairs,
                                currentViewIndex = currentViewIndex,
                                moveClassifications = if (showLiveAnalysis) moveClassifications else emptyMap(),
                                forcedPlies = if (showLiveAnalysis) forcedPlies else emptySet(),
                                onMoveClick = { targetIndex ->
                                    val prevIdx = viewModel.currentViewIndex.value
                                    selectedSquare = null
                                    viewModel.navigateToMove(targetIndex)
                                    onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                                },
                                onExpandClick = {
                                    onNavigationOrUndo()
                                    showMoveHistoryDialog = true
                                },
                                listState = listState,
                                modifier = bottomCardModifier
                            )
                        }
                    }
                }
            }
        } else {
            val horizontalPadding = if (availableWidth < 360.dp) 12.dp else 16.dp
            val contentWidth = (availableWidth - horizontalPadding * 2).coerceAtMost(600.dp)
            val useAdaptiveControls = fontScale >= 1.2f || contentWidth < 350.dp
            val usePgnDialog = useAdaptiveControls || availableHeight < 650.dp

            val canFitPortraitWithoutScroll: Boolean
            val boardMaxByHeight: androidx.compose.ui.unit.Dp
            if (usePgnDialog) {
                val expectedPerRow = when {
                    fontScale >= 1.6f && contentWidth < 360.dp -> 2
                    fontScale >= 1.35f || contentWidth < 330.dp -> 3
                    else -> 4
                }
                val expectedActionCount = when {
                    isReplayMode -> if (canResumeFromReplay) 8 else 7
                    isGameOver -> if (isPassAndPlayResigned) 6 else 5
                    else -> {
                        var count = 5 // <, >, Moves, Flip, Resign/Stop
                        if (!isNearbyMode) count++ // Undo
                        if (allowHints) count++ // Hint
                        if (gameMode == GameMode.ONE_PLAYER) count++ // Swap
                        count
                    }
                }
                val expectedControlRows = ((expectedActionCount + expectedPerRow - 1) / expectedPerRow).coerceAtLeast(1)
                val scaledTextFactor = fontScale.coerceIn(1f, 1.45f)
                val buttonRowHeight = 46.dp * fontScale.coerceIn(1f, 1.3f)
                val controlsHeight = buttonRowHeight * expectedControlRows + 6.dp * (expectedControlRows - 1)
                val topAndPlayerChrome = 48.dp +
                    (126.dp * scaledTextFactor) +
                    36.dp +
                    (26.dp * scaledTextFactor) +
                    (if (!isReplayMode) 26.dp else 0.dp) +
                    54.dp
                val totalChromeHeight = topAndPlayerChrome + controlsHeight
                val remainingForBoard = availableHeight - totalChromeHeight

                // Always keep verticalScroll active in dialog mode (no nested weight(1f) LazyColumn)
                // so no button row can ever clip off-screen at any intermediate zoom or font scale,
                // while sizing the board to fit all rows on screen whenever space permits.
                canFitPortraitWithoutScroll = false
                boardMaxByHeight = if (remainingForBoard >= 220.dp && fontScale < 1.55f) {
                    remainingForBoard
                } else {
                    (availableHeight * 0.52f).coerceAtLeast(210.dp)
                }
            } else {
                canFitPortraitWithoutScroll = availableHeight >= 600.dp
                boardMaxByHeight = if (canFitPortraitWithoutScroll) {
                    val reservedHeight = if (isReplayMode) 350.dp else 366.dp
                    (availableHeight - reservedHeight).coerceAtLeast(200.dp)
                } else {
                    (availableHeight * 0.62f).coerceAtLeast(220.dp)
                }
            }
            val boardSize = minOf(availableWidth - (horizontalPadding * 2), boardMaxByHeight, 560.dp).coerceAtLeast(190.dp)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!canFitPortraitWithoutScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .then(if (canFitPortraitWithoutScroll) Modifier.fillMaxSize() else Modifier)
                        .padding(horizontal = horizontalPadding, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppBackButtonRow(
                        onBack = handleBackClick,
                        trailingContent = {
                            GameOverflowMenu(
                                expanded = showOverflowMenu,
                                showSaveOption = !isReplayMode,
                                onExpand = {
                                    onNavigationOrUndo()
                                    showOverflowMenu = true
                                },
                                onDismiss = { showOverflowMenu = false },
                                onSaveClick = {
                                    showOverflowMenu = false
                                    onNavigationOrUndo()
                                    saveTitleInput = viewModel.buildDefaultSaveTitle()
                                    showSaveDialog = true
                                },
                                onExportPgnClick = {
                                    showOverflowMenu = false
                                    onNavigationOrUndo()
                                    onExportPgn()
                                }
                            )
                        }
                    )

                    TimerView(
                        timeFlow = topTimeFlow,
                        label = topLabel,
                        roleSuffix = topRoleSuffix,
                        isActive = !isReplayMode && topActive,
                        showTimer = !showLiveAnalysis,
                        outcomeBadge = topOutcome,
                        capturedPieces = topCapturedPieces,
                        materialAdvantage = topMaterialAdvantage
                    )

                    if (gameMode == GameMode.ONE_PLAYER && showCpuUsage && !showLiveAnalysis) {
                        Spacer(modifier = Modifier.height(6.dp))
                        EngineCpuBar()
                    }

                    if (showLiveAnalysis) {
                        Spacer(modifier = Modifier.height(6.dp))
                        EngineEvaluationBar(
                            evaluation = replayEvaluation,
                            isEvaluating = isEvaluatingReplay
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TurnStatusText(
                        statusText = statusText,
                        isCheckmate = isCheckmate || isDraw || isTimeout || isOpponentResignedWin || isPassAndPlayResigned,
                        isInCheck = isInCheck && !isGameOver,
                        isEngineThinking = isEngineThinking
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        modifier = Modifier
                            .size(boardSize)
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.dp, colors.boardBorder, RoundedCornerShape(12.dp))
                    ) {
                        ChessBoard(
                            board = displayedBoard,
                            boardFen = displayedBoardFen,
                            selectedSquare = selectedSquare,
                            lastMove = lastMove,
                            hintMove = hintMove,
                            preMove = if (canPreMoveNow) queuedPreMove else null,
                            isPreMoveSelection = canPreMoveNow && selectedSquare != null,
                            moveIndex = if (isExploringVariation) {
                            variationState!!.anchorPly + variationState!!.cursor
                        } else {
                            currentViewIndex
                        },
                            moveClassification = currentMoveClassification,
                            isForcedMove = isCurrentMoveForced,
                            legalTargetSquares = legalTargetSquares,
                            pieceOrientation = if (gameMode == GameMode.TWO_PLAYER) pieceOrientationIn2P else BoardPieceOrientation.FACE_WHITE,
                            isFlipped = isFlipped,
                            boardStyle = boardStyle,
                            onSquareClick = onSquareClick,
                            modifier = Modifier.fillMaxSize()
                        )
                        pendingPromotion?.let { pending ->
                            PawnPromotionColumnOverlay(
                                pending = pending,
                                boardSize = boardSize,
                                isFlipped = isFlipped,
                                pieceOrientation = if (gameMode == GameMode.TWO_PLAYER) pieceOrientationIn2P else BoardPieceOrientation.FACE_WHITE,
                                onSelectPiece = onPromotionPieceSelected
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TimerView(
                        timeFlow = bottomTimeFlow,
                        label = bottomLabel,
                        roleSuffix = bottomRoleSuffix,
                        isActive = !isReplayMode && bottomActive,
                        showTimer = !showLiveAnalysis,
                        outcomeBadge = bottomOutcome,
                        capturedPieces = bottomCapturedPieces,
                        materialAdvantage = bottomMaterialAdvantage
                    )

                    if (!isReplayMode) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OpeningBookLabel(openingName = currentOpeningName)
                    }

                    Spacer(modifier = Modifier.height(if (isReplayMode) 10.dp else 6.dp))

                    GameControlRow(
                        currentViewIndex = if (isExploringVariation) variationState!!.cursor else currentViewIndex,
                        moveHistorySize = if (isExploringVariation) variationState!!.moves.size else moveHistory.size,
                        isEngineThinking = isEngineThinking,
                        isGameOver = isGameOver,
                        isPassAndPlayResigned = isPassAndPlayResigned,
                        isPlayPositionSession = isPlayPositionSession,
                        isReplayMode = isReplayMode,
                        isEngineMode = gameMode == GameMode.ONE_PLAYER,
                        canUndo = canUndo,
                        canResumeFromReplay = canResumeFromReplay,
                        canPlayPosition = isReplayMode && !isDisplayedPositionTerminal,
                        canShowBestMove = isReplayMode && !isDisplayedPositionTerminal && !isEngineThinking,
                        isBestMoveShown = isReplayMode && hintMove != null,
                        canRequestHint = !isEngineThinking &&
                            !isDisplayedPositionTerminal &&
                            (!isNearbyMode || (!peerDisconnected && (currentViewIndex < moveHistory.size || isPlayersTurn))),
                        isHintShown = !isReplayMode && hintMove != null,
                        hasCompletedAnalysis = hasCompletedAnalysis,
                        isNearbyMode = isNearbyMode,
                        isPlayersTurn = isPlayersTurn,
                        peerDisconnected = peerDisconnected,
                        drawOfferSent = drawOfferSent,
                        rematchRequested = rematchRequested,
                        onNavigate = { target ->
                            selectedSquare = null
                            if (isExploringVariation) {
                                val prevCursor = viewModel.variationState.value?.cursor ?: 0
                                viewModel.navigateVariationTo(target)
                                val nextVar = viewModel.variationState.value
                                val nextCursor = nextVar?.cursor ?: 0
                                onVariationNavigated(nextCursor, prevCursor, nextVar?.lastRecord)
                            } else {
                                val prevIdx = viewModel.currentViewIndex.value
                                viewModel.navigateToMove(target)
                                onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                            }
                        },
                        onUndo = {
                            selectedSquare = null
                            onUndoMove()
                        },
                        onSwapSides = handleSwapSides,
                        onOfferDraw = {
                            onOfferDraw()
                        },
                        onResign = {
                            onNavigationOrUndo()
                            showResignConfirmationDialog = true
                        },
                        onNewGame = {
                            selectedSquare = null
                            onNewGame()
                        },
                        onResumePassAndPlay = {
                            selectedSquare = null
                            onResumePassAndPlay()
                        },
                        onResumeFromReplay = {
                            selectedSquare = null
                            onResumeFromReplay()
                        },
                        onPlayPosition = {
                            onNavigationOrUndo()
                            playPositionMode = GameMode.ONE_PLAYER
                            playPositionColor = displayedBoard.sideToMove
                            showPlayPositionDialog = true
                        },
                        onShowReplayBestMove = {
                            if (hintMove != null) {
                                viewModel.setHintMove(null)
                                onNavigationOrUndo()
                            } else {
                                onShowReplayBestMove()
                            }
                        },
                        onAnalyzeGame = {
                            selectedSquare = null
                            viewModel.markGameEndStampConsumed()
                            onAnalyzeGame()
                        },
                        onBackToAnalysis = {
                            selectedSquare = null
                            viewModel.markGameEndStampConsumed()
                            onBackToAnalysis()
                        },
                        onRequestRematch = onRequestRematch,
                        onFlipBoard = {
                            isFlipped = !isFlipped
                            onNavigationOrUndo()
                        },
                        allowHints = allowHints,
                        onHint = {
                            if (hintMove != null) {
                                viewModel.setHintMove(null)
                                onNavigationOrUndo()
                            } else {
                                onHintRequested()
                            }
                        },
                        useAdaptiveGrid = useAdaptiveControls,
                        showPgnButton = usePgnDialog,
                        onOpenMoveHistory = {
                            onNavigationOrUndo()
                            showMoveHistoryDialog = true
                        }
                    )

                    if (!usePgnDialog) {
                        Spacer(modifier = Modifier.height(8.dp))

                        val portraitBottomModifier = if (canFitPortraitWithoutScroll) {
                            Modifier.weight(1f).fillMaxWidth()
                        } else {
                            Modifier.height(170.dp).fillMaxWidth()
                        }
                        if (isExploringVariation) {
                            ReviewBottomCard(
                                isLinesTabActive = isEngineLinesTabActive,
                                onTabChange = { linesActive ->
                                    onNavigationOrUndo()
                                    onEngineLinesTabChange(linesActive)
                                },
                                variationState = variationState,
                                variationClassifications = if (showLiveAnalysis) variationClassifications else emptyMap(),
                                variationForcedCursors = if (showLiveAnalysis) variationForcedCursors else emptySet(),
                                displayedBoardFen = displayedBoardFen,
                                isDisplayedTerminal = isDisplayedPositionTerminal,
                                terminalStatusText = terminalDisplayedStatus,
                                liveMultiPvSnapshot = liveMultiPvSnapshot,
                                isStreamingMultiPv = isStreamingMultiPv,
                                onPlayPvFirstMove = handlePlayPvFirstMove,
                                onNavigateVariation = { targetCursor ->
                                    val prevCursor = viewModel.variationState.value?.cursor ?: 0
                                    selectedSquare = null
                                    viewModel.navigateVariationTo(targetCursor)
                                    val nextVar = viewModel.variationState.value
                                    val nextCursor = nextVar?.cursor ?: 0
                                    onVariationNavigated(nextCursor, prevCursor, nextVar?.lastRecord)
                                },
                                onExitVariation = {
                                    selectedSquare = null
                                    viewModel.exitVariation()
                                    onNavigationOrUndo()
                                },
                                onExpandClick = {
                                    onNavigationOrUndo()
                                    showMoveHistoryDialog = true
                                },
                                movesContent = {
                                    MoveHistoryTableContent(
                                        movePairs = movePairs,
                                        currentViewIndex = if (isExploringVariation) -1 else currentViewIndex,
                                        moveClassifications = if (showLiveAnalysis) moveClassifications else emptyMap(),
                                        forcedPlies = if (showLiveAnalysis) forcedPlies else emptySet(),
                                        onMoveClick = { targetIndex ->
                                            val prevIdx = viewModel.currentViewIndex.value
                                            selectedSquare = null
                                            viewModel.navigateToMove(targetIndex)
                                            onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                                        },
                                        listState = listState
                                    )
                                },
                                modifier = portraitBottomModifier
                            )
                        } else {
                            MoveHistoryCard(
                                movePairs = movePairs,
                                currentViewIndex = currentViewIndex,
                                moveClassifications = if (showLiveAnalysis) moveClassifications else emptyMap(),
                                forcedPlies = if (showLiveAnalysis) forcedPlies else emptySet(),
                                onMoveClick = { targetIndex ->
                                    val prevIdx = viewModel.currentViewIndex.value
                                    selectedSquare = null
                                    viewModel.navigateToMove(targetIndex)
                                    onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                                },
                                onExpandClick = {
                                    onNavigationOrUndo()
                                    showMoveHistoryDialog = true
                                },
                                listState = listState,
                                modifier = portraitBottomModifier
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }

        if (gameEndStampSpec != null) {
            GameEndStampOverlay(
                spec = gameEndStampSpec,
                onDismiss = { viewModel.markGameEndStampConsumed() }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = if (colors.isDark) Color(0xFF1E2952) else Color(0xFFFFFFFF),
                contentColor = if (colors.isDark) Color.White else colors.textPrimary,
                actionColor = colors.accent,
                shape = RoundedCornerShape(14.dp)
            )
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Save Game", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = "Give this match a name so you can easily resume it from Load Game.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textBody
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = saveTitleInput,
                        onValueChange = { if (it.length <= 48) saveTitleInput = it },
                        singleLine = true,
                        label = { Text("Game name", color = colors.textSecondary) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.chipSelectedBorder,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveDialog = false
                        onNavigationOrUndo()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        showSaveDialog = false
                        onSaveGame(saveTitleInput.trim())
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = "Game saved!",
                                duration = SnackbarDuration.Short
                            )
                        }
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Save")
                }
            }
        )
    }

    if (showResignConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showResignConfirmationDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text(if (isPlayPositionSession) "Stop Playing Position?" else "Resign Game?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    when {
                        isPlayPositionSession -> "Stop playing this position and return to the game viewer?"
                        isNearbyMode -> "Are you sure you want to resign? $opponentName will win this match."
                        gameMode == GameMode.ONE_PLAYER -> "Are you sure you want to resign? The game and clocks will stop."
                        else -> "Are you sure ${if (liveBoard.sideToMove == Side.WHITE) "White" else "Black"} wants to resign? The game and clocks will stop."
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showResignConfirmationDialog = false
                        onNavigationOrUndo()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        showResignConfirmationDialog = false
                        selectedSquare = null
                        onResignConfirmed()
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = Color(0xFFB3261E),
                        contentColor = Color.White
                    )
                ) {
                    Text(if (isPlayPositionSession) "Stop" else "Resign")
                }
            }
        )
    }

    if (showExitConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmationDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Leave Game?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isNearbyMode) {
                        "Leaving will disconnect from $opponentName and end the match. Are you sure?"
                    } else {
                        "Your current game progress will be lost. Are you sure you want to go back?"
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExitConfirmationDialog = false
                        onNavigationOrUndo()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        showExitConfirmationDialog = false
                        onNavigationOrUndo()
                        onBackToMenu()
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Leave Game")
                }
            }
        )
    }

    if (pendingDrawOfferFromOpponent && !isGameOver) {
        AlertDialog(
            onDismissRequest = { onDeclineDraw() },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Draw Offer", fontWeight = FontWeight.Bold) },
            text = { Text("$opponentName is offering a draw. Do you accept?") },
            dismissButton = {
                TextButton(
                    onClick = onDeclineDraw,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Decline")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = onAcceptDraw,
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Accept Draw")
                }
            }
        )
    }

    val activeDisconnectReason = disconnectAlertReason
    if (activeDisconnectReason != null && isNearbyMode && !isReplayMode) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDisconnectAlert() },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Connection Lost", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "$activeDisconnectReason\n\nWould you like to return to the lobby or stay here to review the game?"
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onNavigationOrUndo()
                        viewModel.dismissDisconnectAlert()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Stay & Review")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        onNavigationOrUndo()
                        viewModel.dismissDisconnectAlert()
                        onBackToMenu()
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Back to Lobby")
                }
            }
        )
    }

    if (pendingRematchFromOpponent && !peerDisconnected) {
        AlertDialog(
            onDismissRequest = { onDeclineRematch() },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Rematch Request", fontWeight = FontWeight.Bold) },
            text = { Text("$opponentName wants a rematch with swapped colors.") },
            dismissButton = {
                TextButton(
                    onClick = onDeclineRematch,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Decline")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = onAcceptRematch,
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Play Again")
                }
            }
        )
    }

    if (showPlayPositionDialog && isReplayMode) {
        val dialogFontScale = LocalDensity.current.fontScale
        AlertDialog(
            onDismissRequest = { showPlayPositionDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Play This Position", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = when {
                            isExploringVariation -> "Continue playing from your explored variation:"
                            currentViewIndex > 0 -> "Continue playing from move $viewedFullMove:"
                            else -> "Choose how you want to play from this position:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textBody
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    val stackDialogChips = dialogFontScale >= 1.45f
                    if (stackDialogChips) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                GameMode.ONE_PLAYER to "vs Engine",
                                GameMode.TWO_PLAYER to "2P Mode"
                            ).forEach { (modeOpt, labelOpt) ->
                                val selected = playPositionMode == modeOpt
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onNavigationOrUndo()
                                            playPositionMode = modeOpt
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 11.dp, horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = labelOpt,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) Color.White else colors.textPrimary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isEngineSelected = playPositionMode == GameMode.ONE_PLAYER
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onNavigationOrUndo()
                                        playPositionMode = GameMode.ONE_PLAYER
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isEngineSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                border = BorderStroke(
                                    width = if (isEngineSelected) 1.5.dp else 1.dp,
                                    color = if (isEngineSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "vs Engine",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isEngineSelected) Color.White else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val is2PSelected = playPositionMode == GameMode.TWO_PLAYER
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onNavigationOrUndo()
                                        playPositionMode = GameMode.TWO_PLAYER
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (is2PSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                border = BorderStroke(
                                    width = if (is2PSelected) 1.5.dp else 1.dp,
                                    color = if (is2PSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "2P Mode",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (is2PSelected) Color.White else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val isEngineMode = playPositionMode == GameMode.ONE_PLAYER
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = if (isEngineMode) 1f else 0.45f }
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Play As",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val sideOptions = listOf(
                            Triple(Side.WHITE, "White", Piece.WHITE_KING),
                            Triple(Side.BLACK, "Black", Piece.BLACK_KING)
                        )
                        if (stackDialogChips) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sideOptions.forEach { (side, sideName, kingPiece) ->
                                    val selected = playPositionColor == side
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = isEngineMode) {
                                                onNavigationOrUndo()
                                                playPositionColor = side
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 10.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (colors.isDark) Color(0xFF93A8D6) else Color(0xFFDCE5F6)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PieceView(piece = kingPiece, modifier = Modifier.size(18.dp))
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = sideName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) Color.White else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                sideOptions.forEach { (side, sideName, kingPiece) ->
                                    val selected = playPositionColor == side
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = isEngineMode) {
                                                onNavigationOrUndo()
                                                playPositionColor = side
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (colors.isDark) Color(0xFF93A8D6) else Color(0xFFDCE5F6)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PieceView(
                                                    piece = kingPiece,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = sideName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) Color.White else colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        EngineStrengthSlider(
                            elo = playPositionElo,
                            onEloChange = { playPositionElo = it },
                            enabled = isEngineMode,
                            compact = true,
                            onFeedback = onNavigationOrUndo
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPlayPositionDialog = false
                        onNavigationOrUndo()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        showPlayPositionDialog = false
                        selectedSquare = null
                        onPlayPositionFromReplay(
                            playPositionMode,
                            if (playPositionMode == GameMode.ONE_PLAYER) playPositionColor else Side.WHITE,
                            playPositionElo
                        )
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Start Game", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showMoveHistoryDialog) {
        val dialogListState = rememberLazyListState()
        LaunchedEffect(showMoveHistoryDialog, currentViewIndex, movePairs.size) {
            if (movePairs.isNotEmpty()) {
                val targetPair = ((currentViewIndex - 1) / 2).coerceIn(0, movePairs.lastIndex)
                dialogListState.scrollToItem(targetPair)
            }
        }
        AlertDialog(
            onDismissRequest = { showMoveHistoryDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = {
                Column {
                    Text("Moves", fontWeight = FontWeight.Bold)
                    Text(
                        text = when {
                            isExploringVariation && isEngineLinesTabActive ->
                                "Tap a line to play it on the board"
                            moveHistory.isEmpty() -> "No moves played yet"
                            else -> "${PgnFormatter.formatMoveCount(moveHistory.size, initialGameFen)} • Tap any move to jump"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            },
            text = {
                if (isExploringVariation) {
                    ReviewBottomCard(
                        isLinesTabActive = isEngineLinesTabActive,
                        onTabChange = { linesActive ->
                            onNavigationOrUndo()
                            onEngineLinesTabChange(linesActive)
                        },
                        variationState = variationState,
                        variationClassifications = if (showLiveAnalysis) variationClassifications else emptyMap(),
                        variationForcedCursors = if (showLiveAnalysis) variationForcedCursors else emptySet(),
                        displayedBoardFen = displayedBoardFen,
                        isDisplayedTerminal = isDisplayedPositionTerminal,
                        terminalStatusText = terminalDisplayedStatus,
                        liveMultiPvSnapshot = liveMultiPvSnapshot,
                        isStreamingMultiPv = isStreamingMultiPv,
                        onPlayPvFirstMove = { uci ->
                            handlePlayPvFirstMove(uci)
                            showMoveHistoryDialog = false
                        },
                        onNavigateVariation = { targetCursor ->
                            val prevCursor = viewModel.variationState.value?.cursor ?: 0
                            selectedSquare = null
                            viewModel.navigateVariationTo(targetCursor)
                            val nextVar = viewModel.variationState.value
                            val nextCursor = nextVar?.cursor ?: 0
                            onVariationNavigated(nextCursor, prevCursor, nextVar?.lastRecord)
                        },
                        onExitVariation = {
                            selectedSquare = null
                            viewModel.exitVariation()
                            onNavigationOrUndo()
                        },
                        movesContent = {
                            if (movePairs.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No moves recorded yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                MoveHistoryTableContent(
                                    movePairs = movePairs,
                                    currentViewIndex = if (isExploringVariation) -1 else currentViewIndex,
                                    moveClassifications = if (showLiveAnalysis) moveClassifications else emptyMap(),
                                    forcedPlies = if (showLiveAnalysis) forcedPlies else emptySet(),
                                    onMoveClick = { targetIndex ->
                                        val prevIdx = viewModel.currentViewIndex.value
                                        selectedSquare = null
                                        viewModel.navigateToMove(targetIndex)
                                        onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                                        showMoveHistoryDialog = false
                                    },
                                    listState = dialogListState
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 380.dp)
                    )
                } else if (movePairs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Moves will appear here once the game starts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    MoveHistoryCard(
                        movePairs = movePairs,
                        currentViewIndex = currentViewIndex,
                        moveClassifications = if (showLiveAnalysis) moveClassifications else emptyMap(),
                        forcedPlies = if (showLiveAnalysis) forcedPlies else emptySet(),
                        onMoveClick = { targetIndex ->
                            val prevIdx = viewModel.currentViewIndex.value
                            selectedSquare = null
                            viewModel.navigateToMove(targetIndex)
                            onMoveNavigated(viewModel.currentViewIndex.value, prevIdx)
                            showMoveHistoryDialog = false
                        },
                        listState = dialogListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 380.dp)
                    )
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        onNavigationOrUndo()
                        showMoveHistoryDialog = false
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Close", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun GameOverflowMenu(
    expanded: Boolean,
    showSaveOption: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSaveClick: () -> Unit,
    onExportPgnClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box {
        IconButton(onClick = onExpand) {
            Icon(
                imageVector = MoreVertIcon,
                contentDescription = "More options",
                tint = colors.accent
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(16.dp),
            containerColor = colors.dialogBg,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(min = 228.dp)
        ) {
            if (showSaveOption) {
                DropdownMenuItem(
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (colors.isDark) Color(0x284EE2FF) else Color(0x1A1A56DB)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = SaveMenuIcon,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    text = {
                        Column(modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(
                                text = "Save Game",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Store locally on device",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    },
                    onClick = onSaveClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                )
                HorizontalDivider(
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
            DropdownMenuItem(
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (colors.isDark) Color(0x284EE2FF) else Color(0x1A1A56DB)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ExportShareMenuIcon,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                text = {
                    Column(modifier = Modifier.padding(vertical = 2.dp)) {
                        Text(
                            text = "Export PGN",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Share or save .pgn file",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                },
                onClick = onExportPgnClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun EngineEvaluationBar(
    evaluation: EngineEvaluation?,
    isEvaluating: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val targetWhiteFraction = evaluation?.whiteAdvantageFraction() ?: 0.5f
    val animatedWhiteState = animateFloatAsState(
        targetValue = targetWhiteFraction,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "evalBar"
    )
    val whiteAhead = evaluation?.isWhiteAhead() ?: true
    val scoreText = when {
        evaluation != null -> evaluation.formattedLabel()
        isEvaluating -> "..."
        else -> "0.0"
    }
    val alignLeft by remember(whiteAhead) {
        derivedStateOf {
            val frac = animatedWhiteState.value
            if (whiteAhead) frac >= 0.25f else frac > 0.75f
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 26.dp)
            .clip(RoundedCornerShape(9.dp))
            .border(1.dp, colors.boardBorder, RoundedCornerShape(9.dp))
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val splitX = (size.width * animatedWhiteState.value).coerceIn(0f, size.width)
            if (splitX > 0f) {
                drawRect(
                    color = Color(0xFFF3F6FC),
                    topLeft = Offset.Zero,
                    size = Size(splitX, size.height)
                )
            }
            if (splitX < size.width) {
                drawRect(
                    color = Color(0xFF1A1F2E),
                    topLeft = Offset(splitX, 0f),
                    size = Size(size.width - splitX, size.height)
                )
            }
            val centerX = size.width * 0.5f
            drawLine(
                color = Color(0x668899BB),
                start = Offset(centerX, 0f),
                end = Offset(centerX, size.height),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        Text(
            text = scoreText,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (alignLeft) Color(0xFF0E1529) else Color(0xFFF8FAFC),
            maxLines = 1,
            modifier = Modifier
                .align(if (alignLeft) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EngineCpuBar() {
    val colors = LocalAppColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cpuCores = remember { Runtime.getRuntime().availableProcessors().coerceAtLeast(1) }
    var cpuUsageFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var prevCpuMs = Process.getElapsedCpuTime()
            var prevWallMs = SystemClock.elapsedRealtime()
            while (true) {
                delay(250L)
                val nowCpuMs = Process.getElapsedCpuTime()
                val nowWallMs = SystemClock.elapsedRealtime()
                val deltaCpu = (nowCpuMs - prevCpuMs).coerceAtLeast(0L)
                val deltaWall = (nowWallMs - prevWallMs).coerceAtLeast(1L)
                // Quantize to integer percent to avoid re-triggering animations on sub-1% idle jitter
                val quantized = ((deltaCpu.toFloat() / (deltaWall * cpuCores)).coerceIn(0f, 1f) * 100f)
                    .roundToInt() / 100f
                cpuUsageFraction = quantized
                prevCpuMs = nowCpuMs
                prevWallMs = nowWallMs
            }
        }
    }

    val animatedCpuState = animateFloatAsState(
        targetValue = cpuUsageFraction,
        animationSpec = tween(durationMillis = 220),
        label = "cpuUsage"
    )
    val cpuPercent by remember {
        derivedStateOf { (animatedCpuState.value * 100f).roundToInt().coerceIn(0, 100) }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Engine CPU Load ($cpuCores cores)",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = "$cpuPercent%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (cpuPercent >= 50) colors.accent else colors.textBody
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { animatedCpuState.value },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = if (cpuPercent >= 75) colors.progressHigh else colors.progressActive,
            trackColor = colors.progressTrack
        )
    }
}

@Composable
private fun TurnStatusText(
    statusText: String,
    isCheckmate: Boolean,
    isInCheck: Boolean,
    isEngineThinking: Boolean
) {
    val colors = LocalAppColors.current
    val isThinkingPrompt = isEngineThinking && statusText == "Engine is thinking..."
    var thinkingDotCount by remember { mutableIntStateOf(1) }

    LaunchedEffect(isThinkingPrompt) {
        if (!isThinkingPrompt) {
            thinkingDotCount = 1
            return@LaunchedEffect
        }
        thinkingDotCount = 1
        while (true) {
            delay(350L)
            thinkingDotCount = if (thinkingDotCount >= 3) 1 else thinkingDotCount + 1
        }
    }

    val textColor = when {
        isCheckmate -> colors.accent
        isInCheck -> if (colors.isDark) Color(0xFFFF8A80) else Color(0xFFB71C1C)
        isEngineThinking -> colors.accent
        else -> colors.textBody
    }

    if (isThinkingPrompt) {
        val annotated = remember(thinkingDotCount) {
            buildAnnotatedString {
                append("Engine is thinking")
                append(".".repeat(thinkingDotCount))
                val hiddenDots = 3 - thinkingDotCount
                if (hiddenDots > 0) {
                    withStyle(SpanStyle(color = Color.Transparent)) {
                        append(".".repeat(hiddenDots))
                    }
                }
            }
        }
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )
    } else {
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isEngineThinking || isInCheck || isCheckmate) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        )
    }
}

private val OpeningBookSmallIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "OpeningBookSmall",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(3.5f, 5.5f)
            curveTo(6.3f, 5.5f, 9.3f, 6.2f, 11.3f, 7.6f)
            verticalLineTo(19.2f)
            curveTo(9.3f, 17.9f, 6.3f, 17.2f, 3.5f, 17.2f)
            close()
            moveTo(20.5f, 5.5f)
            curveTo(17.7f, 5.5f, 14.7f, 6.2f, 12.7f, 7.6f)
            verticalLineTo(19.2f)
            curveTo(14.7f, 17.9f, 17.7f, 17.2f, 20.5f, 17.2f)
            close()
        }
    }.build()
}

@Composable
private fun OpeningBookLabel(
    openingName: String?,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 22.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!openingName.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = OpeningBookSmallIcon,
                    contentDescription = "Opening",
                    tint = Color(0xFFC98C4B),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = openingName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GameControlRow(
    currentViewIndex: Int,
    moveHistorySize: Int,
    isEngineThinking: Boolean,
    isGameOver: Boolean,
    isPassAndPlayResigned: Boolean = false,
    isPlayPositionSession: Boolean = false,
    isReplayMode: Boolean = false,
    isEngineMode: Boolean = false,
    canUndo: Boolean = false,
    canResumeFromReplay: Boolean = false,
    canPlayPosition: Boolean = false,
    canShowBestMove: Boolean = false,
    isBestMoveShown: Boolean = false,
    canRequestHint: Boolean = false,
    isHintShown: Boolean = false,
    hasCompletedAnalysis: Boolean = false,
    isNearbyMode: Boolean = false,
    isPlayersTurn: Boolean = true,
    peerDisconnected: Boolean = false,
    drawOfferSent: Boolean = false,
    rematchRequested: Boolean = false,
    onNavigate: (Int) -> Unit,
    onUndo: () -> Unit,
    onSwapSides: () -> Unit = {},
    onOfferDraw: () -> Unit = {},
    onResign: () -> Unit,
    onNewGame: () -> Unit = {},
    onResumePassAndPlay: () -> Unit = {},
    onResumeFromReplay: () -> Unit = {},
    onPlayPosition: () -> Unit = {},
    onShowReplayBestMove: () -> Unit = {},
    onAnalyzeGame: () -> Unit = {},
    onBackToAnalysis: () -> Unit = {},
    onRequestRematch: () -> Unit = {},
    onFlipBoard: () -> Unit,
    allowHints: Boolean,
    onHint: () -> Unit,
    useAdaptiveGrid: Boolean = false,
    showPgnButton: Boolean = false,
    onOpenMoveHistory: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    val useCompactEngineNav = isEngineMode && !isReplayMode
    val controlButtonColors = ButtonDefaults.elevatedButtonColors(
        containerColor = colors.buttonPrimaryBg,
        contentColor = Color.White,
        disabledContainerColor = colors.buttonDisabledBg,
        disabledContentColor = colors.buttonDisabledText
    )

    if (useAdaptiveGrid || showPgnButton) {
        val accentContainer = colors.chipSelectedBg
        val dangerContainer = Color(0xFFB3261E)
        val buttons = buildList {
            add(
                AdaptiveGameAction(
                    label = "<",
                    enabled = currentViewIndex > 0,
                    onClick = { onNavigate(currentViewIndex - 1) },
                    onLongClick = { onNavigate(0) },
                    isNavArrow = true
                )
            )
            add(
                AdaptiveGameAction(
                    label = ">",
                    enabled = currentViewIndex < moveHistorySize,
                    onClick = { onNavigate(currentViewIndex + 1) },
                    onLongClick = { onNavigate(moveHistorySize) },
                    isNavArrow = true
                )
            )
            when {
                isReplayMode -> {
                    add(
                        AdaptiveGameAction(
                            label = "Best Move",
                            enabled = canShowBestMove,
                            onClick = onShowReplayBestMove,
                            containerColor = if (isBestMoveShown) Color(0xFF16A34A) else accentContainer
                        )
                    )
                    add(
                        AdaptiveGameAction(
                            label = "Play",
                            enabled = canPlayPosition,
                            onClick = onPlayPosition
                        )
                    )
                    add(
                        AdaptiveGameAction(
                            label = if (hasCompletedAnalysis) "Analysis" else "Analyze",
                            enabled = hasCompletedAnalysis || moveHistorySize > 0,
                            onClick = if (hasCompletedAnalysis) onBackToAnalysis else onAnalyzeGame
                        )
                    )
                    if (canResumeFromReplay) {
                        add(
                            AdaptiveGameAction(
                                label = "Resume",
                                onClick = onResumeFromReplay
                            )
                        )
                    }
                    if (showPgnButton) {
                        add(
                            AdaptiveGameAction(
                                label = "Moves",
                                onClick = onOpenMoveHistory,
                                containerColor = accentContainer
                            )
                        )
                    }
                    add(
                        AdaptiveGameAction(
                            label = "Flip",
                            onClick = onFlipBoard
                        )
                    )
                }

                isPassAndPlayResigned -> {
                    if (showPgnButton) {
                        add(
                            AdaptiveGameAction(
                                label = "Moves",
                                onClick = onOpenMoveHistory,
                                containerColor = accentContainer
                            )
                        )
                    }
                    add(AdaptiveGameAction(label = "Flip", onClick = onFlipBoard))
                    add(
                        AdaptiveGameAction(
                            label = if (hasCompletedAnalysis) "Analysis" else "Analyze",
                            enabled = hasCompletedAnalysis || moveHistorySize > 0,
                            onClick = if (hasCompletedAnalysis) onBackToAnalysis else onAnalyzeGame
                        )
                    )
                    add(
                        AdaptiveGameAction(
                            label = "Resume",
                            onClick = onResumePassAndPlay,
                            containerColor = accentContainer
                        )
                    )
                    add(AdaptiveGameAction(label = "New Game", onClick = onNewGame))
                }

                isGameOver -> {
                    if (showPgnButton) {
                        add(
                            AdaptiveGameAction(
                                label = "Moves",
                                onClick = onOpenMoveHistory,
                                containerColor = accentContainer
                            )
                        )
                    }
                    add(AdaptiveGameAction(label = "Flip", onClick = onFlipBoard))
                    add(
                        AdaptiveGameAction(
                            label = if (hasCompletedAnalysis) "Analysis" else "Analyze",
                            enabled = hasCompletedAnalysis || moveHistorySize > 0,
                            onClick = if (hasCompletedAnalysis) onBackToAnalysis else onAnalyzeGame
                        )
                    )
                    if (isNearbyMode) {
                        add(
                            AdaptiveGameAction(
                                label = if (rematchRequested) "Sent..." else "Rematch",
                                enabled = !peerDisconnected && !rematchRequested,
                                onClick = onRequestRematch
                            )
                        )
                    } else {
                        add(AdaptiveGameAction(label = "New Game", onClick = onNewGame))
                    }
                }

                else -> {
                    if (isNearbyMode) {
                        add(
                            AdaptiveGameAction(
                                label = if (drawOfferSent) "Sent" else "Draw",
                                enabled = !peerDisconnected && !drawOfferSent,
                                onClick = onOfferDraw,
                                containerColor = accentContainer
                            )
                        )
                    } else {
                        add(
                            AdaptiveGameAction(
                                label = "Undo",
                                enabled = canUndo,
                                onClick = onUndo
                            )
                        )
                    }
                    if (allowHints) {
                        add(
                            AdaptiveGameAction(
                                label = "Hint",
                                enabled = canRequestHint,
                                onClick = onHint,
                                containerColor = if (isHintShown) Color(0xFF16A34A) else accentContainer
                            )
                        )
                    }
                    if (showPgnButton) {
                        add(
                            AdaptiveGameAction(
                                label = "Moves",
                                onClick = onOpenMoveHistory
                            )
                        )
                    }
                    add(AdaptiveGameAction(label = "Flip", onClick = onFlipBoard))
                    if (useCompactEngineNav) {
                        add(
                            AdaptiveGameAction(
                                label = "Swap",
                                onClick = onSwapSides,
                                containerColor = accentContainer
                            )
                        )
                    }
                    add(
                        AdaptiveGameAction(
                            label = if (isPlayPositionSession) "Stop" else "Resign",
                            enabled = !peerDisconnected,
                            onClick = onResign,
                            containerColor = dangerContainer,
                            weight = if (isPlayPositionSession) 1f else 1.22f
                        )
                    )
                }
            }
        }
        AdaptiveGameControlGrid(actions = buttons)
        return
    }

    if (isReplayMode) {
        val compact7 = canResumeFromReplay
        val replayFontSize = if (compact7) 10.sp else 10.5.sp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LongPressNavButton(
                label = "<",
                enabled = currentViewIndex > 0,
                onClick = { onNavigate(currentViewIndex - 1) },
                onLongClick = { onNavigate(0) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            LongPressNavButton(
                label = ">",
                enabled = currentViewIndex < moveHistorySize,
                onClick = { onNavigate(currentViewIndex + 1) },
                onLongClick = { onNavigate(moveHistorySize) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            ElevatedButton(
                onClick = onShowReplayBestMove,
                enabled = canShowBestMove,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = if (isBestMoveShown) Color(0xFF16A34A) else colors.chipSelectedBg,
                    contentColor = Color.White,
                    disabledContainerColor = colors.buttonDisabledBg,
                    disabledContentColor = colors.buttonDisabledText
                ),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = if (compact7) "Best" else "Best Move",
                    fontSize = replayFontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ElevatedButton(
                onClick = onPlayPosition,
                enabled = canPlayPosition,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = "Play",
                    fontSize = replayFontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ElevatedButton(
                onClick = if (hasCompletedAnalysis) onBackToAnalysis else onAnalyzeGame,
                enabled = hasCompletedAnalysis || moveHistorySize > 0,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = if (hasCompletedAnalysis) "Analysis" else "Analyze",
                    fontSize = replayFontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canResumeFromReplay) {
                ElevatedButton(
                    onClick = onResumeFromReplay,
                    shape = RoundedCornerShape(12.dp),
                    colors = controlButtonColors,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "Resume",
                        fontSize = replayFontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ElevatedButton(
                onClick = onFlipBoard,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = "Flip",
                    fontSize = replayFontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    if (isPassAndPlayResigned) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LongPressNavButton(
                label = "<",
                enabled = currentViewIndex > 0,
                onClick = { onNavigate(currentViewIndex - 1) },
                onLongClick = { onNavigate(0) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            LongPressNavButton(
                label = ">",
                enabled = currentViewIndex < moveHistorySize,
                onClick = { onNavigate(currentViewIndex + 1) },
                onLongClick = { onNavigate(moveHistorySize) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            ElevatedButton(
                onClick = onFlipBoard,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = "Flip",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ElevatedButton(
                onClick = if (hasCompletedAnalysis) onBackToAnalysis else onAnalyzeGame,
                enabled = hasCompletedAnalysis || moveHistorySize > 0,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = if (hasCompletedAnalysis) "Analysis" else "Analyze",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ElevatedButton(
                onClick = onResumePassAndPlay,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = colors.chipSelectedBg,
                    contentColor = Color.White,
                    disabledContainerColor = colors.buttonDisabledBg,
                    disabledContentColor = colors.buttonDisabledText
                ),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = "Resume",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ElevatedButton(
                onClick = onNewGame,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = "New Game",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Single-step back (tap) / jump to start (long-press)
        LongPressNavButton(
            label = "<",
            enabled = currentViewIndex > 0,
            onClick = { onNavigate(currentViewIndex - 1) },
            onLongClick = { onNavigate(0) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        // Single-step forward (tap) / jump to latest (long-press)
        LongPressNavButton(
            label = ">",
            enabled = currentViewIndex < moveHistorySize,
            onClick = { onNavigate(currentViewIndex + 1) },
            onLongClick = { onNavigate(moveHistorySize) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        if (isGameOver) {
            ElevatedButton(
                onClick = onFlipBoard,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) { Text("Flip", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }

            ElevatedButton(
                onClick = if (hasCompletedAnalysis) onBackToAnalysis else onAnalyzeGame,
                enabled = hasCompletedAnalysis || moveHistorySize > 0,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) {
                Text(
                    text = if (hasCompletedAnalysis) "Analysis" else "Analyze",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isNearbyMode) {
                ElevatedButton(
                    onClick = onRequestRematch,
                    enabled = !peerDisconnected && !rematchRequested,
                    shape = RoundedCornerShape(12.dp),
                    colors = controlButtonColors,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = if (rematchRequested) "Sent..." else "Rematch",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                ElevatedButton(
                    onClick = onNewGame,
                    shape = RoundedCornerShape(12.dp),
                    colors = controlButtonColors,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "New Game",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            if (isNearbyMode) {
                ElevatedButton(
                    onClick = onOfferDraw,
                    enabled = !peerDisconnected && !drawOfferSent,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.chipSelectedBg,
                        contentColor = Color.White,
                        disabledContainerColor = colors.buttonDisabledBg,
                        disabledContentColor = colors.buttonDisabledText
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fillMaxHeight()
                ) { Text(if (drawOfferSent) "Sent" else "Draw", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
            } else {
                ElevatedButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    shape = RoundedCornerShape(12.dp),
                    colors = controlButtonColors,
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fillMaxHeight()
                ) { Text("Undo", fontSize = if (useCompactEngineNav) 11.5.sp else 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
            }

            if (allowHints) {
                ElevatedButton(
                    onClick = onHint,
                    enabled = canRequestHint,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = if (isHintShown) Color(0xFF16A34A) else colors.chipSelectedBg,
                        contentColor = Color.White,
                        disabledContainerColor = colors.buttonDisabledBg,
                        disabledContentColor = colors.buttonDisabledText
                    ),
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fillMaxHeight()
                ) { Text("Hint", fontSize = if (useCompactEngineNav) 11.5.sp else 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
            }

            ElevatedButton(
                onClick = onFlipBoard,
                shape = RoundedCornerShape(12.dp),
                colors = controlButtonColors,
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) { Text("Flip", fontSize = if (useCompactEngineNav) 11.5.sp else 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }

            if (useCompactEngineNav) {
                ElevatedButton(
                    onClick = onSwapSides,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.chipSelectedBg,
                        contentColor = Color.White,
                        disabledContainerColor = colors.buttonDisabledBg,
                        disabledContentColor = colors.buttonDisabledText
                    ),
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fillMaxHeight()
                ) { Text("Swap", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
            }

            ElevatedButton(
                onClick = onResign,
                enabled = !peerDisconnected,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = Color(0xFFB3261E),
                    contentColor = Color.White,
                    disabledContainerColor = colors.buttonDisabledBg,
                    disabledContentColor = colors.buttonDisabledText
                ),
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(if (isPlayPositionSession) 1f else 1.22f)
                    .heightIn(min = 44.dp)
                    .fillMaxHeight()
            ) { Text(if (isPlayPositionSession) "Stop" else "Resign", fontSize = if (useCompactEngineNav) 11.5.sp else 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
        }
    }
}

private data class AdaptiveGameAction(
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val containerColor: Color? = null,
    val isNavArrow: Boolean = false,
    val weight: Float = 1f
)

@Composable
private fun AdaptiveGameControlGrid(
    actions: List<AdaptiveGameAction>
) {
    val colors = LocalAppColors.current
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val perRow = when {
            fontScale >= 1.6f && maxWidth < 360.dp -> 2
            fontScale >= 1.35f || maxWidth < 330.dp -> 3
            else -> 4
        }
        val rows = remember(actions, perRow) {
            if (actions.size <= perRow) {
                listOf(actions)
            } else {
                val result = mutableListOf<List<AdaptiveGameAction>>()
                var cursor = 0
                while (cursor < actions.size) {
                    val remaining = actions.size - cursor
                    val take = if (remaining > perRow && remaining <= perRow * 2) {
                        (remaining + 1) / 2
                    } else {
                        minOf(perRow, remaining)
                    }
                    result.add(actions.subList(cursor, cursor + take))
                    cursor += take
                }
                result
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            rows.forEach { rowActions ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowActions.forEach { action ->
                        val bg = action.containerColor ?: colors.buttonPrimaryBg
                        if (action.onLongClick != null) {
                            LongPressNavButton(
                                label = action.label,
                                enabled = action.enabled,
                                onClick = action.onClick,
                                onLongClick = action.onLongClick,
                                modifier = Modifier
                                    .weight(action.weight)
                                    .fillMaxHeight()
                            )
                        } else {
                            ElevatedButton(
                                onClick = action.onClick,
                                enabled = action.enabled,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.elevatedButtonColors(
                                    containerColor = bg,
                                    contentColor = Color.White,
                                    disabledContainerColor = colors.buttonDisabledBg,
                                    disabledContentColor = colors.buttonDisabledText
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(action.weight)
                                    .heightIn(min = 44.dp)
                                    .fillMaxHeight()
                            ) {
                                Text(
                                    text = action.label,
                                    fontSize = 12.5.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LongPressNavButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) colors.buttonPrimaryBg else colors.buttonDisabledBg,
        shadowElevation = if (enabled) 2.dp else 0.dp
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) Color.White else colors.buttonDisabledText,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private data class PendingPromotion(
    val from: Square,
    val to: Square,
    val side: Side
)

/**
 * Anchored vertical-column pawn promotion picker (Queen, Rook, Bishop, Knight) positioned directly
 * over the promotion file, dropping downward from the top rank or rising upward from the bottom
 * rank. Matches SmartChess Light & Dark themes and the promoting player's piece color with high
 * contrast wells.
 */
@Composable
private fun PawnPromotionColumnOverlay(
    pending: PendingPromotion,
    boardSize: Dp,
    isFlipped: Boolean,
    pieceOrientation: BoardPieceOrientation,
    onSelectPiece: (Piece) -> Unit
) {
    val colors = LocalAppColors.current
    val squareSize = boardSize / 8f
    val col = if (isFlipped) 7 - pending.to.file.ordinal else pending.to.file.ordinal
    val isTopRow = (pending.to.rank == Rank.RANK_8 && !isFlipped) ||
        (pending.to.rank == Rank.RANK_1 && isFlipped)

    val basePieces = if (pending.side == Side.WHITE) {
        listOf(Piece.WHITE_QUEEN, Piece.WHITE_ROOK, Piece.WHITE_BISHOP, Piece.WHITE_KNIGHT)
    } else {
        listOf(Piece.BLACK_QUEEN, Piece.BLACK_ROOK, Piece.BLACK_BISHOP, Piece.BLACK_KNIGHT)
    }
    val orderedPieces = if (isTopRow) basePieces else basePieces.reversed()

    val popupBg = if (colors.isDark) colors.cardBg.copy(alpha = 0.97f) else Color.White.copy(alpha = 0.98f)
    val wellBg = if (colors.isDark) Color(0xFF8CA3D1) else Color(0xFFDCE6FA)
    val wellBorder = if (colors.isDark) Color(0x738CF0FF) else Color(0x4D1D4ED8)
    val scrimColor = if (colors.isDark) Color(0x66060A18) else Color(0x470A1433)

    val cellSize = squareSize.coerceAtLeast(32.dp)
    val innerPadding = 4.dp
    val popupWidth = (cellSize + innerPadding * 2).coerceAtMost(boardSize - 4.dp)
    val rawOffsetX = squareSize * col - innerPadding
    val maxOffsetX = (boardSize - popupWidth - 2.dp).coerceAtLeast(2.dp)
    val clampedOffsetX = rawOffsetX.coerceIn(2.dp, maxOffsetX)
    val pieceRotation = when (pieceOrientation) {
        BoardPieceOrientation.FACE_WHITE -> 0f
        BoardPieceOrientation.FACE_BLACK -> 180f
        BoardPieceOrientation.FACE_TO_FACE -> if (pending.side == Side.BLACK) 180f else 0f
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Modal scrim preventing stray board taps until a promotion piece is chosen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
        )

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = popupBg,
            border = BorderStroke(1.5.dp, colors.activeCardBorder),
            shadowElevation = if (colors.isDark) 10.dp else 8.dp,
            modifier = Modifier
                .align(if (isTopRow) Alignment.TopStart else Alignment.BottomStart)
                .offset(x = clampedOffsetX, y = if (isTopRow) 2.dp else (-2).dp)
                .width(popupWidth)
        ) {
            Column(
                modifier = Modifier.padding(innerPadding),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                orderedPieces.forEach { piece ->
                    Surface(
                        onClick = { onSelectPiece(piece) },
                        shape = RoundedCornerShape(8.dp),
                        color = wellBg,
                        border = BorderStroke(1.dp, wellBorder),
                        modifier = Modifier.size(cellSize)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            PieceView(
                                piece = piece,
                                modifier = Modifier
                                    .size(cellSize * 0.80f)
                                    .graphicsLayer { rotationZ = pieceRotation }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveHistoryCard(
    movePairs: List<List<MoveRecord>>,
    currentViewIndex: Int,
    moveClassifications: Map<Int, MoveClassification>,
    forcedPlies: Set<Int> = emptySet(),
    onMoveClick: (Int) -> Unit,
    onExpandClick: (() -> Unit)? = null,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            MoveHistoryTableContent(
                movePairs = movePairs,
                currentViewIndex = currentViewIndex,
                moveClassifications = moveClassifications,
                forcedPlies = forcedPlies,
                onMoveClick = onMoveClick,
                onExpandClick = onExpandClick,
                listState = listState
            )
        }
    }
}

@Composable
private fun MoveHistoryTableContent(
    movePairs: List<List<MoveRecord>>,
    currentViewIndex: Int,
    moveClassifications: Map<Int, MoveClassification>,
    forcedPlies: Set<Int> = emptySet(),
    onMoveClick: (Int) -> Unit,
    onExpandClick: (() -> Unit)? = null,
    listState: LazyListState
) {
    val colors = LocalAppColors.current
    val moveNumWidth = (36.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.7f))
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#",
                color = colors.accent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.width(moveNumWidth)
            )
            Text(
                text = "White",
                color = colors.accent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Black",
                    color = colors.accent,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = if (onExpandClick != null) 30.dp else 0.dp)
                )
                if (onExpandClick != null) {
                    ExpandPanelIconButton(
                        onClick = onExpandClick,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }
        }
        HorizontalDivider(color = colors.divider)
        Spacer(modifier = Modifier.height(4.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = movePairs,
                key = { index, _ -> index },
                contentType = { _, _ -> "move_pair" }
            ) { index, pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        modifier = Modifier.width(moveNumWidth)
                    )

                    val whitePly = index * 2 + 1
                    val isWhiteCurrent = currentViewIndex == whitePly
                    MoveHistoryCell(
                        record = pair[0],
                        isCurrent = isWhiteCurrent,
                        classification = moveClassifications[whitePly],
                        isForcedMove = whitePly in forcedPlies,
                        onClick = { onMoveClick(whitePly) },
                        modifier = Modifier.weight(1f)
                    )

                    if (pair.size > 1) {
                        val blackPly = index * 2 + 2
                        val isBlackCurrent = currentViewIndex == blackPly
                        MoveHistoryCell(
                            record = pair[1],
                            isCurrent = isBlackCurrent,
                            classification = moveClassifications[blackPly],
                            isForcedMove = blackPly in forcedPlies,
                            onClick = { onMoveClick(blackPly) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveHistoryCell(
    record: MoveRecord,
    isCurrent: Boolean,
    classification: MoveClassification?,
    isForcedMove: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    // High-contrast annotation colors verified against both cardBg and moveHighlightBg
    val captureHighlightColor = if (colors.isDark) Color(0xFFFFD166) else Color(0xFFB53300)
    val checkHighlightColor = if (colors.isDark) Color(0xFFFFB4AB) else Color(0xFFB71C1C)
    val checkmateHighlightColor = if (colors.isDark) Color(0xFF8CF0FF) else Color(0xFF163C9E)

    val formattedNotation = remember(record.san, record.isCapture, record.isCheck, record.isCheckmate, colors.isDark) {
        buildAnnotatedString {
            record.san.forEach { ch ->
                when {
                    ch == 'x' && record.isCapture -> {
                        withStyle(SpanStyle(color = captureHighlightColor, fontWeight = FontWeight.ExtraBold)) {
                            append(ch)
                        }
                    }
                    ch == '#' && record.isCheckmate -> {
                        withStyle(SpanStyle(color = checkmateHighlightColor, fontWeight = FontWeight.ExtraBold)) {
                            append(ch)
                        }
                    }
                    ch == '+' && record.isCheck -> {
                        withStyle(SpanStyle(color = checkHighlightColor, fontWeight = FontWeight.ExtraBold)) {
                            append(ch)
                        }
                    }
                    else -> append(ch)
                }
            }
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isCurrent) colors.moveHighlightBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (record.piece != Piece.NONE) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (colors.isDark) Color(0xFF93A8D6) else Color(0xFFD8E2F4)),
                contentAlignment = Alignment.Center
            ) {
                PieceView(
                    piece = record.piece,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = formattedNotation,
            color = colors.textPrimary,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (isForcedMove || classification != null) {
            Spacer(modifier = Modifier.width(5.dp))
            if (isForcedMove) {
                ForcedMoveBadge(size = 17.dp)
            } else if (classification != null) {
                MoveClassificationBadge(
                    classification = classification,
                    size = 17.dp
                )
            }
        }
    }
}

private enum class GameEndStampTone {
    WIN,
    DEFEAT,
    DRAW
}

private data class GameEndStampSpec(
    val title: String,
    val subtitle: String,
    val tone: GameEndStampTone,
    val enableImpactPulse: Boolean = true
)

/**
 * Clean, non-celebratory game-end stamp (Checkmate or Draw) that snaps into place over a subtle
 * themed perimeter vignette, pulses in sync with checkmate haptics, and dissolves smoothly so the
 * final board stays unobstructed. Adapts to both Light and Dark themes and all Android font scales.
 */
@Composable
private fun GameEndStampOverlay(
    spec: GameEndStampSpec,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val totalDurationMs = 3650
    val fadeOutStartMs = 3180f
    val fadeOutDurationMs = 470f
    val progress = remember(spec) { Animatable(0f) }

    LaunchedEffect(spec) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = totalDurationMs, easing = LinearEasing)
        )
        onDismiss()
    }

    val isVisible by remember { derivedStateOf { progress.value < 1f } }
    if (!isVisible) return

    val borderColor = when (spec.tone) {
        GameEndStampTone.DEFEAT -> if (colors.isDark) Color(0xFFFF5A5F) else Color(0xFFD32F2F)
        GameEndStampTone.WIN -> colors.accent
        GameEndStampTone.DRAW -> colors.activeCardBorder
    }
    val subtitleColor = when (spec.tone) {
        GameEndStampTone.DEFEAT -> if (colors.isDark) Color(0xFFFF8A80) else Color(0xFFC62828)
        GameEndStampTone.WIN -> if (colors.isDark) colors.accent else Color(0xFF1D4ED8)
        GameEndStampTone.DRAW -> colors.textSecondary
    }
    val vignetteColor = when (spec.tone) {
        GameEndStampTone.DEFEAT -> if (colors.isDark) Color(0xFFB71C1C) else Color(0xFFDC2626)
        GameEndStampTone.WIN -> if (colors.isDark) colors.buttonPrimaryBg else colors.accent
        GameEndStampTone.DRAW -> if (colors.isDark) Color(0xFF1E3A5F) else Color(0xFF475569)
    }
    val stampBg = if (colors.isDark) {
        colors.cardBg.copy(alpha = 0.94f)
    } else {
        Color.White.copy(alpha = 0.96f)
    }

    val t = progress.value
    val elapsedMs = t * totalDurationMs.toFloat()
    val inT = (elapsedMs / 180f).coerceIn(0f, 1f)
    val outT = if (elapsedMs > fadeOutStartMs) {
        (1f - (elapsedMs - fadeOutStartMs) / fadeOutDurationMs).coerceIn(0f, 1f)
    } else {
        1f
    }
    val overallAlpha = inT * outT

    val easedIn = 1f - (1f - inT) * (1f - inT) * (1f - inT)
    val stampScale = 1.40f - 0.40f * easedIn
    val liftDp = if (elapsedMs > fadeOutStartMs) -20f * (1f - outT) else 0f
    val tremorDp = if (spec.enableImpactPulse && elapsedMs in 70f..260f) {
        val decay = 1f - (elapsedMs - 70f) / 190f
        kotlin.math.sin((elapsedMs - 70f) * 0.11f) * 4f * decay
    } else {
        0f
    }

    val maxVignetteAlpha = when (spec.tone) {
        GameEndStampTone.DEFEAT -> if (colors.isDark) 0.44f else 0.24f
        GameEndStampTone.WIN -> if (colors.isDark) 0.34f else 0.18f
        GameEndStampTone.DRAW -> if (colors.isDark) 0.26f else 0.14f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            var pulse = 0.55f
            if (spec.enableImpactPulse) {
                val beats = floatArrayOf(0f, 150f, 310f)
                for (beat in beats) {
                    val dt = (elapsedMs - beat) / 240f
                    if (dt in 0f..1f) {
                        pulse = maxOf(pulse, 0.55f + 0.45f * kotlin.math.sin(dt * kotlin.math.PI.toFloat()))
                    }
                }
            }
            val edgeAlpha = (maxVignetteAlpha * pulse * overallAlpha).coerceIn(0f, 1f)
            if (edgeAlpha > 0.005f) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = maxOf(size.width, size.height) * 0.72f
                drawRect(
                    brush = Brush.radialGradient(
                        0.0f to Color.Transparent,
                        0.42f to Color.Transparent,
                        1.0f to vignetteColor.copy(alpha = edgeAlpha),
                        center = center,
                        radius = radius
                    ),
                    size = size
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = stampBg,
            border = BorderStroke(2.dp, borderColor),
            shadowElevation = if (colors.isDark) 12.dp else 10.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 210.dp, max = 330.dp)
                .graphicsLayer {
                    scaleX = stampScale
                    scaleY = stampScale
                    alpha = overallAlpha
                    translationX = tremorDp.dp.toPx()
                    translationY = liftDp.dp.toPx()
                }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = spec.title,
                    style = if (spec.title.length > 12) {
                        MaterialTheme.typography.titleLarge
                    } else {
                        MaterialTheme.typography.headlineSmall
                    },
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = spec.subtitle.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = subtitleColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

enum class PlayerOutcomeBadge(val label: String) {
    WON("WON"),
    LOST("LOST"),
    DRAW("DRAW")
}

@Composable
fun TimerView(
    timeFlow: StateFlow<Long>,
    label: String,
    roleSuffix: String? = null,
    isActive: Boolean = false,
    showTimer: Boolean = true,
    outcomeBadge: PlayerOutcomeBadge? = null,
    capturedPieces: List<Piece> = emptyList(),
    materialAdvantage: Int = 0
) {
    val colors = LocalAppColors.current
    val showCapturedStrip = capturedPieces.isNotEmpty() || materialAdvantage > 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) colors.activeCardBorder else colors.cardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (showCapturedStrip) 8.dp else 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (showTimer || outcomeBadge != null) 10.dp else 0.dp)
            ) {
                if (roleSuffix != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = " • $roleSuffix",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showCapturedStrip) {
                    Spacer(modifier = Modifier.height(3.dp))
                    CapturedPiecesStrip(
                        capturedPieces = capturedPieces,
                        materialAdvantage = materialAdvantage
                    )
                }
            }
            if (showTimer) {
                val wholeSecondsFlow = remember(timeFlow) {
                    timeFlow.map { (it / 1000L).coerceAtLeast(0L) }.distinctUntilChanged()
                }
                val wholeSeconds by wholeSecondsFlow.collectAsState(
                    initial = (timeFlow.value / 1000L).coerceAtLeast(0L)
                )
                val minutes = wholeSeconds / 60L
                val seconds = wholeSeconds % 60L
                val timeString = String.format(Locale.US, "%02d:%02d", minutes, seconds)
                Text(
                    text = timeString,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) colors.accent else colors.textBody
                )
            } else if (outcomeBadge != null) {
                OutcomePill(outcome = outcomeBadge)
            }
        }
    }
}

@Composable
private fun OutcomePill(outcome: PlayerOutcomeBadge) {
    val colors = LocalAppColors.current
    val (bgColor, borderColor, textColor) = when (outcome) {
        PlayerOutcomeBadge.WON -> if (colors.isDark) {
            Triple(Color(0xFF133A2C), Color(0xFF34D399), Color(0xFF6EE7B7))
        } else {
            Triple(Color(0xFFDCFCE7), Color(0xFF16A34A), Color(0xFF14532D))
        }
        PlayerOutcomeBadge.LOST -> if (colors.isDark) {
            Triple(Color(0xFF3E1821), Color(0xFFF87171), Color(0xFFFCA5A5))
        } else {
            Triple(Color(0xFFFEE2E2), Color(0xFFDC2626), Color(0xFF7F1D1D))
        }
        PlayerOutcomeBadge.DRAW -> if (colors.isDark) {
            Triple(Color(0xFF1C2D5A), Color(0xFF7DD3FC), Color(0xFFBAE6FD))
        } else {
            Triple(Color(0xFFE0EBFF), Color(0xFF2848A8), Color(0xFF1E3A8A))
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Text(
            text = outcome.label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CapturedPiecesStrip(
    capturedPieces: List<Piece>,
    materialAdvantage: Int
) {
    val colors = LocalAppColors.current
    val groupedPieces = remember(capturedPieces) {
        if (capturedPieces.isEmpty()) {
            emptyList()
        } else {
            val groups = mutableListOf<List<Piece>>()
            var currentGroup = mutableListOf<Piece>()
            for (piece in capturedPieces) {
                if (currentGroup.isEmpty() || currentGroup.first().pieceType == piece.pieceType) {
                    currentGroup.add(piece)
                } else {
                    groups.add(currentGroup)
                    currentGroup = mutableListOf(piece)
                }
            }
            if (currentGroup.isNotEmpty()) groups.add(currentGroup)
            groups
        }
    }

    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (groupedPieces.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (colors.isDark) Color(0xFF93A8D6) else Color(0xFFDCE5F6))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                groupedPieces.forEach { group ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((-6).dp)
                    ) {
                        group.forEach { piece ->
                            PieceView(
                                piece = piece,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
        if (materialAdvantage > 0) {
            Text(
                text = "+$materialAdvantage",
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.accent
            )
        }
    }
}
