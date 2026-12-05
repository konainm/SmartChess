package com.example.stockfishchess.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.R
import com.example.stockfishchess.game.BoardPieceOrientation
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.example.stockfishchess.utils.DeviceInfo
import com.github.bhlangonijr.chesslib.Side
import kotlin.math.roundToInt

internal fun formatStrengthLabel(elo: Int): String = when {
    elo <= 500 -> "Min"
    elo >= 3650 -> "3650 ELO (Max)"
    elo < 1100 -> "Beginner"
    elo < 1700 -> "Intermediate"
    elo < 2300 -> "Advanced"
    elo < 2900 -> "Master"
    else -> "Grandmaster"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameSetupScreen(
    is1PMode: Boolean,
    onFeedback: () -> Unit = {},
    onBack: () -> Unit = {},
    onStartGame: (timeMinutes: Int, playerColor: Side, elo: Int, pieceOrientation: BoardPieceOrientation, allowHints: Boolean, maxThinkTimeSeconds: Int?) -> Unit
) {
    val colors = LocalAppColors.current
    var selectedTime by rememberSaveable { mutableIntStateOf(0) }
    var selectedColor by rememberSaveable { mutableStateOf(Side.WHITE) }
    var selectedElo by rememberSaveable { mutableFloatStateOf(3650f) }
    var selectedMaxThinkTime by rememberSaveable { mutableFloatStateOf(61f) }
    var selectedOrientation by rememberSaveable { mutableStateOf(BoardPieceOrientation.FACE_WHITE) }
    var allowHints by rememberSaveable { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(horizontal = 24.dp, vertical = 16.dp),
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
                text = if (is1PMode) "1 Player Setup" else "2 Player Setup",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (is1PMode) "Play vs Engine" else "Pass & Play Local Match",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accent
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Time Control Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Time Control",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    val timeOptions = listOf(5 to "5 Min", 10 to "10 Min", 15 to "15 Min", 0 to "Unlimited")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        timeOptions.forEach { (minutes, label) ->
                            val isSelected = selectedTime == minutes
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedTime = minutes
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
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else colors.textBody
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (is1PMode) {
                Spacer(modifier = Modifier.height(16.dp))

                // Play As Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Play As",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            listOf(Side.WHITE to "White", Side.BLACK to "Black").forEach { (side, label) ->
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
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Engine ELO Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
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
                        Spacer(modifier = Modifier.height(8.dp))
                        val sliderColors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.progressActive,
                            inactiveTrackColor = colors.chipUnselectedBg,
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent
                        )
                        Slider(
                            value = selectedElo,
                            onValueChange = { raw ->
                                val snapped = ((raw / 50f).roundToInt() * 50).coerceIn(500, 3650)
                                if (snapped != selectedElo.roundToInt()) {
                                    selectedElo = snapped.toFloat()
                                    onFeedback()
                                }
                            },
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
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Max Think Time Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Engine Think Time Per Move",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            val thinkTimeValue = selectedMaxThinkTime.roundToInt()
                            Text(
                                text = if (thinkTimeValue == 61) "No Limit (Max)" else "$thinkTimeValue sec",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.accent
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val sliderColors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.progressActive,
                            inactiveTrackColor = colors.chipUnselectedBg,
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent
                        )
                        Slider(
                            value = selectedMaxThinkTime,
                            onValueChange = { raw ->
                                val snapped = raw.roundToInt()
                                if (snapped != selectedMaxThinkTime.roundToInt()) {
                                    selectedMaxThinkTime = snapped.toFloat()
                                    onFeedback()
                                }
                            },
                            valueRange = 3f..61f,
                            steps = 57,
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
                            Text("3 sec", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Text("No Limit (Max)", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }

                        if (selectedMaxThinkTime < 61f) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Warning: Limiting think time restricts calculation depth, which may prevent the engine from finding the absolute best moves.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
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
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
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
                                            maxLines = 1
                                        )
                                        Text(
                                            text = orientation.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) Color(0xFFD8E5FF) else colors.textSecondary,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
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
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Engine Hints",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            listOf(true to "Allow Hints", false to "No Hints").forEach { (enabled, label) ->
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
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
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

            Spacer(modifier = Modifier.height(28.dp))

            ElevatedButton(
                onClick = { 
                    val maxThinkTime = selectedMaxThinkTime.roundToInt().takeIf { it <= 60 }
                    onStartGame(selectedTime, selectedColor, selectedElo.toInt(), selectedOrientation, allowHints, maxThinkTime) 
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = colors.buttonPrimaryBg,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    text = "Start Game",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
