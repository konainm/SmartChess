package com.example.stockfishchess.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.ui.theme.LocalAppColors
import kotlin.math.roundToInt

/**
 * Reusable SmartChess slider with the unified rounded capsule track and circular
 * accented thumb (with crisp card-colored ring and subtle drag halo) matching
 * [EngineStrengthSlider].
 */
@Composable
fun AppCircularSlider(
    value: Int,
    valueRange: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlightMaxGradient: Boolean = true,
    contentDescription: String = "",
    stateDescription: String = value.toString(),
    onFeedback: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val minVal = valueRange.first
    val maxVal = valueRange.last.coerceAtLeast(minVal)
    val span = (maxVal - minVal).coerceAtLeast(1)
    val clampedValue = value.coerceIn(minVal, maxVal)
    val isMax = clampedValue == maxVal

    val latestValue by rememberUpdatedState(clampedValue)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFeedback by rememberUpdatedState(onFeedback)
    val latestEnabled by rememberUpdatedState(enabled)

    var isDragging by remember { mutableStateOf(false) }
    var trackBoxWidthPx by remember { mutableFloatStateOf(0f) }
    var dragPositionPx by remember { mutableFloatStateOf(0f) }

    val thumbRadiusDp = 11.dp
    // Reserve full outer radius (12.5.dp active thumb + 5.dp halo + 0.5.dp clearance)
    // so offscreen alpha layers never clip the thumb or halo at either endpoint.
    val horizontalInsetDp = 18.dp
    val animatedThumbRadius by animateDpAsState(
        targetValue = if (isDragging) 12.5.dp else thumbRadiusDp,
        animationSpec = tween(durationMillis = 120),
        label = "circularSliderThumbRadius"
    )
    val horizontalInsetPx = with(density) { horizontalInsetDp.toPx() }

    fun xToValue(xPx: Float): Int {
        val usable = (trackBoxWidthPx - 2f * horizontalInsetPx).coerceAtLeast(1f)
        val rawFraction = ((xPx - horizontalInsetPx) / usable).coerceIn(0f, 1f)
        val logicalFraction = if (isRtl) 1f - rawFraction else rawFraction
        return (minVal + logicalFraction * span).roundToInt().coerceIn(minVal, maxVal)
    }

    fun emitValue(newValue: Int) {
        if (!latestEnabled) return
        val clamped = newValue.coerceIn(minVal, maxVal)
        if (clamped != latestValue) {
            latestOnValueChange(clamped)
            latestOnFeedback()
        }
    }

    val inactiveTrackColor = if (colors.isDark) colors.chipUnselectedBg else colors.progressTrack
    val activeTrackStart = colors.progressActive
    val activeTrackEnd = if (highlightMaxGradient && isMax) colors.progressHigh else colors.progressActive
    val thumbColor = colors.accent
    val thumbBorderColor = colors.cardBg
    val thumbHaloColor = colors.accent.copy(alpha = if (colors.isDark) 0.28f else 0.22f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .onSizeChanged { trackBoxWidthPx = it.width.toFloat() }
            .semantics {
                if (contentDescription.isNotEmpty()) {
                    this.contentDescription = contentDescription
                }
                this.stateDescription = stateDescription
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clampedValue.toFloat(),
                    range = minVal.toFloat()..maxVal.toFloat(),
                    steps = (span - 1).coerceAtLeast(0)
                )
                if (enabled) {
                    setProgress { targetValue ->
                        emitValue(targetValue.roundToInt())
                        true
                    }
                }
            }
            .pointerInput(enabled, isRtl, minVal, maxVal) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = { offset ->
                        dragPositionPx = offset.x
                        emitValue(xToValue(offset.x))
                    }
                )
            }
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = enabled,
                state = rememberDraggableState { delta ->
                    if (!latestEnabled) return@rememberDraggableState
                    val maxX = (trackBoxWidthPx - horizontalInsetPx).coerceAtLeast(horizontalInsetPx)
                    dragPositionPx = (dragPositionPx + delta).coerceIn(horizontalInsetPx, maxX)
                    emitValue(xToValue(dragPositionPx))
                },
                onDragStarted = { startedPosition ->
                    if (!latestEnabled) return@draggable
                    isDragging = true
                    dragPositionPx = startedPosition.x
                    emitValue(xToValue(startedPosition.x))
                },
                onDragStopped = {
                    isDragging = false
                }
            )
    ) {
        val inset = horizontalInsetDp.toPx()
        val leftX = inset
        val rightX = (size.width - inset).coerceAtLeast(leftX + 1f)
        val usableWidth = rightX - leftX

        val trackCenterY = size.height / 2f
        val trackHeight = 10.dp.toPx()
        val trackCorner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

        val logicalFraction = (clampedValue - minVal).toFloat() / span.toFloat()
        val visualFraction = if (isRtl) 1f - logicalFraction else logicalFraction
        val thumbX = leftX + usableWidth * visualFraction

        // Inactive track capsule
        drawRoundRect(
            color = inactiveTrackColor,
            topLeft = Offset(leftX, trackCenterY - trackHeight / 2f),
            size = Size(usableWidth, trackHeight),
            cornerRadius = trackCorner
        )

        // Active filled track capsule
        val fillLeft = if (isRtl) thumbX else leftX
        val fillWidth = if (isRtl) (rightX - thumbX) else (thumbX - leftX)
        if (fillWidth > 0.5f) {
            val fillBrush = Brush.horizontalGradient(
                colors = if (isRtl) listOf(activeTrackEnd, activeTrackStart) else listOf(activeTrackStart, activeTrackEnd),
                startX = fillLeft,
                endX = fillLeft + fillWidth
            )
            drawRoundRect(
                brush = fillBrush,
                topLeft = Offset(fillLeft, trackCenterY - trackHeight / 2f),
                size = Size(fillWidth, trackHeight),
                cornerRadius = trackCorner
            )
        }

        // Circular thumb + crisp card-colored border + drag halo
        val thumbRadiusPx = animatedThumbRadius.toPx()
        if (isDragging) {
            drawCircle(
                color = thumbHaloColor,
                radius = thumbRadiusPx + 5.dp.toPx(),
                center = Offset(thumbX, trackCenterY)
            )
        }
        drawCircle(
            color = thumbColor,
            radius = thumbRadiusPx,
            center = Offset(thumbX, trackCenterY)
        )
        drawCircle(
            color = thumbBorderColor,
            radius = thumbRadiusPx,
            center = Offset(thumbX, trackCenterY),
            style = Stroke(width = 2.dp.toPx())
        )
    }
}
