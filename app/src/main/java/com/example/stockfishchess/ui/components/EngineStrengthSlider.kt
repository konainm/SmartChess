package com.example.stockfishchess.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.game.EngineStrength
import com.example.stockfishchess.game.EngineStrengthTier
import com.example.stockfishchess.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Option B equal-space Engine Strength slider:
 * - Stacked header (`Engine Strength` over the active tier name, with no debug/ELO chip)
 * - Unified rounded track with cyan gradient glow at Max (`3650 ELO (Max)`)
 * - Vertical tick marks beneath the track at every tier boundary (`0/6 .. 6/6`), aligned to the thumb center
 * - Interactive compact tier legend (`Beg · Nov · Int · Adv · Mst · GM`) highlighting the active zone
 * - Range endpoints (`Beginner` .. `3650 ELO (Max)`)
 */
@Composable
fun EngineStrengthSlider(
    elo: Int,
    onEloChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    onFeedback: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val currentStep = EngineStrength.eloToStep(elo)
    val currentTier = EngineStrength.tierForStep(currentStep)
    val isMin = currentTier == EngineStrengthTier.MINIMUM
    val isMax = currentTier == EngineStrengthTier.MAX
    val atBoundary = currentStep % EngineStrength.STEPS_PER_TIER == 0

    val latestStep by rememberUpdatedState(currentStep)
    val latestOnEloChange by rememberUpdatedState(onEloChange)
    val latestOnFeedback by rememberUpdatedState(onFeedback)
    val latestEnabled by rememberUpdatedState(enabled)

    var isDragging by remember { mutableStateOf(false) }
    var trackBoxWidthPx by remember { mutableFloatStateOf(0f) }
    var dragPositionPx by remember { mutableFloatStateOf(0f) }

    // Subtle scale pulse on the tier label whenever crossing into a new tier.
    var lastTier by remember { mutableStateOf(currentTier) }
    var targetLabelScale by remember { mutableFloatStateOf(1f) }
    val animatedLabelScale by animateFloatAsState(
        targetValue = targetLabelScale,
        animationSpec = tween(durationMillis = 150),
        label = "strengthTierLabelScale"
    )
    LaunchedEffect(currentTier) {
        if (currentTier != lastTier) {
            lastTier = currentTier
            targetLabelScale = 1.06f
            delay(130L)
            targetLabelScale = 1f
        }
    }

    val thumbRadiusDp = 11.dp
    // Reserve full outer radius (12.5.dp active thumb + 5.dp halo + 0.5.dp clearance)
    // so disabled offscreen alpha layers (alpha = 0.45f) never clip the thumb edges.
    val horizontalInsetDp = 18.dp
    val animatedThumbRadius by animateDpAsState(
        targetValue = if (isDragging || atBoundary) 12.5.dp else thumbRadiusDp,
        animationSpec = tween(durationMillis = 120),
        label = "strengthThumbRadius"
    )
    val horizontalInsetPx = with(density) { horizontalInsetDp.toPx() }

    fun xToStep(xPx: Float): Int {
        val usable = (trackBoxWidthPx - 2f * horizontalInsetPx).coerceAtLeast(1f)
        val rawFraction = ((xPx - horizontalInsetPx) / usable).coerceIn(0f, 1f)
        val logicalFraction = if (isRtl) 1f - rawFraction else rawFraction
        return (logicalFraction * EngineStrength.MAX_STEP)
            .roundToInt()
            .coerceIn(0, EngineStrength.MAX_STEP)
    }

    fun emitStep(newStep: Int) {
        if (!latestEnabled) return
        val clamped = newStep.coerceIn(0, EngineStrength.MAX_STEP)
        if (clamped != latestStep) {
            latestOnEloChange(EngineStrength.stepToElo(clamped))
            latestOnFeedback()
        }
    }

    val titleStyle = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium
    val valueStyle = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium
    val titleColor = if (compact) colors.textSecondary else colors.textPrimary

    val inactiveTrackColor = if (colors.isDark) colors.chipUnselectedBg else colors.progressTrack
    val activeTrackStart = colors.progressActive
    val activeTrackEnd = if (isMax) colors.progressHigh else colors.progressActive
    val tickUpcomingColor = colors.textSecondary.copy(alpha = if (colors.isDark) 0.42f else 0.36f)
    val tickPassedColor = colors.accent
    val thumbColor = colors.accent
    val thumbBorderColor = colors.cardBg
    val thumbHaloColor = colors.accent.copy(alpha = if (colors.isDark) 0.28f else 0.22f)

    Column(modifier = modifier.fillMaxWidth()) {
        // Header (no debug/ELO chip on the right)
        Text(
            text = "Engine Strength",
            style = titleStyle,
            fontWeight = FontWeight.SemiBold,
            color = titleColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = currentTier.displayName,
            style = valueStyle,
            fontWeight = FontWeight.Bold,
            color = colors.accent,
            modifier = Modifier.graphicsLayer {
                scaleX = animatedLabelScale
                scaleY = animatedLabelScale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
        )

        Spacer(modifier = Modifier.height(if (compact) 8.dp else 10.dp))

        // Unified track + thumb + Option B vertical boundary ticks in one aligned Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .onSizeChanged { trackBoxWidthPx = it.width.toFloat() }
                .semantics {
                    contentDescription = "Engine Strength"
                    stateDescription = currentTier.displayName
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = currentStep.toFloat(),
                        range = 0f..EngineStrength.MAX_STEP.toFloat(),
                        steps = EngineStrength.MAX_STEP - 1
                    )
                    if (enabled) {
                        setProgress { targetValue ->
                            val step = targetValue.roundToInt().coerceIn(0, EngineStrength.MAX_STEP)
                            emitStep(step)
                            true
                        }
                    }
                }
                .pointerInput(enabled, isRtl) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onTap = { offset ->
                            dragPositionPx = offset.x
                            emitStep(xToStep(offset.x))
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
                        emitStep(xToStep(dragPositionPx))
                    },
                    onDragStarted = { startedPosition ->
                        if (!latestEnabled) return@draggable
                        isDragging = true
                        dragPositionPx = startedPosition.x
                        emitStep(xToStep(startedPosition.x))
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

            val trackCenterY = 18.dp.toPx()
            val trackHeight = 10.dp.toPx()
            val trackCorner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

            val logicalFraction = currentStep.toFloat() / EngineStrength.MAX_STEP.toFloat()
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

            // Option B: 7 vertical boundary ticks beneath the track (0/6 .. 6/6)
            val tickTopY = trackCenterY + trackHeight / 2f + 4.dp.toPx()
            val tickUpcomingHeight = 10.dp.toPx()
            val tickPassedHeight = 14.dp.toPx()
            val tickActiveHeight = 16.dp.toPx()
            val tickStroke = 2.dp.toPx()

            for (i in 0..EngineStrength.NAMED_TIER_COUNT) {
                val boundaryStep = i * EngineStrength.STEPS_PER_TIER
                val tickLogicalFrac = i.toFloat() / EngineStrength.NAMED_TIER_COUNT.toFloat()
                val tickVisualFrac = if (isRtl) 1f - tickLogicalFrac else tickLogicalFrac
                val tickX = leftX + usableWidth * tickVisualFrac

                val isExactBoundary = currentStep == boundaryStep
                val isPassed = currentStep >= boundaryStep
                val tickH = when {
                    isExactBoundary -> tickActiveHeight
                    isPassed -> tickPassedHeight
                    else -> tickUpcomingHeight
                }
                val tickColor = if (isPassed) tickPassedColor else tickUpcomingColor

                if (isExactBoundary) {
                    drawLine(
                        color = thumbHaloColor,
                        start = Offset(tickX, tickTopY - 1.dp.toPx()),
                        end = Offset(tickX, tickTopY + tickH),
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                drawLine(
                    color = tickColor,
                    start = Offset(tickX, tickTopY),
                    end = Offset(tickX, tickTopY + tickH),
                    strokeWidth = if (isExactBoundary) 2.5.dp.toPx() else tickStroke,
                    cap = StrokeCap.Round
                )
            }

            // Thumb outer halo + circular thumb with crisp card-colored ring
            val thumbRadiusPx = animatedThumbRadius.toPx()
            if (isDragging || atBoundary) {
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

        // Compact tier labels aligned directly between ticks 0..6 (tap any label to jump to that tier)
        val compactLabelFontSize = if (compact || density.fontScale > 1.35f) 10.sp else 11.sp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalInsetDp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EngineStrength.NAMED_TIERS.forEachIndexed { idx, tier ->
                val isCurrentZone = currentTier == tier
                Text(
                    text = tier.shortLabel,
                    fontSize = compactLabelFontSize,
                    lineHeight = compactLabelFontSize * 1.2f,
                    fontWeight = if (isCurrentZone) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isCurrentZone) colors.accent else colors.textSecondary.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            val targetStep = if (idx == 0) 1 else idx * EngineStrength.STEPS_PER_TIER
                            emitStep(targetStep)
                        }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Min / Max endpoints footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = EngineStrengthTier.MINIMUM.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isMin) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isMin) colors.accent else colors.textSecondary,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        emitStep(0)
                    }
            )
            Text(
                text = EngineStrengthTier.MAX.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isMax) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isMax) colors.accent else colors.textSecondary,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        emitStep(EngineStrength.MAX_STEP)
                    }
            )
        }
    }
}
