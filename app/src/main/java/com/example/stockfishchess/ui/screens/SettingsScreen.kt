package com.example.stockfishchess.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.BuildConfig
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.example.stockfishchess.utils.BoardStyle
import com.example.stockfishchess.utils.ThemeMode
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material3.ElevatedButton
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback

@Composable
fun SettingsScreen(
    soundFeedbackEnabled: Boolean,
    hapticsEnabled: Boolean,
    showCpuUsage: Boolean,
    preMoveEnabled: Boolean,
    themeMode: ThemeMode,
    boardStyle: BoardStyle,
    onPreviewSound: () -> Unit = {},
    onThemeModePreview: (ThemeMode?) -> Unit = {},
    onSaveSettings: (Boolean, Boolean, Boolean, Boolean, ThemeMode, BoardStyle) -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current

    var localSoundFeedbackEnabled by remember { mutableStateOf(soundFeedbackEnabled) }
    var localHapticsEnabled by remember { mutableStateOf(hapticsEnabled) }
    var localShowCpuUsage by remember { mutableStateOf(showCpuUsage) }
    var localPreMoveEnabled by remember { mutableStateOf(preMoveEnabled) }
    var localThemeMode by remember { mutableStateOf(themeMode) }
    var localBoardStyle by remember { mutableStateOf(boardStyle) }
    var didSave by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (!didSave) {
                onThemeModePreview(null)
            }
        }
    }

    fun triggerHaptic() {
        if (localHapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasChanges = localSoundFeedbackEnabled != soundFeedbackEnabled ||
        localHapticsEnabled != hapticsEnabled ||
        localShowCpuUsage != showCpuUsage ||
        localPreMoveEnabled != preMoveEnabled ||
        localThemeMode != themeMode ||
        localBoardStyle != boardStyle

    androidx.activity.compose.BackHandler(enabled = hasChanges) {
        showDiscardDialog = true
    }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = if (maxWidth < 360.dp) 14.dp else 24.dp
        val cardPadding = if (maxWidth < 360.dp) 14.dp else 20.dp
        val stackThemeModes = fontScale >= 1.4f && maxWidth < 360.dp
        val singleColBoardStyles = fontScale >= 1.4f && maxWidth < 360.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(horizontal = horizontalPadding, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppBackButtonRow(
                onBack = {
                    triggerHaptic()
                    if (hasChanges) {
                        showDiscardDialog = true
                    } else {
                        onBack()
                    }
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Theme Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(cardPadding)) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    if (stackThemeModes) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val isSelected = localThemeMode == mode
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            localThemeMode = mode
                                            onThemeModePreview(mode)
                                            triggerHaptic()
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.bodySmall,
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val isSelected = localThemeMode == mode
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            localThemeMode = mode
                                            onThemeModePreview(mode)
                                            triggerHaptic()
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.bodySmall,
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

            Spacer(modifier = Modifier.height(16.dp))

            // Board Style Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(cardPadding)) {
                    Text(
                        text = "Board Style",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Customize the colors of the chess board.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    
                    val boardCols = if (singleColBoardStyles) 1 else 2
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BoardStyle.entries.chunked(boardCols).forEach { rowStyles ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowStyles.forEach { style ->
                                    val isSelected = localBoardStyle == style
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                localBoardStyle = style
                                                triggerHaptic()
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            // Mini board preview
                                            val previewLight = Color(style.resolvedLightColor(colors.isDark))
                                            val previewDark = Color(style.resolvedDarkColor(colors.isDark))
                                            Row(modifier = Modifier.size(24.dp)) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Box(modifier = Modifier.weight(1f).fillMaxWidth().background(previewLight))
                                                    Box(modifier = Modifier.weight(1f).fillMaxWidth().background(previewDark))
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Box(modifier = Modifier.weight(1f).fillMaxWidth().background(previewDark))
                                                    Box(modifier = Modifier.weight(1f).fillMaxWidth().background(previewLight))
                                                }
                                            }
                                            Text(
                                                text = style.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else colors.textBody
                                            )
                                        }
                                    }
                                }
                                // Fill empty space if odd number of styles
                                if (boardCols == 2 && rowStyles.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Preferences Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(cardPadding)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Sound Feedback", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Subtle wood and chess clock sounds on moves and game events.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        Switch(
                            checked = localSoundFeedbackEnabled,
                            onCheckedChange = {
                                localSoundFeedbackEnabled = it
                                triggerHaptic()
                                if (it) onPreviewSound()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.buttonPrimaryBg
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Haptic Feedback", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Subtle vibration on moves, sliders, and button taps.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        Switch(
                            checked = localHapticsEnabled,
                            onCheckedChange = {
                                localHapticsEnabled = it
                                triggerHaptic()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.buttonPrimaryBg
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Engine CPU Usage Bar", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Show live CPU load whenever the engine is active.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        Switch(
                            checked = localShowCpuUsage,
                            onCheckedChange = {
                                localShowCpuUsage = it
                                triggerHaptic()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.buttonPrimaryBg
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Pre-Move", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Queue a move during your opponent's turn (not available in Local Multiplayer).", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        Switch(
                            checked = localPreMoveEnabled,
                            onCheckedChange = {
                                localPreMoveEnabled = it
                                triggerHaptic()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.buttonPrimaryBg
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            ElevatedButton(
                onClick = {
                    didSave = true
                    triggerHaptic()
                    onSaveSettings(
                        localSoundFeedbackEnabled,
                        localHapticsEnabled,
                        localShowCpuUsage,
                        localPreMoveEnabled,
                        localThemeMode,
                        localBoardStyle
                    )
                    onBack()
                },
                enabled = hasChanges,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = colors.buttonPrimaryBg,
                    contentColor = Color.White,
                    disabledContainerColor = colors.buttonDisabledBg,
                    disabledContentColor = colors.buttonDisabledText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Text(
                    text = "Save Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Version ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )
        }
    }

    if (showDiscardDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Unsaved Changes", fontWeight = FontWeight.Bold) },
            text = { Text("You have unsaved changes. Do you want to discard them?") },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        triggerHaptic()
                        showDiscardDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        triggerHaptic()
                        showDiscardDialog = false
                        onThemeModePreview(null)
                        onBack()
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = Color(0xFFB3261E),
                        contentColor = Color.White
                    )
                ) {
                    Text("Discard")
                }
            }
        )
    }
}
