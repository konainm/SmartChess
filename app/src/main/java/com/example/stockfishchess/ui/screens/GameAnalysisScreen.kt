package com.example.stockfishchess.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.game.GameAnalysisRequest
import com.example.stockfishchess.game.GameAnalysisResult
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.components.MoveClassificationBadge
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.github.bhlangonijr.chesslib.Side
import java.util.Locale
import kotlin.math.roundToInt

private val AnalysisMoreVertIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "AnalysisMoreVert",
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

private val DeleteAnalysisIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DeleteAnalysis",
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

@Composable
fun GameAnalysisScreen(
    request: GameAnalysisRequest?,
    result: GameAnalysisResult?,
    isAnalyzing: Boolean,
    analyzedPositions: Int,
    totalPositions: Int,
    errorMessage: String? = null,
    canDeleteSavedAnalysis: Boolean = false,
    onDeleteAnalysis: () -> Unit = {},
    onRetryAnalysis: () -> Unit = {},
    onMoveCategoryClick: (plyIndex: Int) -> Unit = {},
    onReviewClick: () -> Unit,
    onCancelAnalysis: () -> Unit,
    onFeedback: () -> Unit = {},
    onBack: () -> Unit
) {
    val colors = LocalAppColors.current
    var overflowExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = isAnalyzing) {
        onCancelAnalysis()
    }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = if (maxWidth < 360.dp) 12.dp else 20.dp
        val stackPlayerAccuracyHeaders = fontScale >= 1.35f || maxWidth < 330.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = horizontalPadding, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppBackButtonRow(
                onBack = {
                    if (isAnalyzing) {
                        onFeedback()
                        onCancelAnalysis()
                    } else {
                        onBack()
                    }
                },
                trailingContent = {
                    if (!isAnalyzing && result != null && canDeleteSavedAnalysis) {
                        val destructiveTint = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                        Box {
                            IconButton(onClick = { overflowExpanded = true }) {
                                Icon(
                                    imageVector = AnalysisMoreVertIcon,
                                    contentDescription = "More options",
                                    tint = colors.accent
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = colors.dialogBg,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                shadowElevation = 10.dp,
                                modifier = Modifier.widthIn(min = 228.dp)
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (colors.isDark) Color(0x28F87171) else Color(0x1ADC2626)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = DeleteAnalysisIcon,
                                                contentDescription = null,
                                                tint = destructiveTint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    text = {
                                        Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                            Text(
                                                text = "Delete Analysis",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = destructiveTint
                                            )
                                            Text(
                                                text = "Clear cached analysis to re-analyze",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onDeleteAnalysis()
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Game Analysis",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (!isAnalyzing && errorMessage != null && result == null) {
                AnalysisErrorView(
                    message = errorMessage,
                    onRetry = {
                        onFeedback()
                        onRetryAnalysis()
                    },
                    onBack = onBack,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else if (isAnalyzing || result == null) {
                AnalysisProcessingView(
                    whiteName = request?.whiteName ?: "White",
                    blackName = request?.blackName ?: "Black",
                    analyzedPositions = analyzedPositions,
                    totalPositions = totalPositions,
                    onCancel = {
                        onFeedback()
                        onCancelAnalysis()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Evaluation Advantage Graph (White vs Black over time + key move dots)
                    EvaluationHistoryGraph(
                        evalByPly = result.evalByPly,
                        classificationsByPly = result.classificationsByPly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(94.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // 2. Players & Accuracy Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            if (stackPlayerAccuracyHeaders) {
                                Text(
                                    text = "Players",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = result.request.whiteName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = result.request.blackName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = "Accuracy",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SideScorePill(
                                        text = String.format(Locale.US, "%.1f", result.whiteAccuracy),
                                        isWhiteSide = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SideScorePill(
                                        text = String.format(Locale.US, "%.1f", result.blackAccuracy),
                                        isWhiteSide = false,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                // Players row (no profile photos, clean column alignment)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Players",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1.05f)
                                    )
                                    Text(
                                        text = result.request.whiteName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = result.request.blackName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 4.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Accuracy pills row (White pill vs Dark pill)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Accuracy",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1.05f)
                                    )
                                    SideScorePill(
                                        text = String.format(Locale.US, "%.1f", result.whiteAccuracy),
                                        isWhiteSide = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SideScorePill(
                                        text = String.format(Locale.US, "%.1f", result.blackAccuracy),
                                        isWhiteSide = false,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 3. Move Classification Summary Table
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val displayNames = mapOf(
                                MoveClassification.BRILLIANT to "Brilliant",
                                MoveClassification.GREAT to "Great",
                                MoveClassification.BEST to "Best",
                                MoveClassification.EXCELLENT to "Excellent",
                                MoveClassification.GOOD to "Good",
                                MoveClassification.BOOK to "Book",
                                MoveClassification.INACCURACY to "Inaccuracy",
                                MoveClassification.MISTAKE to "Mistake",
                                MoveClassification.MISS to "Miss",
                                MoveClassification.BLUNDER to "Blunder"
                            )
                            MoveClassification.entries.forEach { classification ->
                                val whiteCount = result.whiteCounts[classification] ?: 0
                                val blackCount = result.blackCounts[classification] ?: 0
                                // WCAG AA/AAA theme-aware ink colors verified on both Light and Dark cards
                                val countColor = Color(classification.resolvedInkColorHex(colors.isDark))
                                val whiteFirstPly = remember(result, classification) {
                                    result.firstPlyFor(Side.WHITE, classification)
                                }
                                val blackFirstPly = remember(result, classification) {
                                    result.firstPlyFor(Side.BLACK, classification)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = displayNames[classification] ?: classification.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(0.75f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(
                                                if (whiteFirstPly != null) {
                                                    Modifier.clickable { onMoveCategoryClick(whiteFirstPly) }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = whiteCount.toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = countColor,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Box(
                                        modifier = Modifier.weight(0.55f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        MoveClassificationBadge(
                                            classification = classification,
                                            size = 24.dp
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(0.75f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(
                                                if (blackFirstPly != null) {
                                                    Modifier.clickable { onMoveCategoryClick(blackFirstPly) }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = blackCount.toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = countColor,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Bottom sticky "Review" CTA Button
                ElevatedButton(
                    onClick = onReviewClick,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White,
                        disabledContainerColor = colors.buttonDisabledBg,
                        disabledContentColor = colors.buttonDisabledText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp)
                        .heightIn(min = 56.dp)
                ) {
                    Text(
                        text = "Review",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalysisErrorView(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier.verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Analysis Incomplete",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Back", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    ElevatedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.elevatedButtonColors(
                            containerColor = colors.buttonPrimaryBg,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Retry", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisProcessingView(
    whiteName: String,
    blackName: String,
    analyzedPositions: Int,
    totalPositions: Int,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val rawProgress = if (totalPositions > 0) {
        (analyzedPositions.toFloat() / totalPositions.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 180),
        label = "analysisProgress"
    )
    val percent = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)

    Box(
        modifier = modifier.verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = colors.accent,
                    trackColor = colors.progressTrack,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Analyzing Game...",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$whiteName vs $blackName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(18.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = colors.progressActive,
                    trackColor = colors.progressTrack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (totalPositions > 0) {
                        "Position $analyzedPositions of $totalPositions • $percent%"
                    } else {
                        "Preparing Stockfish 19..."
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.height(20.dp))
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary)
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SideScorePill(
    text: String,
    isWhiteSide: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val bgColor = if (isWhiteSide) {
        if (colors.isDark) Color(0xFFF3F6FC) else Color(0xFFEAF0FB)
    } else {
        if (colors.isDark) Color(0xFF2D3548) else Color(0xFF1E293B)
    }
    val textColor = if (isWhiteSide) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    val borderColor = if (isWhiteSide) {
        if (colors.isDark) Color(0x55FFFFFF) else Color(0xFF94A3B8)
    } else {
        if (colors.isDark) Color(0x44FFFFFF) else Color(0xFF0F172A)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EvaluationHistoryGraph(
    evalByPly: List<EngineEvaluation>,
    classificationsByPly: Map<Int, MoveClassification>,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    val blackRegionBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(listOf(Color(0xFF131B33), Color(0xFF202B48)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFF1A253D), Color(0xFF2C3D5E)))
        }
    }
    val whiteRegionBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(listOf(Color(0xFFF3F6FC), Color(0xFFDCE7FA)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEAF1FF)))
        }
    }
    val curveStrokeColor = if (isDark) Color(0xFF7DD3FC) else Color(0xFF1D4ED8)
    val frameBorderColor = if (isDark) colors.cardBorder else Color(0xFF8FA3C8)
    val dotHaloColor = if (isDark) Color(0xFF0F172A) else Color.White

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        shadowElevation = if (isDark) 0.dp else 4.dp,
        border = BorderStroke(1.25.dp, frameBorderColor)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(blackRegionBrush)
        ) {
            val w = size.width
            val h = size.height
            if (evalByPly.isEmpty() || w <= 0f || h <= 0f) return@Canvas

            val count = evalByPly.size
            val denom = (count - 1).coerceAtLeast(1).toFloat()

            // White advantage area filled from bottom up to evaluation curve
            val whiteAreaPath = Path()
            val curvePath = Path()

            whiteAreaPath.moveTo(0f, h)
            for (i in evalByPly.indices) {
                val x = if (count == 1) w else (i / denom) * w
                val frac = evalByPly[i].whiteAdvantageFraction().coerceIn(0.04f, 0.96f)
                val y = h * (1f - frac)
                if (i == 0) {
                    whiteAreaPath.lineTo(0f, y)
                    curvePath.moveTo(0f, y)
                    if (count == 1) {
                        whiteAreaPath.lineTo(w, y)
                        curvePath.lineTo(w, y)
                    }
                } else {
                    whiteAreaPath.lineTo(x, y)
                    curvePath.lineTo(x, y)
                }
            }
            whiteAreaPath.lineTo(w, h)
            whiteAreaPath.close()

            drawPath(path = whiteAreaPath, brush = whiteRegionBrush)

            // Subtle quarter guide lines & 0.0 equal midline
            drawLine(
                color = Color(0x2864748B),
                start = Offset(0f, h * 0.25f),
                end = Offset(w, h * 0.25f),
                strokeWidth = 0.75.dp.toPx()
            )
            drawLine(
                color = Color(0x2864748B),
                start = Offset(0f, h * 0.75f),
                end = Offset(w, h * 0.75f),
                strokeWidth = 0.75.dp.toPx()
            )
            drawLine(
                color = if (isDark) Color(0x668899BB) else Color(0x7764748B),
                start = Offset(0f, h * 0.5f),
                end = Offset(w, h * 0.5f),
                strokeWidth = 1.25.dp.toPx()
            )

            // Crisp advantage curve stroke along the boundary
            drawPath(
                path = curvePath,
                color = curveStrokeColor,
                style = Stroke(
                    width = if (isDark) 1.5.dp.toPx() else 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Ringed colored dots for notable moves (Brilliant, Great, Inaccuracy, Mistake, Miss, Blunder)
            val haloRadius = 4.4.dp.toPx()
            val dotRadius = 3.2.dp.toPx()
            for ((ply, cls) in classificationsByPly) {
                if (cls == MoveClassification.BEST ||
                    cls == MoveClassification.EXCELLENT ||
                    cls == MoveClassification.GOOD ||
                    cls == MoveClassification.BOOK
                ) continue
                val eval = evalByPly.getOrNull(ply) ?: continue
                val x = ((ply / denom) * w).coerceIn(haloRadius, w - haloRadius)
                val frac = eval.whiteAdvantageFraction().coerceIn(0.06f, 0.94f)
                val y = (h * (1f - frac)).coerceIn(haloRadius, h - haloRadius)
                drawCircle(
                    color = dotHaloColor,
                    radius = haloRadius,
                    center = Offset(x, y)
                )
                drawCircle(
                    color = Color(cls.resolvedBadgeColorHex(isDark)),
                    radius = dotRadius,
                    center = Offset(x, y)
                )
            }
        }
    }
}
