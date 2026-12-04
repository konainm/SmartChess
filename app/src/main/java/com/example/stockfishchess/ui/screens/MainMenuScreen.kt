package com.example.stockfishchess.ui.screens

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.R
import kotlin.math.min

import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.size

@Composable
fun StockfishHeroLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.smart_chess_logo),
        contentDescription = "SMART CHESS logo",
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
fun MainMenuScreen(
    on1PClick: () -> Unit,
    on2PClick: () -> Unit,
    onCustomSetupClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.backgroundBrush)
    ) {
        val isWideLayout = maxWidth > maxHeight && maxWidth >= 560.dp

        val menuButtonColors = ButtonDefaults.elevatedButtonColors(
            containerColor = colors.buttonPrimaryBg,
            contentColor = Color.White
        )
        val secondaryButtonColors = ButtonDefaults.elevatedButtonColors(
            containerColor = colors.chipSelectedBg,
            contentColor = Color.White
        )
        val tertiaryButtonColors = ButtonDefaults.elevatedButtonColors(
            containerColor = colors.chipUnselectedBg,
            contentColor = colors.textPrimary
        )

        if (isWideLayout) {
            val needsScroll = maxHeight < 360.dp
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (needsScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(32.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    StockfishHeroLogo(modifier = Modifier.fillMaxSize(0.9f))
                }

                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    MainMenuButtons(
                        menuButtonColors = menuButtonColors,
                        secondaryButtonColors = secondaryButtonColors,
                        tertiaryButtonColors = tertiaryButtonColors,
                        on1PClick = on1PClick,
                        on2PClick = on2PClick,
                        onCustomSetupClick = onCustomSetupClick,
                        onSettingsClick = onSettingsClick
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    FooterCredits()
                }
            }
        } else {
            val needsScroll = maxHeight < 580.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (needsScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(if (needsScroll) 10.dp else 20.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = !needsScroll)
                        .height(if (needsScroll) 260.dp else 0.dp),
                    contentAlignment = Alignment.Center
                ) {
                    StockfishHeroLogo(modifier = Modifier.fillMaxSize(0.85f).padding(8.dp))
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 400.dp)
                        .padding(start = 32.dp, end = 32.dp, top = 4.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MainMenuButtons(
                        menuButtonColors = menuButtonColors,
                        secondaryButtonColors = secondaryButtonColors,
                        tertiaryButtonColors = tertiaryButtonColors,
                        on1PClick = on1PClick,
                        on2PClick = on2PClick,
                        onCustomSetupClick = onCustomSetupClick,
                        onSettingsClick = onSettingsClick
                    )

                    Spacer(modifier = Modifier.height(if (needsScroll) 16.dp else 24.dp))
                    FooterCredits()
                }
            }
        }
    }
}

@Composable
private fun MainMenuButtons(
    menuButtonColors: androidx.compose.material3.ButtonColors,
    secondaryButtonColors: androidx.compose.material3.ButtonColors,
    tertiaryButtonColors: androidx.compose.material3.ButtonColors,
    on1PClick: () -> Unit,
    on2PClick: () -> Unit,
    onCustomSetupClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    ElevatedButton(
        onClick = on1PClick,
        shape = RoundedCornerShape(16.dp),
        colors = menuButtonColors,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Text("1 Player (vs Engine)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }

    Spacer(modifier = Modifier.height(16.dp))

    ElevatedButton(
        onClick = on2PClick,
        shape = RoundedCornerShape(16.dp),
        colors = menuButtonColors,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Text("2 Players (Local)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }

    Spacer(modifier = Modifier.height(16.dp))

    ElevatedButton(
        onClick = onCustomSetupClick,
        shape = RoundedCornerShape(16.dp),
        colors = secondaryButtonColors,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Text("Custom Board Setup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }

    Spacer(modifier = Modifier.height(16.dp))

    ElevatedButton(
        onClick = onSettingsClick,
        shape = RoundedCornerShape(16.dp),
        colors = tertiaryButtonColors,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FooterCredits() {
    val colors = com.example.stockfishchess.ui.theme.LocalAppColors.current
    val uriHandler = LocalUriHandler.current
    val haptic = LocalHapticFeedback.current

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Powered by Stockfish 19",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Developed by konainm | ",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Text(
                text = "GitHub",
                style = MaterialTheme.typography.bodySmall,
                color = colors.accent,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    uriHandler.openUri("https://github.com/konainm/SmartChess")
                }
            )
        }
    }
}

@Preview(name = "Smart Chess Logo Light Background", showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
fun SmartChessLogoLightPreview() {
    Box(
        modifier = Modifier
            .size(240.dp)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        StockfishHeroLogo(modifier = Modifier.fillMaxSize())
    }
}

@Preview(name = "Smart Chess Logo Dark Background", showBackground = true, backgroundColor = 0xFF0B1021)
@Composable
fun SmartChessLogoDarkPreview() {
    Box(
        modifier = Modifier
            .size(240.dp)
            .background(Color(0xFF0B1021)),
        contentAlignment = Alignment.Center
    ) {
        StockfishHeroLogo(modifier = Modifier.fillMaxSize())
    }
}