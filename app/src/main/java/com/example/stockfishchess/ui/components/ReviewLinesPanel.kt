package com.example.stockfishchess.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.engine.LiveMultiPvSnapshot
import com.example.stockfishchess.engine.LivePvLine
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.game.PgnFormatter
import com.example.stockfishchess.game.VariationState
import com.example.stockfishchess.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ExpandPanelIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ExpandPanel",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Top-right outward arrow
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(14.5f, 4.5f)
            horizontalLineTo(19.5f)
            verticalLineTo(9.5f)
            moveTo(19.2f, 4.8f)
            lineTo(13.5f, 10.5f)
        }
        // Bottom-left outward arrow
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9.5f, 19.5f)
            horizontalLineTo(4.5f)
            verticalLineTo(14.5f)
            moveTo(4.8f, 19.2f)
            lineTo(10.5f, 13.5f)
        }
    }.build()
}

@Composable
fun ExpandPanelIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.chipUnselectedBg)
            .border(1.dp, colors.chipUnselectedBorder, RoundedCornerShape(7.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = ExpandPanelIcon,
            contentDescription = "Expand Moves",
            tint = colors.accent,
            modifier = Modifier.size(15.dp)
        )
    }
}

/**
 * Game Review bottom card with a compact `Moves | Lines` switcher that preserves full board height.
 * - `Moves` tab renders the main-line move table (`movesContent`).
 * - `Lines` tab displays live Top-3 MultiPV Stockfish lines (each tappable to play onto the board)
 *   plus a scrollable what-if variation breadcrumb bar whenever branched off the main line.
 */
@Composable
fun ReviewBottomCard(
    isLinesTabActive: Boolean,
    onTabChange: (Boolean) -> Unit,
    variationState: VariationState?,
    variationClassifications: Map<Int, MoveClassification> = emptyMap(),
    variationForcedCursors: Set<Int> = emptySet(),
    displayedBoardFen: String,
    isDisplayedTerminal: Boolean,
    terminalStatusText: String?,
    liveMultiPvSnapshot: LiveMultiPvSnapshot?,
    isStreamingMultiPv: Boolean,
    onPlayPvFirstMove: (uci: String) -> Unit,
    onNavigateVariation: (cursor: Int) -> Unit,
    onExitVariation: () -> Unit,
    onExpandClick: (() -> Unit)? = null,
    movesContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val matchingSnapshot = liveMultiPvSnapshot?.takeIf { it.fen == displayedBoardFen }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Compact switcher + contextual depth / Main Line pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.chipUnselectedBg)
                        .border(1.dp, colors.chipUnselectedBorder, RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReviewTabPill(
                        label = "Moves",
                        selected = !isLinesTabActive,
                        showPulseDot = false,
                        onClick = { onTabChange(false) }
                    )
                    ReviewTabPill(
                        label = "Lines",
                        selected = isLinesTabActive,
                        showPulseDot = isStreamingMultiPv && isLinesTabActive && !isDisplayedTerminal,
                        onClick = { onTabChange(true) }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (variationState != null) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onExitVariation() },
                            shape = RoundedCornerShape(8.dp),
                            color = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f),
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "Main Line",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.accent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (onExpandClick != null) {
                        ExpandPanelIconButton(onClick = onExpandClick)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = colors.divider)
            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (!isLinesTabActive) {
                    movesContent()
                } else {
                    EngineLinesTabContent(
                        variationState = variationState,
                        variationClassifications = variationClassifications,
                        variationForcedCursors = variationForcedCursors,
                        displayedBoardFen = displayedBoardFen,
                        isDisplayedTerminal = isDisplayedTerminal,
                        terminalStatusText = terminalStatusText,
                        snapshot = matchingSnapshot,
                        isStreaming = isStreamingMultiPv,
                        onPlayPvFirstMove = onPlayPvFirstMove,
                        onNavigateVariation = onNavigateVariation
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewTabPill(
    label: String,
    selected: Boolean,
    showPulseDot: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.chipSelectedBg else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else colors.textSecondary,
            maxLines = 1
        )
        if (showPulseDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color(0xFF8CF0FF) else colors.accent)
            )
        }
    }
}

