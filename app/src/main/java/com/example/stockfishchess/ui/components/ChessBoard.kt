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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.R
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move

private val FILE_LABELS = arrayOf("a", "b", "c", "d", "e", "f", "g", "h")
private val RANK_LABELS = arrayOf("1", "2", "3", "4", "5", "6", "7", "8")

// Precomputed 8x8 lookup table indexed by [rank - 1][file - 1] (zero per-frame allocations)
private val SQUARES_BY_RANK_FILE: Array<Array<Square>> = Array(8) { rankIdx ->
    Array(8) { fileIdx ->
        Square.valueOf("${FILE_LABELS[fileIdx].uppercase()}${RANK_LABELS[rankIdx]}")
    }
}

@Composable
fun ChessBoard(
    board: Board,
    onSquareClick: (Square) -> Unit,
    modifier: Modifier = Modifier,
    onSquareLongClick: ((Square) -> Unit)? = null,
    boardFen: String? = null,
    selectedSquare: Square? = null,
    lastMove: Move? = null,
    hintMove: Move? = null,
    preMove: Move? = null,
    isPreMoveSelection: Boolean = false,
    moveIndex: Int = 0,
    moveClassification: MoveClassification? = null,
    isForcedMove: Boolean = false,
    legalTargetSquares: Set<Square> = emptySet(),
    pieceOrientation: BoardPieceOrientation = BoardPieceOrientation.FACE_WHITE,
    showCheckHighlight: Boolean = true,
    isFlipped: Boolean = false,
    boardStyle: com.example.stockfishchess.utils.BoardStyle = com.example.stockfishchess.utils.BoardStyle.GREEN
) {
    val isDarkTheme = LocalAppColors.current.isDark
    val lightColor = Color(boardStyle.resolvedLightColor(isDarkTheme))
    val darkColor = Color(boardStyle.resolvedDarkColor(isDarkTheme))
    val selectedHighlight = Color(0x884EE2FF)
    val preMoveSelectedHighlight = Color(0xAAF07C7C)
    val preMoveLightHighlight = Color(0xFFF07C7C)
    val preMoveDarkHighlight = Color(0xFFD15B5B)
    val preMoveBorder = Color(0xFFFFD6D6)
    val checkHighlight = Color(0xFFD32F2F)
    val checkBorder = Color(0xFFFF8A80)
    val lastMoveLightHighlight = Color(0xFFF6F669)
    val lastMoveDarkHighlight = Color(0xFFBACA2B)
    val hintHighlight = Color(0x66FF9800)

    val resolvedFen = boardFen ?: remember(board) { board.fen }

    val checkedKingSquare = remember(resolvedFen, showCheckHighlight) {
        if (showCheckHighlight) {
            val kingSq = board.getKingSquare(board.sideToMove)
            if (kingSq != Square.NONE && board.isKingAttacked) kingSq else null
        } else {
            null
        }
    }

    val moveProgress = remember { Animatable(1f) }
    val promotionScale = remember { Animatable(1f) }
    var animatingMove by remember { mutableStateOf<Move?>(null) }
    var animatingPiece by remember { mutableStateOf(Piece.NONE) }
    var lastAnimatedKey by remember { mutableStateOf<String?>(null) }
    var lastSeenMoveIndex by remember { mutableIntStateOf(moveIndex) }
    var lastSeenMove by remember { mutableStateOf<Move?>(lastMove) }

    val currentMoveKey = "$resolvedFen|${lastMove?.toString() ?: "start"}|$moveIndex"
    val isForwardStep = moveIndex == lastSeenMoveIndex + 1 &&
        lastMove != null &&
        lastMove.from != Square.NONE &&
        lastMove.to != Square.NONE
    val isBackwardStep = moveIndex == lastSeenMoveIndex - 1 &&
        lastSeenMove != null &&
        lastSeenMove!!.from != Square.NONE &&
        lastSeenMove!!.to != Square.NONE

    val pendingAnimMove = when {
        isForwardStep -> lastMove
        isBackwardStep -> Move(lastSeenMove!!.to, lastSeenMove!!.from)
        else -> null
    }
    val pendingIsForwardPromotion = isForwardStep &&
        lastMove != null &&
        lastMove.promotion != Piece.NONE
    val pendingMovePiece = if (pendingAnimMove != null && pendingAnimMove.to != Square.NONE) {
        if (pendingIsForwardPromotion) {
            if (lastMove!!.promotion.pieceSide == Side.WHITE) Piece.WHITE_PAWN else Piece.BLACK_PAWN
        } else {
            board.getPiece(pendingAnimMove.to)
        }
    } else {
        Piece.NONE
    }
    val shouldStartAnimation = currentMoveKey != lastAnimatedKey &&
        pendingAnimMove != null &&
        pendingMovePiece != Piece.NONE

    val activeAnimMove = if (shouldStartAnimation) pendingAnimMove else animatingMove
    val activeAnimPiece = if (shouldStartAnimation) pendingMovePiece else animatingPiece
    // Do NOT read moveProgress.value in composition so the 64 squares never recompose during the slide!
    val isAnimating = activeAnimMove != null && activeAnimPiece != Piece.NONE

    LaunchedEffect(currentMoveKey, moveIndex) {
        val prevIndex = lastSeenMoveIndex
        val prevMove = lastSeenMove
        lastSeenMoveIndex = moveIndex
        lastSeenMove = lastMove

        val forward = moveIndex == prevIndex + 1 &&
            lastMove != null &&
            lastMove.from != Square.NONE &&
            lastMove.to != Square.NONE
        val backward = moveIndex == prevIndex - 1 &&
            prevMove != null &&
            prevMove.from != Square.NONE &&
            prevMove.to != Square.NONE

        val moveToAnimate = when {
            forward -> lastMove
            backward -> Move(prevMove.to, prevMove.from)
            else -> null
        }
        val isForwardPromotion = forward &&
            lastMove != null &&
            lastMove.promotion != Piece.NONE
        val landingPiece = if (moveToAnimate != null && moveToAnimate.to != Square.NONE) {
            board.getPiece(moveToAnimate.to)
        } else {
            Piece.NONE
        }
        val pieceToAnimate = if (isForwardPromotion && landingPiece != Piece.NONE) {
            if (lastMove!!.promotion.pieceSide == Side.WHITE) Piece.WHITE_PAWN else Piece.BLACK_PAWN
        } else {
            landingPiece
        }

        if (currentMoveKey != lastAnimatedKey &&
            moveToAnimate != null &&
            pieceToAnimate != Piece.NONE
        ) {
            lastAnimatedKey = currentMoveKey
            animatingMove = moveToAnimate
            animatingPiece = pieceToAnimate
            promotionScale.snapTo(1f)
            moveProgress.snapTo(0f)
            moveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
            if (isForwardPromotion && landingPiece != Piece.NONE) {
                animatingPiece = landingPiece
                promotionScale.snapTo(0.75f)
                promotionScale.animateTo(
                    targetValue = 1.08f,
                    animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing)
                )
                promotionScale.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 55, easing = FastOutSlowInEasing)
                )
            }
            animatingMove = null
        } else {
            lastAnimatedKey = currentMoveKey
            animatingMove = null
            promotionScale.snapTo(1f)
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

                        val square = SQUARES_BY_RANK_FILE[rank - 1][file - 1]

                        val piece = board.getPiece(square)
                        val isSelected = square == selectedSquare
                        val isCheckedKing = square == checkedKingSquare
                        val isLastMoveSquare = lastMove != null && (square == lastMove.from || square == lastMove.to)
                        val isLastMoveTarget = lastMove != null && square == lastMove.to
                        val isHintSquare = hintMove != null && (square == hintMove.from || square == hintMove.to)
                        val isPreMoveSquare = preMove != null && (square == preMove.from || square == preMove.to)
                        val isLegalTarget = square in legalTargetSquares

                        val squareColor = when {
                            isCheckedKing -> checkHighlight
                            isPreMoveSquare -> if (isLight) preMoveLightHighlight else preMoveDarkHighlight
                            isSelected -> if (isPreMoveSelection) preMoveSelectedHighlight else selectedHighlight
                            isLastMoveSquare -> if (isLight) lastMoveLightHighlight else lastMoveDarkHighlight
                            else -> baseColor
                        }

                        val hideForAnimation = isAnimating && square == activeAnimMove.to

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(squareColor)
                                .then(
                                    when {
                                        isCheckedKing -> Modifier.border(2.5.dp, checkBorder)
                                        isPreMoveSquare -> Modifier.border(2.dp, preMoveBorder)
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
                                    val dotColor = if (isPreMoveSelection) Color(0x66C62828) else Color(0x55141E3C)
                                    val ringColor = if (isPreMoveSelection) Color(0x88C62828) else Color(0x77141E3C)
                                    if (piece == Piece.NONE) {
                                        drawCircle(
                                            color = dotColor,
                                            radius = size.minDimension * 0.16f
                                        )
                                    } else {
                                        drawCircle(
                                            color = ringColor,
                                            radius = size.minDimension * 0.44f,
                                            style = Stroke(width = size.minDimension * 0.09f)
                                        )
                                    }
                                }
                            }

                            val coordFontSp = with(density) {
                                (squareSizeDp * 0.23f).coerceIn(8.dp, 12.dp).toSp()
                            }
                            val isLeftEdge = if (isFlipped) file == 8 else file == 1
                            if (isLeftEdge) {
                                Text(
                                    text = RANK_LABELS[rank - 1],
                                    color = labelColor,
                                    fontSize = coordFontSp,
                                    lineHeight = coordFontSp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .padding(start = 3.dp, top = 2.dp)
                                        .align(Alignment.TopStart)
                                )
                            }

                            val isBottomEdge = if (isFlipped) rank == 8 else rank == 1
                            if (isBottomEdge) {
                                Text(
                                    text = FILE_LABELS[file - 1],
                                    color = labelColor,
                                    fontSize = coordFontSp,
                                    lineHeight = coordFontSp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .padding(end = 3.dp, bottom = 2.dp)
                                        .align(Alignment.BottomEnd)
                                )
                            }

                            if ((isForcedMove || moveClassification != null) && isLastMoveTarget && !isAnimating) {
                                val badgeSize = (squareSizeDp * 0.42f).coerceIn(16.dp, 22.dp)
                                val badgeModifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 1.dp, end = 1.dp)
                                if (isForcedMove) {
                                    ForcedMoveBadge(
                                        size = badgeSize,
                                        onBoardSquare = true,
                                        modifier = badgeModifier
                                    )
                                } else if (moveClassification != null) {
                                    MoveClassificationBadge(
                                        classification = moveClassification,
                                        size = badgeSize,
                                        onBoardSquare = true,
                                        modifier = badgeModifier
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Smooth sliding piece overlay animated purely in graphicsLayer (0 recompositions, 0 relayouts)
        if (isAnimating) {
            val fromCol = if (isFlipped) 7 - activeAnimMove.from.file.ordinal else activeAnimMove.from.file.ordinal
            val fromRow = if (isFlipped) activeAnimMove.from.rank.ordinal else 7 - activeAnimMove.from.rank.ordinal
            val toCol = if (isFlipped) 7 - activeAnimMove.to.file.ordinal else activeAnimMove.to.file.ordinal
            val toRow = if (isFlipped) activeAnimMove.to.rank.ordinal else 7 - activeAnimMove.to.rank.ordinal
            val startX = fromCol * squareSizePx
            val startY = fromRow * squareSizePx
            val deltaX = (toCol - fromCol) * squareSizePx
            val deltaY = (toRow - fromRow) * squareSizePx

            val shouldRotateAnim = shouldRotatePiece(activeAnimPiece, pieceOrientation)
            Box(
                modifier = Modifier
                    .size(squareSizeDp)
                    .graphicsLayer {
                        val p = if (shouldStartAnimation) 0f else moveProgress.value
                        translationX = startX + deltaX * p
                        translationY = startY + deltaY * p
                    },
                contentAlignment = Alignment.Center
            ) {
                PieceView(
                    piece = activeAnimPiece,
                    modifier = Modifier
                        .fillMaxSize(0.84f)
                        .graphicsLayer {
                            val s = if (shouldStartAnimation) 1f else promotionScale.value
                            scaleX = s
                            scaleY = s
                            rotationZ = if (shouldRotateAnim) 180f else 0f
                        }
                )
            }
        }

        // Best move / hint directional arrow overlay
        if (hintMove != null && hintMove.from != Square.NONE && hintMove.to != Square.NONE && !isAnimating) {
            val headPath = remember { Path() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val fromCol = if (isFlipped) 7 - hintMove.from.file.ordinal else hintMove.from.file.ordinal
                val fromRow = if (isFlipped) hintMove.from.rank.ordinal else 7 - hintMove.from.rank.ordinal
                val toCol = if (isFlipped) 7 - hintMove.to.file.ordinal else hintMove.to.file.ordinal
                val toRow = if (isFlipped) hintMove.to.rank.ordinal else 7 - hintMove.to.rank.ordinal

                val start = Offset((fromCol + 0.5f) * squareSizePx, (fromRow + 0.5f) * squareSizePx)
                val end = Offset((toCol + 0.5f) * squareSizePx, (toRow + 0.5f) * squareSizePx)
                val dx = end.x - start.x
                val dy = end.y - start.y
                val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                if (dist > 1f) {
                    val ux = dx / dist
                    val uy = dy / dist
                    val px = -uy
                    val py = ux

                    val arrowColor = Color(0xD922C55E)
                    val headLength = squareSizePx * 0.36f
                    val headHalfWidth = squareSizePx * 0.24f
                    val shaftWidth = squareSizePx * 0.15f
                    val tip = Offset(end.x - ux * (squareSizePx * 0.08f), end.y - uy * (squareSizePx * 0.08f))
                    val shaftEnd = Offset(tip.x - ux * (headLength * 0.72f), tip.y - uy * (headLength * 0.72f))

                    drawLine(
                        color = arrowColor,
                        start = start,
                        end = shaftEnd,
                        strokeWidth = shaftWidth,
                        cap = StrokeCap.Round
                    )

                    val baseCenter = Offset(tip.x - ux * headLength, tip.y - uy * headLength)
                    headPath.reset()
                    headPath.moveTo(tip.x, tip.y)
                    headPath.lineTo(baseCenter.x + px * headHalfWidth, baseCenter.y + py * headHalfWidth)
                    headPath.lineTo(baseCenter.x - px * headHalfWidth, baseCenter.y - py * headHalfWidth)
                    headPath.close()
                    drawPath(path = headPath, color = arrowColor)
                }
            }
        }
    }
}

private fun shouldRotatePiece(piece: Piece, orientation: BoardPieceOrientation): Boolean {
    return when (orientation) {
        BoardPieceOrientation.FACE_WHITE -> false
        BoardPieceOrientation.FACE_TO_FACE -> piece.pieceSide == Side.BLACK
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
