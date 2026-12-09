package com.example.stockfishchess.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.R
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.game.EngineStrength
import com.example.stockfishchess.ui.components.AdaptiveSliderHeader
import com.example.stockfishchess.ui.components.AdaptiveSliderRangeRow
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.components.AppCircularSlider
import com.example.stockfishchess.ui.components.EngineStrengthSlider
import com.example.stockfishchess.ui.components.TimeControlSelector
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.example.stockfishchess.utils.DeviceInfo
import com.github.bhlangonijr.chesslib.Side

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameSetupScreen(
    is1PMode: Boolean,
    onFeedback: () -> Unit = {},
    onBack: () -> Unit = {},
    onStartGame: (timeMinutes: Int, timeIncrementSeconds: Int, playerColor: Side, elo: Int, pieceOrientation: BoardPieceOrientation, allowHints: Boolean, maxThinkTimeSeconds: Int?) -> Unit
) {
    val colors = LocalAppColors.current
    var selectedTime by rememberSaveable { mutableIntStateOf(0) }
    var selectedIncrement by rememberSaveable { mutableIntStateOf(0) }
    var selectedColor by rememberSaveable { mutableStateOf(Side.WHITE) }
    var selectedElo by rememberSaveable { mutableIntStateOf(EngineStrength.MAX_ELO) }
    var selectedMaxThinkTime by rememberSaveable { mutableIntStateOf(61) }
    var selectedOrientation by rememberSaveable { mutableStateOf(BoardPieceOrientation.FACE_WHITE) }
    var allowHints by rememberSaveable { mutableStateOf(true) }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = if (maxWidth < 360.dp) 14.dp else 24.dp
        val cardPadding = if (maxWidth < 360.dp) 14.dp else 20.dp
        val stackTwoColChips = fontScale >= 1.5f && maxWidth < 360.dp
        val stackOrientationCards = fontScale >= 1.2f || maxWidth < 360.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(horizontal = horizontalPadding, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppBackButtonRow(
                onBack = {
                    onFeedback()
                    onBack()
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (is1PMode) "Play vs Engine" else "Local Multiplayer",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            if (!is1PMode) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Pass & Play Local Match",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.accent
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Time Control Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(cardPadding)) {
                    Text(
                        text = "Time Control",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    TimeControlSelector(
                        selectedMinutes = selectedTime,
                        selectedIncrementSeconds = selectedIncrement,
                        onSelect = { minutes, incrementSeconds ->
                            selectedTime = minutes
                            selectedIncrement = incrementSeconds
                            onFeedback()
                        }
                    )
                }
            }

            if (is1PMode) {
                Spacer(modifier = Modifier.height(16.dp))

                // Play As Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(cardPadding)) {
                        Text(
                            text = "Play As",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val playAsSides = listOf(Side.WHITE to "White", Side.BLACK to "Black")
                        if (stackTwoColChips) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                playAsSides.forEach { (side, label) ->
                                    val isSelected = selectedColor == side
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedColor = side
                                                onFeedback()
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF93A8D6))
                                                    .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Image(
                                                    painter = painterResource(
                                                        id = if (side == Side.WHITE) R.drawable.piece_wk else R.drawable.piece_bk
                                                    ),
                                                    contentDescription = "$label King",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else colors.textBody
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                playAsSides.forEach { (side, label) ->
                                    val isSelected = selectedColor == side
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedColor = side
                                                onFeedback()
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF93A8D6))
                                                    .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Image(
                                                    painter = painterResource(
                                                        id = if (side == Side.WHITE) R.drawable.piece_wk else R.drawable.piece_bk
                                                    ),
                                                    contentDescription = "$label King",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else colors.textBody
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Engine Strength Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(cardPadding)) {
                        EngineStrengthSlider(
                            elo = selectedElo,
                            onEloChange = { selectedElo = it },
                            onFeedback = onFeedback
                        )
                        Spacer(modifier = Modifier.height(10.dp))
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
                
                if (selectedTime == 0) {
                    Spacer(modifier = Modifier.height(16.dp))

                    // Max Think Time Card (only shown for Unlimited time control)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(cardPadding)) {
                            val thinkTimeLabel = if (selectedMaxThinkTime == 61) "No Limit (Max)" else "$selectedMaxThinkTime sec"
                            AdaptiveSliderHeader(
                                title = "Engine Think Time Per Move",
                                valueText = thinkTimeLabel
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            AppCircularSlider(
                                value = selectedMaxThinkTime,
                                valueRange = 3..61,
                                onValueChange = { selectedMaxThinkTime = it },
                                contentDescription = "Engine Think Time Per Move",
                                stateDescription = thinkTimeLabel,
                                onFeedback = onFeedback
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            AdaptiveSliderRangeRow(
                                minLabel = "3 sec",
                                maxLabel = "No Limit (Max)",
                                highlightMin = selectedMaxThinkTime == 3,
                                highlightMax = selectedMaxThinkTime == 61,
                                onMinClick = {
                                    if (selectedMaxThinkTime != 3) {
                                        selectedMaxThinkTime = 3
                                        onFeedback()
                                    }
                                },
                                onMaxClick = {
                                    if (selectedMaxThinkTime != 61) {
                                        selectedMaxThinkTime = 61
                                        onFeedback()
                                    }
                                }
                            )

                            if (selectedMaxThinkTime < 61) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Warning: Limiting think time restricts calculation depth, which may prevent the engine from finding the absolute best moves.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(16.dp))

                // 2P Board Piece Orientation Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(cardPadding)) {
                        Text(
                            text = "Board Setup",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Choose how pieces face for 2-player play",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (stackOrientationCards) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BoardPieceOrientation.entries.forEach { orientation ->
                                    val isSelected = selectedOrientation == orientation
                                    val rotateWhite = orientation == BoardPieceOrientation.FACE_BLACK
                                    val rotateBlack = orientation != BoardPieceOrientation.FACE_WHITE
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedOrientation = orientation
                                                onFeedback()
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 10.dp, horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Color(0xFF93A8D6))
                                                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(7.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Image(
                                                        painter = painterResource(id = R.drawable.piece_wk),
                                                        contentDescription = "White King",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                rotationZ = if (rotateWhite) 180f else 0f
                                                            }
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Color(0xFF93A8D6))
                                                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(7.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Image(
                                                        painter = painterResource(id = R.drawable.piece_bk),
                                                        contentDescription = "Black King",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                rotationZ = if (rotateBlack) 180f else 0f
                                                            }
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = orientation.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSelected) Color.White else colors.textBody
                                                )
                                                Text(
                                                    text = orientation.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isSelected) Color(0xFFD8E5FF) else colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BoardPieceOrientation.entries.forEach { orientation ->
                                    val isSelected = selectedOrientation == orientation
                                    val rotateWhite = orientation == BoardPieceOrientation.FACE_BLACK
                                    val rotateBlack = orientation != BoardPieceOrientation.FACE_WHITE
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedOrientation = orientation
                                                onFeedback()
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Color(0xFF93A8D6))
                                                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(7.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Image(
                                                        painter = painterResource(id = R.drawable.piece_wk),
                                                        contentDescription = "White King",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                rotationZ = if (rotateWhite) 180f else 0f
                                                            }
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Color(0xFF93A8D6))
                                                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(7.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Image(
                                                        painter = painterResource(id = R.drawable.piece_bk),
                                                        contentDescription = "Black King",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                rotationZ = if (rotateBlack) 180f else 0f
                                                            }
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = orientation.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else colors.textBody,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2
                                            )
                                            Text(
                                                text = orientation.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSelected) Color(0xFFD8E5FF) else colors.textSecondary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))

                // Hints Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(cardPadding)) {
                        Text(
                            text = "Engine Hints",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val hintOptions = listOf(true to "Allow Hints", false to "No Hints")
                        if (stackTwoColChips) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                hintOptions.forEach { (enabled, label) ->
                                    val isSelected = allowHints == enabled
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                allowHints = enabled
                                                onFeedback()
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else colors.textBody,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                hintOptions.forEach { (enabled, label) ->
                                    val isSelected = allowHints == enabled
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                allowHints = enabled
                                                onFeedback()
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else colors.textBody,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            ElevatedButton(
                onClick = { 
                    val maxThinkTime = if (selectedTime == 0) selectedMaxThinkTime.takeIf { it <= 60 } else null
                    onStartGame(selectedTime, selectedIncrement, selectedColor, selectedElo, selectedOrientation, allowHints, maxThinkTime) 
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = colors.buttonPrimaryBg,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Text(
                    text = "Start Game",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
