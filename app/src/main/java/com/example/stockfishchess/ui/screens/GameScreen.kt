package com.example.stockfishchess.ui.screens

import android.os.Process
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.GameViewModel
import com.example.stockfishchess.ui.components.ChessBoard
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Rank
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GameScreen(
    viewModel: GameViewModel,
    isEngineThinking: Boolean = false,
    showCpuUsage: Boolean = true,
    boardStyle: com.example.stockfishchess.utils.BoardStyle = com.example.stockfishchess.utils.BoardStyle.GREEN,
    onBackToMenu: () -> Unit,
    onMoveMade: () -> Unit,
    onNavigationOrUndo: () -> Unit = {},
    onResignConfirmed: () -> Unit = {},
    onHintRequested: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    val whiteTime by viewModel.timerManager.whiteTimeMs.collectAsState()
    val blackTime by viewModel.timerManager.blackTimeMs.collectAsState()
    val isGameOver by viewModel.isGameOver.collectAsState()
    val gameOverMessage by viewModel.gameOverMessage.collectAsState()
    val gameMode by viewModel.gameMode.collectAsState()
    val playerSide by viewModel.playerSide.collectAsState()

    val displayedBoard by viewModel.displayedBoard.collectAsState()
    val moveHistory by viewModel.moveHistory.collectAsState()
    val currentViewIndex by viewModel.currentViewIndex.collectAsState()
    val pieceOrientationIn2P by viewModel.pieceOrientationIn2P.collectAsState()
    val hintMove by viewModel.hintMove.collectAsState()
    val allowHints by viewModel.allowHints.collectAsState()

    var selectedSquare by rememberSaveable { mutableStateOf<Square?>(null) }
    var showExitConfirmationDialog by rememberSaveable { mutableStateOf(false) }
    var showResignConfirmationDialog by rememberSaveable { mutableStateOf(false) }

    val defaultFlipped = gameMode == GameMode.ONE_PLAYER && playerSide == Side.BLACK
    var isFlipped by rememberSaveable(defaultFlipped) { mutableStateOf(defaultFlipped) }

    val isCheckmate = isGameOver && gameOverMessage.startsWith("Checkmate")
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(isCheckmate, gameOverMessage) {
        if (isCheckmate) {
            val result = snackbarHostState.showSnackbar(
                message = "🎉 $gameOverMessage",
                actionLabel = "Menu",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                onBackToMenu()
            }
        } else {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    BackHandler(enabled = !isGameOver) {
        showExitConfirmationDialog = true
    }

    val engineElo by viewModel.engineElo.collectAsState()
    val engineTitle = if (engineElo >= 3650) {
        "Engine (3650 ELO)"
    } else {
        "Engine (${formatStrengthLabel(engineElo)})"
    }
    val blackLabel = if (gameMode == GameMode.ONE_PLAYER && playerSide == Side.WHITE) engineTitle else "Black"
    val whiteLabel = if (gameMode == GameMode.ONE_PLAYER && playerSide == Side.BLACK) engineTitle else "White"
    val isPlayersTurn = gameMode != GameMode.ONE_PLAYER || displayedBoard.sideToMove == playerSide

    val listState = rememberLazyListState()
    val movePairs = moveHistory.chunked(2)

    val cpuCores = remember { Runtime.getRuntime().availableProcessors().coerceAtLeast(1) }
    var cpuUsageFraction by remember { mutableFloatStateOf(0f) }
    val animatedCpuFraction by animateFloatAsState(
        targetValue = cpuUsageFraction,
        animationSpec = tween(durationMillis = 220),
        label = "cpuUsage"
    )

    LaunchedEffect(gameMode, showCpuUsage) {
        if (gameMode == GameMode.ONE_PLAYER && showCpuUsage) {
            var prevCpuMs = Process.getElapsedCpuTime()
            var prevWallMs = SystemClock.elapsedRealtime()
            while (true) {
                delay(250L)
                val nowCpuMs = Process.getElapsedCpuTime()
                val nowWallMs = SystemClock.elapsedRealtime()
                val deltaCpu = (nowCpuMs - prevCpuMs).coerceAtLeast(0L)
                val deltaWall = (nowWallMs - prevWallMs).coerceAtLeast(1L)
                cpuUsageFraction = (deltaCpu.toFloat() / (deltaWall * cpuCores)).coerceIn(0f, 1f)
                prevCpuMs = nowCpuMs
                prevWallMs = nowWallMs
            }
        } else {
            cpuUsageFraction = 0f
        }
    }

    LaunchedEffect(movePairs.size) {
        if (movePairs.isNotEmpty()) {
            listState.animateScrollToItem(movePairs.lastIndex)
        }
    }

    val isInCheck = remember(displayedBoard.fen) {
        displayedBoard.getKingSquare(displayedBoard.sideToMove) != Square.NONE &&
            displayedBoard.isKingAttacked
    }
    val statusText = when {
        isCheckmate -> gameOverMessage
        isEngineThinking -> "Engine is thinking..."
        isInCheck && !isGameOver -> "${displayedBoard.sideToMove.name.lowercase().replaceFirstChar { it.uppercase() }} to move • Check!"
        else -> "${displayedBoard.sideToMove.name.lowercase().replaceFirstChar { it.uppercase() }} to move"
    }

    val lastMove = if (currentViewIndex > 0) moveHistory.getOrNull(currentViewIndex - 1) else null
    val legalTargetSquares = remember(displayedBoard, selectedSquare, isPlayersTurn, isEngineThinking) {
        if (isPlayersTurn && !isEngineThinking && selectedSquare != null) {
            viewModel.getLegalTargets(selectedSquare)
        } else {
            emptySet()
        }
    }

    val onSquareClick: (Square) -> Unit = { square ->
        if (isPlayersTurn && !isEngineThinking) {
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
                val move = if (isPromotion) {
                    val promoPiece = if (displayedBoard.sideToMove == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
                    Move(fromSq, square, promoPiece)
                } else {
                    Move(fromSq, square)
                }
                if (viewModel.makeMove(move)) {
                    onMoveMade()
                }
                selectedSquare = null
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.backgroundBrush)
    ) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        val isWideLayout = availableWidth > availableHeight && availableWidth >= 560.dp

        if (isWideLayout) {
            val needsFullScroll = availableHeight < 250.dp
            val boardSize = minOf(availableHeight - 24.dp, availableWidth * 0.50f).coerceAtLeast(200.dp)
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
                        selectedSquare = selectedSquare,
                        lastMove = lastMove,
                        hintMove = hintMove,
                        moveIndex = currentViewIndex,
                        legalTargetSquares = legalTargetSquares,
                        pieceOrientation = if (gameMode == GameMode.TWO_PLAYER) pieceOrientationIn2P else BoardPieceOrientation.FACE_WHITE,
                        isFlipped = isFlipped,
                        onSquareClick = onSquareClick,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                val canFitRightPaneWithoutScroll = availableHeight >= 390.dp
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (canFitRightPaneWithoutScroll) {
                                Modifier.fillMaxHeight()
                            } else {
                                Modifier.verticalScroll(rememberScrollState())
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TimerView(
                        timeMs = blackTime,
                        label = blackLabel,
                        isActive = !isGameOver && displayedBoard.sideToMove == Side.BLACK
                    )

                    if (gameMode == GameMode.ONE_PLAYER && showCpuUsage) {
                        Spacer(modifier = Modifier.height(6.dp))
                        EngineCpuBar(
                            cpuCores = cpuCores,
                            animatedCpuFraction = animatedCpuFraction
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TurnStatusText(
                        statusText = statusText,
                        isCheckmate = isCheckmate,
                        isInCheck = isInCheck && !isGameOver,
                        isEngineThinking = isEngineThinking
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    TimerView(
                        timeMs = whiteTime,
                        label = whiteLabel,
                        isActive = !isGameOver && displayedBoard.sideToMove == Side.WHITE
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    GameControlRow(
                        currentViewIndex = currentViewIndex,
                        moveHistorySize = moveHistory.size,
                        isEngineThinking = isEngineThinking,
                        isGameOver = isGameOver,
                        onNavigate = { target ->
                            selectedSquare = null
                            viewModel.navigateToMove(target)
                            onNavigationOrUndo()
                        },
                        onUndo = {
                            selectedSquare = null
                            viewModel.undoMove()
                            onNavigationOrUndo()
                        },
                        onResign = {
                            onNavigationOrUndo()
                            showResignConfirmationDialog = true
                        },
                        onFlipBoard = {
                            isFlipped = !isFlipped
                            onNavigationOrUndo()
                        },
                        allowHints = allowHints,
                        onHint = {
                            onHintRequested()
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    MoveHistoryCard(
                        movePairs = movePairs,
                        currentViewIndex = currentViewIndex,
                        listState = listState,
                        modifier = if (canFitRightPaneWithoutScroll) {
                            Modifier.weight(1f).fillMaxWidth()
                        } else {
                            Modifier.height(160.dp).fillMaxWidth()
                        }
                    )
                }
            }
        } else {
            val canFitPortraitWithoutScroll = maxHeight >= 560.dp
            val boardMaxByHeight = if (canFitPortraitWithoutScroll) {
                (maxHeight - 310.dp).coerceAtLeast(200.dp)
            } else {
                (maxHeight * 0.65f).coerceAtLeast(220.dp)
            }
            val boardSize = minOf(maxWidth - 32.dp, boardMaxByHeight, 560.dp).coerceAtLeast(200.dp)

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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TimerView(
                        timeMs = blackTime,
                        label = blackLabel,
                        isActive = !isGameOver && displayedBoard.sideToMove == Side.BLACK
                    )

                    if (gameMode == GameMode.ONE_PLAYER && showCpuUsage) {
                        Spacer(modifier = Modifier.height(6.dp))
                        EngineCpuBar(
                            cpuCores = cpuCores,
                            animatedCpuFraction = animatedCpuFraction
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TurnStatusText(
                        statusText = statusText,
                        isCheckmate = isCheckmate,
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
                            selectedSquare = selectedSquare,
                            lastMove = lastMove,
                            hintMove = hintMove,
                            moveIndex = currentViewIndex,
                            legalTargetSquares = legalTargetSquares,
                            pieceOrientation = if (gameMode == GameMode.TWO_PLAYER) pieceOrientationIn2P else BoardPieceOrientation.FACE_WHITE,
                            isFlipped = isFlipped,
                            boardStyle = boardStyle,
                            onSquareClick = onSquareClick,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TimerView(
                        timeMs = whiteTime,
                        label = whiteLabel,
                        isActive = !isGameOver && displayedBoard.sideToMove == Side.WHITE
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    GameControlRow(
                        currentViewIndex = currentViewIndex,
                        moveHistorySize = moveHistory.size,
                        isEngineThinking = isEngineThinking,
                        isGameOver = isGameOver,
                        onNavigate = { target ->
                            selectedSquare = null
                            viewModel.navigateToMove(target)
                            onNavigationOrUndo()
                        },
                        onUndo = {
                            selectedSquare = null
                            viewModel.undoMove()
                            onNavigationOrUndo()
                        },
                        onResign = {
                            onNavigationOrUndo()
                            showResignConfirmationDialog = true
                        },
                        onFlipBoard = {
                            isFlipped = !isFlipped
                            onNavigationOrUndo()
                        },
                        allowHints = allowHints,
                        onHint = {
                            onHintRequested()
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    MoveHistoryCard(
                        movePairs = movePairs,
                        currentViewIndex = currentViewIndex,
                        listState = listState,
                        modifier = if (canFitPortraitWithoutScroll) {
                            Modifier.weight(1f).fillMaxWidth()
                        } else {
                            Modifier.height(170.dp).fillMaxWidth()
                        }
                    )
                }
            }
        }

        if (isCheckmate) {
            PartyPopperOverlay()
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

    if (showResignConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showResignConfirmationDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Resign Game?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to resign? This will reset the board for a new game.") },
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
                    Text("Resign")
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
            text = { Text("Your current game progress will be lost. Are you sure you want to go back?") },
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

    if (isGameOver && !isCheckmate) {
        AlertDialog(
            onDismissRequest = { },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Game Over", fontWeight = FontWeight.Bold) },
            text = { Text(gameOverMessage) },
            confirmButton = {
                ElevatedButton(
                    onClick = onBackToMenu,
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("Back to Menu")
                }
            }
        )
    }
}

@Composable
private fun EngineCpuBar(
    cpuCores: Int,
    animatedCpuFraction: Float
) {
    val colors = LocalAppColors.current
    val cpuPercent = (animatedCpuFraction * 100f).roundToInt().coerceIn(0, 100)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Engine CPU Load ($cpuCores cores)",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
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
            progress = { animatedCpuFraction },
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
    Text(
        text = statusText,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (isEngineThinking || isInCheck || isCheckmate) FontWeight.SemiBold else FontWeight.Medium,
        color = when {
            isCheckmate -> colors.accent
            isInCheck -> Color(0xFFFF5252)
            isEngineThinking -> colors.accent
            else -> colors.textBody
        }
    )
}

@Composable
private fun GameControlRow(
    currentViewIndex: Int,
    moveHistorySize: Int,
    isEngineThinking: Boolean,
    isGameOver: Boolean,
    onNavigate: (Int) -> Unit,
    onUndo: () -> Unit,
    onResign: () -> Unit,
    onFlipBoard: () -> Unit,
    allowHints: Boolean,
    onHint: () -> Unit
) {
    val colors = LocalAppColors.current
    val controlButtonColors = ButtonDefaults.elevatedButtonColors(
        containerColor = colors.buttonPrimaryBg,
        contentColor = Color.White,
        disabledContainerColor = colors.buttonDisabledBg,
        disabledContentColor = colors.buttonDisabledText
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ElevatedButton(
            onClick = { onNavigate(0) },
            enabled = currentViewIndex > 0,
            shape = RoundedCornerShape(12.dp),
            colors = controlButtonColors,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            modifier = Modifier.weight(0.85f)
        ) { Text("|<", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

        ElevatedButton(
            onClick = { onNavigate(currentViewIndex - 1) },
            enabled = currentViewIndex > 0,
            shape = RoundedCornerShape(12.dp),
            colors = controlButtonColors,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            modifier = Modifier.weight(0.85f)
        ) { Text("<", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

        ElevatedButton(
            onClick = { onNavigate(currentViewIndex + 1) },
            enabled = currentViewIndex < moveHistorySize,
            shape = RoundedCornerShape(12.dp),
            colors = controlButtonColors,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            modifier = Modifier.weight(0.85f)
        ) { Text(">", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

        ElevatedButton(
            onClick = { onNavigate(moveHistorySize) },
            enabled = currentViewIndex < moveHistorySize,
            shape = RoundedCornerShape(12.dp),
            colors = controlButtonColors,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            modifier = Modifier.weight(0.85f)
        ) { Text(">|", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

        ElevatedButton(
            onClick = onUndo,
            enabled = moveHistorySize > 0 && !isEngineThinking,
            shape = RoundedCornerShape(12.dp),
            colors = controlButtonColors,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            modifier = Modifier.weight(1.15f)
        ) { Text("Undo", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }

        if (allowHints) {
            ElevatedButton(
                onClick = onHint,
                enabled = !isEngineThinking && !isGameOver,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = colors.chipSelectedBg,
                    contentColor = Color.White,
                    disabledContainerColor = colors.buttonDisabledBg,
                    disabledContentColor = colors.buttonDisabledText
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Hint", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
        }

        ElevatedButton(
            onClick = onFlipBoard,
            shape = RoundedCornerShape(12.dp),
            colors = controlButtonColors,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f)
        ) { Text("Flip", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }

        ElevatedButton(
            onClick = onResign,
            enabled = !isGameOver,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.elevatedButtonColors(
                containerColor = Color(0xFFB3261E),
                contentColor = Color.White,
                disabledContainerColor = colors.buttonDisabledBg,
                disabledContentColor = colors.buttonDisabledText
            ),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            modifier = Modifier.weight(1.35f)
        ) { Text("Resign", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
    }
}

@Composable
private fun MoveHistoryCard(
    movePairs: List<List<Move>>,
    currentViewIndex: Int,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Text(
                    text = "#",
                    color = colors.accent,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(36.dp)
                )
                Text(
                    text = "White",
                    color = colors.accent,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Black",
                    color = colors.accent,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = colors.divider)
            Spacer(modifier = Modifier.height(4.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(movePairs) { index, pair ->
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
                            modifier = Modifier.width(36.dp)
                        )

                        val isWhiteCurrent = currentViewIndex == index * 2 + 1
                        Text(
                            text = pair[0].toString(),
                            color = colors.textPrimary,
                            fontWeight = if (isWhiteCurrent) FontWeight.Bold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isWhiteCurrent) colors.moveHighlightBg else Color.Transparent)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )

                        if (pair.size > 1) {
                            val isBlackCurrent = currentViewIndex == index * 2 + 2
                            Text(
                                text = pair[1].toString(),
                                color = colors.textPrimary,
                                fontWeight = if (isBlackCurrent) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isBlackCurrent) colors.moveHighlightBg else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private data class ConfettiPiece(
    val fromLeft: Boolean,
    val vxFactor: Float,
    val vyFactor: Float,
    val spinDeg: Float,
    val widthDp: Float,
    val heightDp: Float,
    val color: Color
)

@Composable
private fun PartyPopperOverlay() {
    val progress = remember { Animatable(0f) }
    val palette = remember {
        listOf(
            Color(0xFF8CF0FF),
            Color(0xFFFFD54F),
            Color(0xFFBA68C8),
            Color(0xFFFF6E6E),
            Color(0xFF69F0AE),
            Color(0xFF4F7EFF)
        )
    }
    val pieces = remember {
        val rng = kotlin.random.Random(42)
        List(44) { idx ->
            val fromLeft = idx % 2 == 0
            ConfettiPiece(
                fromLeft = fromLeft,
                vxFactor = (0.18f + rng.nextFloat() * 0.65f) * if (fromLeft) 1f else -1f,
                vyFactor = -(0.65f + rng.nextFloat() * 0.55f),
                spinDeg = (rng.nextFloat() - 0.5f) * 720f,
                widthDp = 6f + rng.nextFloat() * 6f,
                heightDp = 10f + rng.nextFloat() * 8f,
                color = palette[idx % palette.size]
            )
        }
    }

    LaunchedEffect(Unit) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1250, easing = LinearEasing)
        )
    }

    val t = progress.value
    if (t < 1f) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val alpha = if (t > 0.7f) ((1f - t) / 0.3f).coerceIn(0f, 1f) else 1f
            val gravity = size.height * 1.15f
            val startY = size.height * 0.72f

            pieces.forEach { p ->
                val startX = if (p.fromLeft) size.width * 0.08f else size.width * 0.92f
                val x = startX + p.vxFactor * size.width * t
                val y = startY + p.vyFactor * size.height * t + 0.5f * gravity * t * t
                val angle = p.spinDeg * t
                val wPx = p.widthDp.dp.toPx()
                val hPx = p.heightDp.dp.toPx()
                rotate(degrees = angle, pivot = Offset(x, y)) {
                    drawRect(
                        color = p.color.copy(alpha = alpha),
                        topLeft = Offset(x - wPx / 2f, y - hPx / 2f),
                        size = Size(wPx, hPx)
                    )
                }
            }
        }
    }
}

@Composable
fun TimerView(timeMs: Long, label: String, isActive: Boolean = false, showTimer: Boolean = true) {
    val colors = LocalAppColors.current
    val minutes = timeMs / 60000
    val seconds = (timeMs % 60000) / 1000
    val timeString = String.format(Locale.US, "%02d:%02d", minutes, seconds)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) colors.activeCardBorder else colors.cardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            if (showTimer) {
                Text(
                    text = timeString,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) colors.accent else colors.textBody
                )
            }
        }
    }
}
