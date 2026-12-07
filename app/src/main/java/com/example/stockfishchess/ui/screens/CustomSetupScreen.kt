package com.example.stockfishchess.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.ui.components.AdaptiveSliderHeader
import com.example.stockfishchess.ui.components.AdaptiveSliderRangeRow
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.components.ChessBoard
import com.example.stockfishchess.ui.components.PieceView
import com.example.stockfishchess.utils.BoardStyle
import com.example.stockfishchess.utils.DeviceInfo
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import kotlin.math.abs
import kotlin.math.roundToInt

private val ClearBoardTrashIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ClearBoardTrash",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(6f, 19f)
            curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f)
            horizontalLineTo(16f)
            curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f)
            verticalLineTo(7f)
            horizontalLineTo(6f)
            verticalLineTo(19f)
            close()
            moveTo(19f, 4f)
            horizontalLineTo(15.5f)
            lineTo(14.5f, 3f)
            horizontalLineTo(9.5f)
            lineTo(8.5f, 4f)
            horizontalLineTo(5f)
            verticalLineTo(6f)
            horizontalLineTo(19f)
            verticalLineTo(4f)
            close()
        }
    }.build()
}

private val FlipBoardIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "FlipBoard",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            // Up arrow (left)
            moveTo(9f, 3f)
            lineTo(5f, 7f)
            horizontalLineTo(8f)
            verticalLineTo(14f)
            horizontalLineTo(10f)
            verticalLineTo(7f)
            horizontalLineTo(13f)
            close()
            // Down arrow (right)
            moveTo(16f, 17f)
            verticalLineTo(10f)
            horizontalLineTo(14f)
            verticalLineTo(17f)
            horizontalLineTo(11f)
            lineTo(15f, 21f)
            lineTo(19f, 17f)
            close()
        }
    }.build()
}

private val BoardFenSaver = Saver<Board, String>(
    save = { board ->
        Square.entries
            .filter { it != Square.NONE }
            .joinToString(",") { sq -> board.getPiece(sq).name }
    },
    restore = { saved ->
        Board().apply {
            clear()
            val squares = Square.entries.filter { it != Square.NONE }
            val names = saved.split(",")
            if (names.size == squares.size) {
                for (i in squares.indices) {
                    val piece = runCatching { Piece.valueOf(names[i]) }.getOrDefault(Piece.NONE)
                    if (piece != Piece.NONE) {
                        setPiece(piece, squares[i])
                    }
                }
            }
        }
    }
)

internal fun updateSquarePiece(board: Board, square: Square, newPiece: Piece) {
    val existing = board.getPiece(square)
    if (existing != Piece.NONE) {
        board.unsetPiece(existing, square)
    }
    if (newPiece != Piece.NONE) {
        board.setPiece(newPiece, square)
    }
}

internal fun isSquareAdjacent(a: Square, b: Square): Boolean {
    if (a == Square.NONE || b == Square.NONE) return false
    return abs(a.file.ordinal - b.file.ordinal) <= 1 &&
        abs(a.rank.ordinal - b.rank.ordinal) <= 1
}

internal fun countPiecesOnBoard(board: Board, target: Piece): Int =
    Square.entries.count { it != Square.NONE && board.getPiece(it) == target }

internal fun validateKingPlacement(board: Board, pieceToPlace: Piece, targetSquare: Square): String? {
    if (pieceToPlace != Piece.WHITE_KING && pieceToPlace != Piece.BLACK_KING) return null

    if (countPiecesOnBoard(board, pieceToPlace) >= 1) {
        val colorName = if (pieceToPlace == Piece.WHITE_KING) "White" else "Black"
        return "Only one $colorName King is allowed on the board."
    }

    val oppositeKing = if (pieceToPlace == Piece.WHITE_KING) Piece.BLACK_KING else Piece.WHITE_KING
    val oppositeKingSq = Square.entries.firstOrNull {
        it != Square.NONE && board.getPiece(it) == oppositeKing
    }
    if (oppositeKingSq != null && isSquareAdjacent(targetSquare, oppositeKingSq)) {
        return "White and Black Kings cannot be placed adjacent to each other."
    }
    return null
}

