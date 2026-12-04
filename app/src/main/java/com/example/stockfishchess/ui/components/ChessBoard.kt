package com.example.stockfishchess.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.R
import com.example.stockfishchess.game.BoardPieceOrientation
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlin.math.roundToInt

@Composable
fun ChessBoard(
    board: Board,
    onSquareClick: (Square) -> Unit,
    modifier: Modifier = Modifier,
    onSquareLongClick: ((Square) -> Unit)? = null,
    selectedSquare: Square? = null,
    lastMove: Move? = null,
    hintMove: Move? = null,
    moveIndex: Int = 0,
    legalTargetSquares: Set<Square> = emptySet(),
    pieceOrientation: BoardPieceOrientation = BoardPieceOrientation.FACE_WHITE,
    showCheckHighlight: Boolean = true,
    isFlipped: Boolean = false,
    boardStyle: com.example.stockfishchess.utils.BoardStyle = com.example.stockfishchess.utils.BoardStyle.GREEN
) {
    val lightColor = Color(boardStyle.lightColor)
    val darkColor = Color(boardStyle.darkColor)
    val selectedHighlight = Color(0x884EE2FF)
    val checkHighlight = Color(0xFFD32F2F)
    val checkBorder = Color(0xFFFF8A80)
    val lastMoveLightHighlight = Color(0xFFF6F669)
    val lastMoveDarkHighlight = Color(0xFFBACA2B)
    val hintHighlight = Color(0x66FF9800)

    val checkedKingSquare = remember(board.fen, showCheckHighlight) {
        if (showCheckHighlight) {
            val kingSq = board.getKingSquare(board.sideToMove)
            if (kingSq != Square.NONE && board.isKingAttacked) kingSq else null
        } else {
            null
        }
    }

    val moveProgress = remember { Animatable(1f) }
    var animatingMove by remember { mutableStateOf<Move?>(null) }
    var animatingPiece by remember { mutableStateOf(Piece.NONE) }
    var lastAnimatedKey by remember { mutableStateOf<String?>(null) }
    var lastSeenMoveIndex by remember { mutableIntStateOf(moveIndex) }

    val currentMoveKey = if (lastMove != null) "${board.fen}|$lastMove|$moveIndex" else null
    val pendingMovePiece = if (lastMove != null && lastMove.to != Square.NONE) board.getPiece(lastMove.to) else Piece.NONE
    val shouldStartAnimation = currentMoveKey != null &&
        currentMoveKey != lastAnimatedKey &&
        moveIndex > lastSeenMoveIndex &&
        lastMove != null &&
        lastMove.from != Square.NONE &&
        lastMove.to != Square.NONE &&
        pendingMovePiece != Piece.NONE

    val activeAnimMove = if (shouldStartAnimation) lastMove else animatingMove
    val activeAnimPiece = if (shouldStartAnimation) pendingMovePiece else animatingPiece
    val activeProgress = if (shouldStartAnimation) 0f else moveProgress.value
    val isAnimating = activeAnimMove != null && activeAnimPiece != Piece.NONE && activeProgress < 1f

    LaunchedEffect(currentMoveKey, moveIndex) {
        val prevIndex = lastSeenMoveIndex
        lastSeenMoveIndex = moveIndex

        if (currentMoveKey != null &&
            currentMoveKey != lastAnimatedKey &&
            moveIndex > prevIndex &&
            lastMove != null &&
            lastMove.from != Square.NONE &&
            lastMove.to != Square.NONE &&
            pendingMovePiece != Piece.NONE
        ) {
            lastAnimatedKey = currentMoveKey
            animatingMove = lastMove
            animatingPiece = pendingMovePiece
            moveProgress.snapTo(0f)
            moveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
            animatingMove = null
        } else {
            lastAnimatedKey = currentMoveKey
            animatingMove = null
            moveProgress.snapTo(1f)
        }
    }

    BoxWithConstraints(modifier = modifier.aspectRatio(1f)) {
        val density = LocalDensity.current
        val squareSizePx = with(density) { (maxWidth / 8f).toPx() }
        val squareSizeDp = maxWidth / 8f

        val ranks = if (isFlipped) 1..8 else 8 downTo 1
        val files = if (isFlipped) 8 downTo 1 else 1..8

        Column(modifier = Modifier.fillMaxSize()) {
            for (rank in ranks) {
                Row(modifier = Modifier.weight(1f)) {
                    for (file in files) {
                        val isLight = (rank + file) % 2 != 0
                        val baseColor = if (isLight) lightColor else darkColor
                        val labelColor = if (isLight) darkColor else lightColor

                        val squareName = "${(file + 96).toChar()}$rank"
                        val square = Square.valueOf(squareName.uppercase())

                        val piece = board.getPiece(square)
                        val isSelected = square == selectedSquare
                        val isCheckedKing = square == checkedKingSquare
                        val isLastMoveSquare = lastMove != null && (square == lastMove.from || square == lastMove.to)
                        val isLastMoveTarget = lastMove != null && square == lastMove.to
                        val isHintSquare = hintMove != null && (square == hintMove.from || square == hintMove.to)
                        val isLegalTarget = square in legalTargetSquares

                        val squareColor = when {
                            isSelected -> selectedHighlight
                            isCheckedKing -> checkHighlight
                            isLastMoveSquare -> if (isLight) lastMoveLightHighlight else lastMoveDarkHighlight
                            else -> baseColor
                        }

                        val hideForAnimation = isAnimating && square == activeAnimMove?.to

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(squareColor)
                                .then(
                                    when {
                                        isCheckedKing -> Modifier.border(2.5.dp, checkBorder)
                                        isLastMoveTarget -> Modifier.border(1.5.dp, Color(0xCCFFEE58))
                                        else -> Modifier
                                    }
                                )
                                .then(
                                    if (onSquareLongClick != null) {
                                        Modifier.combinedClickable(
                                            onClick = { onSquareClick(square) },
                                            onLongClick = { onSquareLongClick(square) }
                                        )
                                    } else {
                                        Modifier.clickable { onSquareClick(square) }
                                    }
                                )
                        ) {
                            if (isHintSquare) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(hintHighlight)
                                        .border(2.5.dp, Color(0xCCFF9800))
                                )
                            }
                            if (piece != Piece.NONE && !hideForAnimation) {
                                val shouldRotate = shouldRotatePiece(piece, pieceOrientation)
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PieceView(
                                        piece = piece,
                                        modifier = Modifier
                                            .fillMaxSize(0.84f)
                                            .graphicsLayer {
                                                rotationZ = if (shouldRotate) 180f else 0f
                                            }
                                    )
                                }
                            }

                            if (isLegalTarget) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (piece == Piece.NONE) {
                                        drawCircle(
                                            color = Color(0x55141E3C),
                                            radius = size.minDimension * 0.16f
                                        )
                                    } else {
                                        drawCircle(
                                            color = Color(0x77141E3C),
                                            radius = size.minDimension * 0.44f,
                                            style = Stroke(width = size.minDimension * 0.09f)
                                        )
                                    }
                                }
                            }

                            val isLeftEdge = if (isFlipped) file == 8 else file == 1
                            if (isLeftEdge) {
                                Text(
                                    text = rank.toString(),
                                    color = labelColor,
                                    fontSize = 10.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .padding(start = 3.dp, top = 2.dp)
                                        .align(Alignment.TopStart)
                                )
                            }

                            val isBottomEdge = if (isFlipped) rank == 8 else rank == 1
                            if (isBottomEdge) {
                                Text(
                                    text = (file + 96).toChar().toString(),
                                    color = labelColor,
                                    fontSize = 10.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .padding(end = 3.dp, bottom = 2.dp)
                                        .align(Alignment.BottomEnd)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smooth sliding piece overlay for the active move animation
        if (isAnimating && activeAnimMove != null) {
            val fromCol = if (isFlipped) 7 - activeAnimMove.from.file.ordinal else activeAnimMove.from.file.ordinal
            val fromRow = if (isFlipped) activeAnimMove.from.rank.ordinal else 7 - activeAnimMove.from.rank.ordinal
            val toCol = if (isFlipped) 7 - activeAnimMove.to.file.ordinal else activeAnimMove.to.file.ordinal
            val toRow = if (isFlipped) activeAnimMove.to.rank.ordinal else 7 - activeAnimMove.to.rank.ordinal

            val currentX = (fromCol + (toCol - fromCol) * activeProgress) * squareSizePx
            val currentY = (fromRow + (toRow - fromRow) * activeProgress) * squareSizePx

            val shouldRotateAnim = shouldRotatePiece(activeAnimPiece, pieceOrientation)
            Box(
                modifier = Modifier
                    .size(squareSizeDp)
                    .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) },
                contentAlignment = Alignment.Center
            ) {
                PieceView(
                    piece = activeAnimPiece,
                    modifier = Modifier
                        .fillMaxSize(0.84f)
                        .graphicsLayer {
                            rotationZ = if (shouldRotateAnim) 180f else 0f
                        }
                )
            }
        }
    }
}

private fun shouldRotatePiece(piece: Piece, orientation: BoardPieceOrientation): Boolean {
    return when (orientation) {
        BoardPieceOrientation.FACE_WHITE -> false
        BoardPieceOrientation.FACE_TO_FACE -> piece.name.startsWith("BLACK")
        BoardPieceOrientation.FACE_BLACK -> true
    }
}

@Composable
fun PieceView(piece: Piece, modifier: Modifier = Modifier.fillMaxSize(0.84f)) {
    val drawableRes = when (piece) {
        Piece.WHITE_PAWN -> R.drawable.piece_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_wb
        Piece.WHITE_ROOK -> R.drawable.piece_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_wq
        Piece.WHITE_KING -> R.drawable.piece_wk
        Piece.BLACK_PAWN -> R.drawable.piece_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_bb
        Piece.BLACK_ROOK -> R.drawable.piece_br
        Piece.BLACK_QUEEN -> R.drawable.piece_bq
        Piece.BLACK_KING -> R.drawable.piece_bk
        else -> null
    }

    if (drawableRes != null) {
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = piece.name,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    }
}