@Composable
private fun EngineLinesTabContent(
    variationState: VariationState?,
    variationClassifications: Map<Int, MoveClassification>,
    variationForcedCursors: Set<Int>,
    displayedBoardFen: String,
    isDisplayedTerminal: Boolean,
    terminalStatusText: String?,
    snapshot: LiveMultiPvSnapshot?,
    isStreaming: Boolean,
    onPlayPvFirstMove: (uci: String) -> Unit,
    onNavigateVariation: (cursor: Int) -> Unit
) {
    val colors = LocalAppColors.current

    val formattedLines by produceState<List<Pair<LivePvLine, String>>>(
        initialValue = emptyList(),
        key1 = displayedBoardFen,
        key2 = snapshot
    ) {
        if (snapshot == null || snapshot.lines.isEmpty()) {
            value = emptyList()
        } else {
            value = withContext(Dispatchers.Default) {
                snapshot.lines.map { line ->
                    line to PgnFormatter.formatUciLineToSan(
                        fen = snapshot.fen,
                        uciMoves = line.uciMoves,
                        maxPlies = 8
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (variationState != null && variationState.records.isNotEmpty()) {
            VariationBreadcrumbRow(
                variationState = variationState,
                variationClassifications = variationClassifications,
                variationForcedCursors = variationForcedCursors,
                onNavigateVariation = onNavigateVariation
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when {
                isDisplayedTerminal -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = terminalStatusText ?: "Position is terminal",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                formattedLines.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isStreaming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (isStreaming) "Calculating top 3 lines..." else "Tap a piece on the board to explore",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                else -> {
                    formattedLines.forEach { (line, sanText) ->
                        val firstUci = line.uciMoves.firstOrNull()
                        EnginePvLineRow(
                            line = line,
                            sanText = sanText,
                            onClick = {
                                if (firstUci != null) {
                                    onPlayPvFirstMove(firstUci)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VariationBreadcrumbRow(
    variationState: VariationState,
    variationClassifications: Map<Int, MoveClassification>,
    variationForcedCursors: Set<Int>,
    onNavigateVariation: (cursor: Int) -> Unit
) {
    val colors = LocalAppColors.current
    val scrollState = rememberScrollState()

    val moveLabels = remember(variationState.fens.firstOrNull(), variationState.records) {
        val anchorFen = variationState.fens.firstOrNull().orEmpty()
        val fenParts = anchorFen.trim().split(" ")
        var blackToMove = fenParts.getOrNull(1) == "b"
        var fullMoveNum = fenParts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        variationState.records.mapIndexed { idx, record ->
            val label = if (!blackToMove) {
                val t = "$fullMoveNum.${record.san}"
                blackToMove = true
                t
            } else {
                val t = if (idx == 0) "$fullMoveNum...${record.san}" else record.san
                blackToMove = false
                fullMoveNum++
                t
            }
            label
        }
    }

    LaunchedEffect(
        variationState.cursor,
        moveLabels.size,
        variationClassifications.size,
        variationForcedCursors.size
    ) {
        if (variationState.cursor == moveLabels.size) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "What-if:",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
            maxLines = 1
        )
        moveLabels.forEachIndexed { idx, label ->
            val targetCursor = idx + 1
            val isActive = variationState.cursor == targetCursor
            val isForced = targetCursor in variationForcedCursors
            val classification = variationClassifications[targetCursor]
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onNavigateVariation(targetCursor) },
                shape = RoundedCornerShape(6.dp),
                color = if (isActive) colors.moveHighlightBg else colors.chipUnselectedBg,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isActive) colors.accent.copy(alpha = 0.6f) else Color.Transparent
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActive) colors.textPrimary else colors.textSecondary,
                        maxLines = 1
                    )
                    if (isForced) {
                        ForcedMoveBadge(size = 15.dp)
                    } else if (classification != null) {
                        MoveClassificationBadge(
                            classification = classification,
                            size = 15.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnginePvLineRow(
    line: LivePvLine,
    sanText: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isWhiteAdvantage = line.isWhiteAdvantage()
    val pillBg = if (isWhiteAdvantage) Color(0xFFF1F5F9) else Color(0xFF1E293B)
    val pillBorder = if (isWhiteAdvantage) Color(0xFFCBD5E1) else Color(0xFF475569)
    val pillText = if (isWhiteAdvantage) Color(0xFF0A1433) else Color.White

    // Highlight the leading candidate move in bold so the user immediately sees the key move.
    val styledMoves = remember(sanText, line.rank, colors.isDark) {
        val tokens = sanText.split(' ')
        if (tokens.size >= 2 && (tokens[0].endsWith(".") || tokens[0].endsWith("..."))) {
            val leadPrefix = "${tokens[0]} ${tokens[1]}"
            val rest = if (tokens.size > 2) " " + tokens.drop(2).joinToString(" ") else ""
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = if (line.rank == 1) colors.accent else colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(leadPrefix)
                }
                if (rest.isNotEmpty()) {
                    withStyle(
                        SpanStyle(
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Normal
                        )
                    ) {
                        append(rest)
                    }
                }
            }
        } else {
            buildAnnotatedString {
                withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.Medium)) {
                    append(sanText)
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(10.dp),
        color = colors.chipUnselectedBg.copy(alpha = if (colors.isDark) 0.88f else 0.72f),
        border = BorderStroke(
            width = 1.dp,
            color = if (line.rank == 1) colors.cardBorder else colors.chipUnselectedBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(pillBg)
                    .border(1.dp, pillBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = line.formatEval(),
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = pillText,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = styledMoves,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