internal fun buildCustomSetupFen(board: Board, sideToMove: Side): String {
    val fenParts = board.fen.split(" ").toMutableList()
    val placement = fenParts.getOrNull(0) ?: "8/8/8/8/8/8/8/8"
    val activeColor = if (sideToMove == Side.WHITE) "w" else "b"
    val fullMove = (fenParts.getOrNull(5)?.toIntOrNull() ?: 1).coerceAtLeast(1)
    return "$placement $activeColor - - 0 $fullMove"
}

internal fun validateStartPosition(board: Board, sideToMove: Side): String? =
    validateStartPositionAll(board, sideToMove).firstOrNull()

internal fun validateStartPositionAll(board: Board, sideToMove: Side): List<String> {
    val candidateFen = buildCustomSetupFen(board, sideToMove)
    return com.example.stockfishchess.game.FenValidator.validatePlayableStartPositionAll(candidateFen)
}

@Composable
fun CustomSetupScreen(
    boardStyle: BoardStyle = BoardStyle.GREEN,
    onFeedback: () -> Unit = {},
    onBack: () -> Unit = {},
    onStartGame: (fen: String, isEngineGame: Boolean, playerColor: Side, elo: Int) -> Unit
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    var board by rememberSaveable(stateSaver = BoardFenSaver) { mutableStateOf(Board().apply { clear() }) }
    var selectedPieceToPlace by rememberSaveable { mutableStateOf(Piece.WHITE_PAWN) }
    var sideToMove by rememberSaveable { mutableStateOf(Side.WHITE) }
    var isEngineGame by rememberSaveable { mutableStateOf(true) }
    var isEngineNext by rememberSaveable { mutableStateOf(false) }
    var isFlipped by rememberSaveable { mutableStateOf(false) }
    var selectedElo by rememberSaveable { mutableFloatStateOf(3650f) }
    var setupErrors by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }

    val whitePieces = listOf(
        Piece.WHITE_PAWN, Piece.WHITE_KNIGHT, Piece.WHITE_BISHOP,
        Piece.WHITE_ROOK, Piece.WHITE_QUEEN, Piece.WHITE_KING
    )
    val blackPieces = listOf(
        Piece.BLACK_PAWN, Piece.BLACK_KNIGHT, Piece.BLACK_BISHOP,
        Piece.BLACK_ROOK, Piece.BLACK_QUEEN, Piece.BLACK_KING
    )

    val handleSquareClick: (Square) -> Unit = { square ->
        val newBoard = board.clone()
        val existingPiece = newBoard.getPiece(square)
        if (existingPiece == selectedPieceToPlace) {
            updateSquarePiece(newBoard, square, Piece.NONE)
        } else {
            updateSquarePiece(newBoard, square, selectedPieceToPlace)
        }
        board = newBoard
        setupErrors = emptyList()
        onFeedback()
    }

    val handleSquareLongClick: (Square) -> Unit = { square ->
        val newBoard = board.clone()
        if (newBoard.getPiece(square) != Piece.NONE) {
            updateSquarePiece(newBoard, square, Piece.NONE)
            board = newBoard
            setupErrors = emptyList()
            onFeedback()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
    ) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        val isWideLayout = availableWidth > availableHeight && availableWidth >= 560.dp

        if (isWideLayout) {
            val needsFullScroll = availableHeight < 290.dp
            val boardSize = minOf(availableHeight - 88.dp, availableWidth * 0.50f, 560.dp).coerceAtLeast(180.dp)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (needsFullScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CustomSetupBoardSection(
                    board = board,
                    boardSize = boardSize,
                    isFlipped = isFlipped,
                    boardStyle = boardStyle,
                    onSquareClick = handleSquareClick,
                    onSquareLongClick = handleSquareLongClick
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (needsFullScroll) {
                                Modifier
                            } else {
                                Modifier
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppBackButtonRow(
                        onBack = {
                            onFeedback()
                            onBack()
                        }
                    )
                    Text(
                        text = "Custom Board Setup",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CustomSetupControls(
                        whitePieces = whitePieces,
                        blackPieces = blackPieces,
                        selectedPieceToPlace = selectedPieceToPlace,
                        sideToMove = sideToMove,
                        isEngineGame = isEngineGame,
                        isEngineNext = isEngineNext,
                        selectedElo = selectedElo,
                        onSelectPiece = {
                            selectedPieceToPlace = it
                            onFeedback()
                        },
                        onSideToMoveChange = {
                            sideToMove = it
                            onFeedback()
                        },
                        onIsEngineGameChange = {
                            isEngineGame = it
                            onFeedback()
                        },
                        onIsEngineNextChange = {
                            isEngineNext = it
                            onFeedback()
                        },
                        onFlipBoard = {
                            isFlipped = !isFlipped
                            onFeedback()
                        },
                        onClearBoard = {
                            board = Board().apply { clear() }
                            setupErrors = emptyList()
                            onFeedback()
                        },
                        onEloChange = { raw ->
                            val snapped = ((raw / 50f).roundToInt() * 50).coerceIn(500, 3650)
                            if (snapped != selectedElo.roundToInt()) {
                                selectedElo = snapped.toFloat()
                                onFeedback()
                            }
                        },
                        onStartClick = {
                            val errors = validateStartPositionAll(board, sideToMove)
                            if (errors.isNotEmpty()) {
                                setupErrors = errors
                                onFeedback()
                            } else {
                                val finalFen = buildCustomSetupFen(board, sideToMove)
                                val playerColor = if (isEngineGame && isEngineNext) sideToMove.flip() else sideToMove
                                onStartGame(finalFen, isEngineGame, playerColor, selectedElo.toInt())
                            }
                        }
                    )
                }
            }
        } else {
            val horizontalPadding = if (availableWidth < 360.dp) 12.dp else 16.dp
            val verticalPadding = if (availableHeight < 640.dp) 8.dp else 12.dp
            val boardMaxByHeight = if (availableHeight >= 560.dp) {
                (availableHeight - 300.dp).coerceAtLeast(200.dp)
            } else {
                (availableHeight * 0.56f).coerceAtLeast(190.dp)
            }
            val boardSize = minOf(availableWidth - (horizontalPadding * 2), boardMaxByHeight, 560.dp).coerceAtLeast(190.dp)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppBackButtonRow(
                        onBack = {
                            onFeedback()
                            onBack()
                        }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Custom Board Setup",
                        style = if (availableWidth < 360.dp) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.headlineSmall
                        },
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    CustomSetupBoardSection(
                        board = board,
                        boardSize = boardSize,
                        isFlipped = isFlipped,
                        boardStyle = boardStyle,
                        onSquareClick = handleSquareClick,
                        onSquareLongClick = handleSquareLongClick
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    CustomSetupControls(
                        whitePieces = whitePieces,
                        blackPieces = blackPieces,
                        selectedPieceToPlace = selectedPieceToPlace,
                        sideToMove = sideToMove,
                        isEngineGame = isEngineGame,
                        isEngineNext = isEngineNext,
                        selectedElo = selectedElo,
                        onSelectPiece = {
                            selectedPieceToPlace = it
                            onFeedback()
                        },
                        onSideToMoveChange = {
                            sideToMove = it
                            onFeedback()
                        },
                        onIsEngineGameChange = {
                            isEngineGame = it
                            onFeedback()
                        },
                        onIsEngineNextChange = {
                            isEngineNext = it
                            onFeedback()
                        },
                        onFlipBoard = {
                            isFlipped = !isFlipped
                            onFeedback()
                        },
                        onClearBoard = {
                            board = Board().apply { clear() }
                            setupErrors = emptyList()
                            onFeedback()
                        },
                        onEloChange = { raw ->
                            val snapped = ((raw / 50f).roundToInt() * 50).coerceIn(500, 3650)
                            if (snapped != selectedElo.roundToInt()) {
                                selectedElo = snapped.toFloat()
                                onFeedback()
                            }
                        },
                        onStartClick = {
                            val errors = validateStartPositionAll(board, sideToMove)
                            if (errors.isNotEmpty()) {
                                setupErrors = errors
                                onFeedback()
                            } else {
                                val finalFen = buildCustomSetupFen(board, sideToMove)
                                val playerColor = if (isEngineGame && isEngineNext) sideToMove.flip() else sideToMove
                                onStartGame(finalFen, isEngineGame, playerColor, selectedElo.toInt())
                            }
                        }
                    )
                }
            }
        }
    }

    if (setupErrors.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { setupErrors = emptyList() },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Invalid Board Setup", fontWeight = FontWeight.Bold) },
            text = {
                if (setupErrors.size == 1) {
                    Text(setupErrors.first())
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Please fix the following issues before starting:",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        setupErrors.forEach { issue ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accent,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Text(
                                    text = issue,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textBody,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = { setupErrors = emptyList() },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun CustomSetupBoardSection(
    board: Board,
    boardSize: Dp,
    isFlipped: Boolean,
    boardStyle: BoardStyle,
    onSquareClick: (Square) -> Unit,
    onSquareLongClick: (Square) -> Unit
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    val topSide = if (isFlipped) Side.WHITE else Side.BLACK
    val bottomSide = if (isFlipped) Side.BLACK else Side.WHITE

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        BoardSideBanner(
            side = topSide,
            modifier = Modifier.width(boardSize)
        )
        Box(
            modifier = Modifier
                .size(boardSize)
                .clip(RoundedCornerShape(12.dp))
                .border(2.dp, colors.boardBorder, RoundedCornerShape(12.dp))
        ) {
            ChessBoard(
                board = board,
                selectedSquare = null,
                showCheckHighlight = false,
                isFlipped = isFlipped,
                boardStyle = boardStyle,
                onSquareClick = onSquareClick,
                onSquareLongClick = onSquareLongClick,
                modifier = Modifier.fillMaxSize()
            )
        }
        BoardSideBanner(
            side = bottomSide,
            modifier = Modifier.width(boardSize)
        )
    }
}

@Composable
private fun BoardSideBanner(
    side: Side,
    modifier: Modifier = Modifier
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    val isWhite = side == Side.WHITE
    val sideLabel = if (isWhite) "White Side" else "Black Side"
    val swatchFill = if (isWhite) Color(0xFFF8FAFC) else Color(0xFF141821)
    val swatchBorder = if (isWhite) Color(0xFF475569) else Color(0xFF94A3B8)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = colors.cardBg,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(swatchFill)
                    .border(1.5.dp, swatchBorder, CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = sideLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomSetupControls(
    whitePieces: List<Piece>,
    blackPieces: List<Piece>,
    selectedPieceToPlace: Piece,
    sideToMove: Side,
    isEngineGame: Boolean,
    isEngineNext: Boolean,
    selectedElo: Float,
    onSelectPiece: (Piece) -> Unit,
    onSideToMoveChange: (Side) -> Unit,
    onIsEngineGameChange: (Boolean) -> Unit,
    onIsEngineNextChange: (Boolean) -> Unit,
    onFlipBoard: () -> Unit,
    onClearBoard: () -> Unit,
    onEloChange: (Float) -> Unit,
    onStartClick: () -> Unit
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current

    // Piece Picker Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            val tileSpacing = if (maxWidth < 260.dp) 4.dp else 6.dp
            val tileSize = ((maxWidth - tileSpacing * 5) / 6f).coerceIn(30.dp, 48.dp)
            val pieceSize = (tileSize * 0.74f).coerceAtLeast(22.dp)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                listOf(whitePieces, blackPieces).forEachIndexed { rowIdx, rowPieces ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        rowPieces.forEach { piece ->
                            val isSelected = selectedPieceToPlace == piece
                            Box(
                                modifier = Modifier
                                    .size(tileSize)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) Color(0xFFEBECD0) else Color(0xFF7B93C4))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) colors.activeCardBorder else Color(0x55B8D4FF),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectPiece(piece) },
                                contentAlignment = Alignment.Center
                            ) {
                                PieceView(piece = piece, modifier = Modifier.size(pieceSize))
                            }
                        }
                    }
                    if (rowIdx == 0) Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Standalone Flip Board & Clear Board action buttons (above Turn Order card)
    val flipBg = if (colors.isDark) Color(0xFF172542) else Color(0xFFEFF6FF)
    val flipBorder = if (colors.isDark) Color(0x8860A5FA) else Color(0x992563EB)
    val flipContent = if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)

    val clearBg = if (colors.isDark) Color(0xFF2B1722) else Color(0xFFFEF2F2)
    val clearBorder = if (colors.isDark) Color(0x88F87171) else Color(0x99DC2626)
    val clearContent = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackButtons = fontScale >= 1.45f || maxWidth < 250.dp
        val compactButtons = maxWidth < 280.dp
        val iconGap = if (compactButtons) 4.dp else 8.dp
        val actionLabelStyle = if (compactButtons) {
            MaterialTheme.typography.labelLarge
        } else {
            MaterialTheme.typography.titleSmall
        }
        if (stackButtons) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onFlipBoard,
                    shape = RoundedCornerShape(14.dp),
                    color = flipBg,
                    border = BorderStroke(1.dp, flipBorder),
                    shadowElevation = if (colors.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = FlipBoardIcon,
                            contentDescription = null,
                            tint = flipContent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Flip Board",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = flipContent,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Surface(
                    onClick = onClearBoard,
                    shape = RoundedCornerShape(14.dp),
                    color = clearBg,
                    border = BorderStroke(1.dp, clearBorder),
                    shadowElevation = if (colors.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ClearBoardTrashIcon,
                            contentDescription = null,
                            tint = clearContent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Clear Board",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = clearContent,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compactButtons) 8.dp else 10.dp)
            ) {
                Surface(
                    onClick = onFlipBoard,
                    shape = RoundedCornerShape(14.dp),
                    color = flipBg,
                    border = BorderStroke(1.dp, flipBorder),
                    shadowElevation = if (colors.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = FlipBoardIcon,
                            contentDescription = null,
                            tint = flipContent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(iconGap))
                        Text(
                            text = "Flip Board",
                            style = actionLabelStyle,
                            fontWeight = FontWeight.SemiBold,
                            color = flipContent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    onClick = onClearBoard,
                    shape = RoundedCornerShape(14.dp),
                    color = clearBg,
                    border = BorderStroke(1.dp, clearBorder),
                    shadowElevation = if (colors.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ClearBoardTrashIcon,
                            contentDescription = null,
                            tint = clearContent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(iconGap))
                        Text(
                            text = "Clear Board",
                            style = actionLabelStyle,
                            fontWeight = FontWeight.SemiBold,
                            color = clearContent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Turn Order Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            val stackOptions = fontScale >= 1.25f || maxWidth < 275.dp
            val chipWidth = if (maxWidth < 310.dp) 78.dp else 86.dp

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AdaptiveToggleRow(
                    label = "Side to Move Next",
                    stacked = stackOptions,
                    chipWidth = chipWidth,
                    options = listOf(
                        Triple("White", sideToMove == Side.WHITE) { onSideToMoveChange(Side.WHITE) },
                        Triple("Black", sideToMove == Side.BLACK) { onSideToMoveChange(Side.BLACK) }
                    )
                )

                AdaptiveToggleRow(
                    label = "Game Type",
                    stacked = stackOptions,
                    chipWidth = chipWidth,
                    options = listOf(
                        Triple("2 Player", !isEngineGame) { onIsEngineGameChange(false) },
                        Triple("Engine", isEngineGame) { onIsEngineGameChange(true) }
                    )
                )

                AdaptiveToggleRow(
                    label = "Who Moves Next",
                    stacked = stackOptions,
                    chipWidth = chipWidth,
                    enabled = isEngineGame,
                    options = listOf(
                        Triple("Human", !isEngineNext) { onIsEngineNextChange(false) },
                        Triple("Engine", isEngineNext) { onIsEngineNextChange(true) }
                    )
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Engine Strength Card
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (isEngineGame) 1f else 0.45f },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            AdaptiveSliderHeader(
                title = "Engine Strength",
                valueText = formatStrengthLabel(selectedElo.roundToInt())
            )
            val sliderColors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.progressActive,
                inactiveTrackColor = colors.chipUnselectedBg,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            )
            Slider(
                value = selectedElo,
                onValueChange = onEloChange,
                enabled = isEngineGame,
                valueRange = 500f..3650f,
                steps = 62,
                colors = sliderColors,
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        colors = sliderColors,
                        drawStopIndicator = null,
                        drawTick = { _, _ -> }
                    )
                }
            )
            AdaptiveSliderRangeRow(
                minLabel = "Min",
                maxLabel = "3650 (Max)"
            )
            Spacer(modifier = Modifier.height(8.dp))
            val context = LocalContext.current
            val hwInfo = remember { DeviceInfo.getHardwareInfo(context) }
            Text(
                text = "Processor: ${hwInfo.processorName}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.accent
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (hwInfo.ramGb > 0) "${hwInfo.cores} Cores • ${hwInfo.ramGb} GB RAM" else "${hwInfo.cores} Cores",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    ElevatedButton(
        onClick = onStartClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.elevatedButtonColors(
            containerColor = colors.buttonPrimaryBg,
            contentColor = Color.White
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
    ) {
        Text(
            text = "Start Game from Position",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AdaptiveToggleRow(
    label: String,
    stacked: Boolean,
    chipWidth: Dp,
    enabled: Boolean = true,
    options: List<Triple<String, Boolean, () -> Unit>>
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    val labelColor = if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.55f)
    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = labelColor
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (optionLabel, isSelected, onClick) ->
                    UniformToggleChip(
                        label = optionLabel,
                        isSelected = isSelected,
                        enabled = enabled,
                        onClick = onClick,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (optionLabel, isSelected, onClick) ->
                    UniformToggleChip(
                        label = optionLabel,
                        isSelected = isSelected,
                        enabled = enabled,
                        onClick = onClick,
                        modifier = Modifier.width(chipWidth)
                    )
                }
            }
        }
    }
}

@Composable
private fun UniformToggleChip(
    label: String,
    isSelected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    val containerColor = when {
        !enabled -> colors.chipUnselectedBg.copy(alpha = 0.5f)
        isSelected -> colors.chipSelectedBg
        else -> colors.chipUnselectedBg
    }
    val borderColor = when {
        !enabled -> colors.chipUnselectedBorder.copy(alpha = 0.45f)
        isSelected -> colors.chipSelectedBorder
        else -> colors.chipUnselectedBorder
    }
    val contentColor = when {
        !enabled -> colors.textSecondary.copy(alpha = 0.55f)
        isSelected -> Color.White
        else -> colors.textBody
    }
    Surface(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (enabled && isSelected) 1.5.dp else 1.dp,
            color = borderColor
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (enabled && isSelected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
        }
    }
}
