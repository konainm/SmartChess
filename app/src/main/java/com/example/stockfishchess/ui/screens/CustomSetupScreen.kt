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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.components.ChessBoard
import com.example.stockfishchess.ui.components.PieceView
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
    onFeedback: () -> Unit = {},
    onBack: () -> Unit = {},
    onStartGame: (fen: String, playerColor: Side, elo: Int) -> Unit
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    var board by rememberSaveable(stateSaver = BoardFenSaver) { mutableStateOf(Board().apply { clear() }) }
    var selectedPieceToPlace by rememberSaveable { mutableStateOf(Piece.WHITE_PAWN) }
    var sideToMove by rememberSaveable { mutableStateOf(Side.WHITE) }
    var isEngineNext by rememberSaveable { mutableStateOf(false) }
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
        val isWideLayout = maxWidth > maxHeight && maxWidth >= 560.dp

        if (isWideLayout) {
            val boardSize = minOf(maxHeight - 88.dp, maxWidth * 0.46f).coerceAtLeast(200.dp)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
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
                            onSquareClick = handleSquareClick,
                            onSquareLongClick = handleSquareLongClick,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CustomSetupControls(
                        whitePieces = whitePieces,
                        blackPieces = blackPieces,
                        selectedPieceToPlace = selectedPieceToPlace,
                        sideToMove = sideToMove,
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
                        onIsEngineNextChange = {
                            isEngineNext = it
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
                                val playerColor = if (isEngineNext) sideToMove.flip() else sideToMove
                                onStartGame(finalFen, playerColor, selectedElo.toInt())
                            }
                        }
                    )
                }
            }
        } else {
            val boardSize = minOf(maxWidth - 40.dp, 480.dp).coerceAtLeast(220.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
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
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(14.dp))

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
                            onSquareClick = handleSquareClick,
                            onSquareLongClick = handleSquareLongClick,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    CustomSetupControls(
                        whitePieces = whitePieces,
                        blackPieces = blackPieces,
                        selectedPieceToPlace = selectedPieceToPlace,
                        sideToMove = sideToMove,
                        isEngineNext = isEngineNext,
                        selectedElo = selectedElo,
                        onSelectPiece = { selectedPieceToPlace = it },
                        onSideToMoveChange = {
                            sideToMove = it
                            onFeedback()
                        },
                        onIsEngineNextChange = {
                            isEngineNext = it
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
                                val playerColor = if (isEngineNext) sideToMove.flip() else sideToMove
                                onStartGame(finalFen, playerColor, selectedElo.toInt())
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomSetupControls(
    whitePieces: List<Piece>,
    blackPieces: List<Piece>,
    selectedPieceToPlace: Piece,
    sideToMove: Side,
    isEngineNext: Boolean,
    selectedElo: Float,
    onSelectPiece: (Piece) -> Unit,
    onSideToMoveChange: (Side) -> Unit,
    onIsEngineNextChange: (Boolean) -> Unit,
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
        Column(
            modifier = Modifier.padding(14.dp),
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
                                .size(46.dp)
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
                            PieceView(piece = piece, modifier = Modifier.size(34.dp))
                        }
                    }
                }
                if (rowIdx == 0) Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Standalone Clear Board action button (above Turn Order card)
    val clearBg = if (colors.isDark) Color(0xFF2B1722) else Color(0xFFFEF2F2)
    val clearBorder = if (colors.isDark) Color(0x88F87171) else Color(0x99DC2626)
    val clearContent = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
    Surface(
        onClick = onClearBoard,
        shape = RoundedCornerShape(14.dp),
        color = clearBg,
        border = BorderStroke(1.dp, clearBorder),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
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
                color = clearContent
            )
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Side to Move Next",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Side.WHITE to "White", Side.BLACK to "Black").forEach { (side, label) ->
                        val isSelected = sideToMove == side
                        UniformToggleChip(
                            label = label,
                            isSelected = isSelected,
                            onClick = { onSideToMoveChange(side) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Who Moves Next",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "Human", true to "Engine").forEach { (engineFirst, label) ->
                        val isSelected = isEngineNext == engineFirst
                        UniformToggleChip(
                            label = label,
                            isSelected = isSelected,
                            onClick = { onIsEngineNextChange(engineFirst) }
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Engine Strength Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Engine Strength",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = formatStrengthLabel(selectedElo.roundToInt()),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.accent
                )
            }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Min", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Text("3650 (Max)", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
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
            .height(54.dp)
    ) {
        Text(
            text = "Start Game from Position",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun UniformToggleChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    Surface(
        modifier = Modifier
            .width(84.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) Color.White else colors.textBody,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
        }
    }
}
