package com.example.stockfishchess.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.R
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.example.stockfishchess.ui.theme.StockfishChessTheme

private val SettingsGearIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SettingsGear",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(19.14f, 12.94f)
            curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
            curveTo(19.2f, 11.68f, 19.18f, 11.36f, 19.13f, 11.06f)
            lineTo(21.16f, 9.48f)
            curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f)
            lineTo(19.36f, 5.55f)
            curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f)
            lineTo(16.38f, 6.29f)
            curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f)
            lineTo(14.4f, 2.81f)
            curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f)
            horizontalLineTo(10.08f)
            curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f)
            lineTo(9.25f, 5.35f)
            curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
            lineTo(5.24f, 5.33f)
            curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f)
            lineTo(2.74f, 8.87f)
            curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
            lineTo(4.89f, 11.06f)
            curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
            curveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f)
            lineTo(2.84f, 14.52f)
            curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
            lineTo(4.64f, 18.45f)
            curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
            lineTo(7.62f, 17.71f)
            curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
            lineTo(9.6f, 21.19f)
            curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
            horizontalLineTo(13.92f)
            curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f)
            lineTo(14.75f, 18.65f)
            curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f)
            lineTo(18.76f, 18.67f)
            curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f)
            lineTo(21.27f, 15.13f)
            curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f)
            lineTo(19.14f, 12.94f)
            close()
            moveTo(12f, 15.6f)
            curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
            curveTo(8.4f, 10.02f, 10.02f, 8.4f, 12f, 8.4f)
            curveTo(13.98f, 8.4f, 15.6f, 10.02f, 15.6f, 12f)
            curveTo(15.6f, 13.98f, 13.98f, 15.6f, 12f, 15.6f)
            close()
        }
    }.build()
}

private val LoadFolderIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LoadFolder",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(10f, 4f)
            horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            horizontalLineTo(20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            verticalLineTo(8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
            horizontalLineTo(12f)
            lineTo(10f, 4f)
            close()
        }
    }.build()
}

private val BoardGridIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BoardGrid",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(3f, 3f)
            horizontalLineTo(11f)
            verticalLineTo(11f)
            horizontalLineTo(3f)
            close()
            moveTo(13f, 13f)
            horizontalLineTo(21f)
            verticalLineTo(21f)
            horizontalLineTo(13f)
            close()
            moveTo(13f, 3f)
            horizontalLineTo(21f)
            verticalLineTo(5.2f)
            horizontalLineTo(15.2f)
            verticalLineTo(11f)
            horizontalLineTo(13f)
            close()
            moveTo(18.8f, 5.2f)
            horizontalLineTo(21f)
            verticalLineTo(11f)
            horizontalLineTo(15.2f)
            verticalLineTo(8.8f)
            horizontalLineTo(18.8f)
            close()
            moveTo(3f, 13f)
            horizontalLineTo(11f)
            verticalLineTo(15.2f)
            horizontalLineTo(5.2f)
            verticalLineTo(21f)
            horizontalLineTo(3f)
            close()
            moveTo(8.8f, 15.2f)
            horizontalLineTo(11f)
            verticalLineTo(21f)
            horizontalLineTo(5.2f)
            verticalLineTo(18.8f)
            horizontalLineTo(8.8f)
            close()
        }
    }.build()
}

private val ChevronRightIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChevronRight",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(10f, 6f)
            lineTo(8.59f, 7.41f)
            lineTo(13.17f, 12f)
            lineTo(8.59f, 16.59f)
            lineTo(10f, 18f)
            lineTo(16f, 12f)
            close()
        }
    }.build()
}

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
    onNearby2PClick: () -> Unit,
    onOnline2PClick: () -> Unit = {},
    onLoadGameClick: () -> Unit,
    onCustomSetupClick: () -> Unit,
    onSettingsClick: () -> Unit,
    savedGamesCount: Int = 0
) {
    val colors = LocalAppColors.current

    val infiniteTransition = rememberInfiniteTransition(label = "heroGlow")
    val glowPulseState = infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )
    val glowPulseProvider: () -> Float = { glowPulseState.value }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availableWidth = maxWidth
        val fontScale = LocalDensity.current.fontScale
        val isWideLayout = availableWidth > maxHeight && availableWidth >= 560.dp
        val stackBentoTiles = fontScale >= 1.35f || availableWidth < 340.dp
        val stackMultiplayerTiles = stackBentoTiles || fontScale >= 1.20f || availableWidth < 370.dp

        // Subtle ambient chessboard grid + radial aura backdrop (zero composition-phase redraws)
        AmbientChessBackdrop(
            isDark = colors.isDark,
            glowPulseProvider = glowPulseProvider,
            isWideLayout = isWideLayout
        )

        if (isWideLayout) {
            val wideActionWidth = availableWidth * 0.55f
            val wideStackBento = fontScale >= 1.35f || wideActionWidth < 340.dp
            val wideStackMultiplayer = wideStackBento || fontScale >= 1.20f || wideActionWidth < 370.dp
            val needsScroll = maxHeight < 460.dp || fontScale >= 1.15f || wideStackMultiplayer
            val wideLogoSize = minOf(maxHeight - 100.dp, 216.dp).coerceAtLeast(130.dp)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (needsScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .then(if (!needsScroll) Modifier.fillMaxHeight() else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    HeroMedallion(
                        logoSize = wideLogoSize,
                        glowPulseProvider = glowPulseProvider
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    FooterCredits()
                }

                Column(
                    modifier = Modifier
                        .weight(1.2f)
                        .then(if (!needsScroll) Modifier.fillMaxHeight() else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    HomeActionGrid(
                        on1PClick = on1PClick,
                        on2PClick = on2PClick,
                        onNearby2PClick = onNearby2PClick,
                        onOnline2PClick = onOnline2PClick,
                        onLoadGameClick = onLoadGameClick,
                        onCustomSetupClick = onCustomSetupClick,
                        onSettingsClick = onSettingsClick,
                        savedGamesCount = savedGamesCount,
                        stackBentoTiles = wideStackBento,
                        stackMultiplayerTiles = wideStackMultiplayer
                    )
                }
            }
        } else {
            val needsScroll = maxHeight < 720.dp || fontScale >= 1.15f || stackBentoTiles || stackMultiplayerTiles
            val targetLogoSize = when {
                fontScale >= 1.4f || maxHeight < 640.dp -> 150.dp
                maxHeight < 760.dp -> 200.dp
                else -> 240.dp
            }
            val logoSize = minOf(maxWidth - 64.dp, targetLogoSize).coerceAtLeast(120.dp)
            val horizontalPadding = if (maxWidth < 360.dp) 14.dp else 20.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (needsScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = horizontalPadding, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Hero medallion centered in available upper space
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!needsScroll) Modifier.weight(1f) else Modifier.padding(vertical = 10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    HeroMedallion(
                        logoSize = logoSize,
                        glowPulseProvider = glowPulseProvider
                    )
                }

                // 1 + 2x2 Bento + compact Settings layout
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HomeActionGrid(
                        on1PClick = on1PClick,
                        on2PClick = on2PClick,
                        onNearby2PClick = onNearby2PClick,
                        onOnline2PClick = onOnline2PClick,
                        onLoadGameClick = onLoadGameClick,
                        onCustomSetupClick = onCustomSetupClick,
                        onSettingsClick = onSettingsClick,
                        savedGamesCount = savedGamesCount,
                        stackBentoTiles = stackBentoTiles,
                        stackMultiplayerTiles = stackMultiplayerTiles
                    )

                    Spacer(modifier = Modifier.height(18.dp))
                    FooterCredits()
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun AmbientChessBackdrop(
    isDark: Boolean,
    glowPulseProvider: () -> Float,
    isWideLayout: Boolean
) {
    val pivotX = if (isWideLayout) 0.26f else 0.5f
    val pivotY = if (isWideLayout) 0.44f else 0.27f

    Box(modifier = Modifier.fillMaxSize()) {
        // Static fading chessboard lattice cached per size & theme
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val squareSize = size.width / 8f
                    val tileColor = if (isDark) Color(0x0B8CF0FF) else Color(0x132848A8)
                    val rowCount = minOf((size.height / squareSize).toInt() + 1, 7)
                    val rowColors = Array(rowCount) { row ->
                        val fade = (1f - (row / 7f)).coerceIn(0f, 1f)
                        tileColor.copy(alpha = tileColor.alpha * fade)
                    }
                    onDrawBehind {
                        for (row in 0 until rowCount) {
                            val rowColor = rowColors[row]
                            for (col in 0 until 8) {
                                if ((row + col) % 2 == 0) {
                                    drawRect(
                                        color = rowColor,
                                        topLeft = Offset(col * squareSize, row * squareSize),
                                        size = Size(squareSize, squareSize)
                                    )
                                }
                            }
                        }
                    }
                }
        )

        // Cached radial aura animated purely via GPU graphicsLayer scale (0 recompositions)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = glowPulseProvider()
                    transformOrigin = TransformOrigin(pivotX, pivotY)
                    scaleX = scale
                    scaleY = scale
                }
                .drawWithCache {
                    val glowCenter = Offset(size.width * pivotX, size.height * pivotY)
                    val baseRadius = size.minDimension * 0.52f
                    val brush = Brush.radialGradient(
                        colors = if (isDark) {
                            listOf(
                                Color(0x384EE2FF),
                                Color(0x1E6C5CE7),
                                Color.Transparent
                            )
                        } else {
                            listOf(
                                Color(0x3D3B82F6),
                                Color(0x1E6366F1),
                                Color.Transparent
                            )
                        },
                        center = glowCenter,
                        radius = baseRadius
                    )
                    onDrawBehind {
                        drawCircle(
                            brush = brush,
                            radius = baseRadius,
                            center = glowCenter
                        )
                    }
                }
        )
    }
}

@Composable
private fun HeroMedallion(
    logoSize: androidx.compose.ui.unit.Dp,
    glowPulseProvider: () -> Float
) {
    val colors = LocalAppColors.current
    val haloBrush = remember(colors) {
        Brush.linearGradient(
            colors = listOf(
                colors.accent.copy(alpha = if (colors.isDark) 0.35f else 0.25f),
                Color(0xFF7C4DFF).copy(alpha = if (colors.isDark) 0.25f else 0.18f),
                colors.accent.copy(alpha = if (colors.isDark) 0.35f else 0.25f)
            )
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(logoSize + 18.dp)
    ) {
        // Subtle outer halo ring animated in graphicsLayer (0 recompositions, 0 relayouts)
        Box(
            modifier = Modifier
                .size(logoSize + 10.dp)
                .graphicsLayer {
                    val pulse = glowPulseProvider()
                    val normalizedScale = 0.96f + ((pulse - 0.85f) / 0.23f) * 0.08f
                    scaleX = normalizedScale
                    scaleY = normalizedScale
                }
                .clip(CircleShape)
                .border(
                    width = if (colors.isDark) 1.dp else 1.5.dp,
                    brush = haloBrush,
                    shape = CircleShape
                )
        )
        StockfishHeroLogo(modifier = Modifier.size(logoSize))
    }
}

@Composable
private fun HomeActionGrid(
    on1PClick: () -> Unit,
    on2PClick: () -> Unit,
    onNearby2PClick: () -> Unit,
    onOnline2PClick: () -> Unit,
    onLoadGameClick: () -> Unit,
    onCustomSetupClick: () -> Unit,
    onSettingsClick: () -> Unit,
    savedGamesCount: Int,
    stackBentoTiles: Boolean = false,
    stackMultiplayerTiles: Boolean = stackBentoTiles
) {
    val colors = LocalAppColors.current

    // 1. Featured Hero CTA: Play vs Stockfish Engine
    val heroBrush = remember(colors) {
        if (colors.isDark) {
            Brush.horizontalGradient(listOf(colors.buttonPrimaryBg, colors.buttonPrimaryBg))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFF1F3FA4), Color(0xFF2D59D6)))
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        shadowElevation = if (colors.isDark) 0.dp else 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(heroBrush)
                .border(
                    width = 1.5.dp,
                    color = if (colors.isDark) colors.chipSelectedBorder.copy(alpha = 0.7f) else Color(0x6693C5FD),
                    shape = RoundedCornerShape(22.dp)
                )
                .clickable(onClick = on1PClick)
                .padding(horizontal = 18.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x28FFFFFF))
                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.piece_wk),
                        contentDescription = "Play vs Engine",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Play vs Engine",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 18.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0x26FFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ChevronRightIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    val modeBadgeBg = if (colors.isDark) Color(0xFF1A3056) else Color(0xFFDCE8FF)
    val modeBadgeText = if (colors.isDark) Color(0xFF8CF0FF) else Color(0xFF183B9C)

    // 2. Bento Row 1: Multiplayer Modes
    val nearbyIcon: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF93A8D6))
                .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_nearby_chess),
                contentDescription = "Nearby Multiplayer",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(28.dp)
            )
        }
    }
    val localIcon: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF93A8D6))
                .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.piece_rk),
                contentDescription = "Local Multiplayer",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(25.dp)
            )
        }
    }
    val onlineIcon: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF93A8D6))
                .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_online_chess),
                contentDescription = "Online Multiplayer",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(28.dp)
            )
        }
    }
    val savedGamesSubtitle = when (savedGamesCount) {
        0 -> "Saved matches"
        1 -> "1 saved game"
        else -> "$savedGamesCount saved games"
    }
    val savedIcon: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (colors.isDark) Color(0xFF1D2C64) else Color(0xFFE0E7FF)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = LoadFolderIcon,
                contentDescription = "Saved Games",
                tint = colors.accent,
                modifier = Modifier.size(21.dp)
            )
        }
    }
    val customIcon: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (colors.isDark) Color(0xFF1D2C64) else Color(0xFFE0E7FF)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = BoardGridIcon,
                contentDescription = "Custom Board",
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    if (stackMultiplayerTiles) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FullWidthModeTile(
                title = "Online Multiplayer",
                subtitle = "2P Internet",
                badgeText = "INTERNET",
                badgeColor = modeBadgeBg,
                badgeTextColor = modeBadgeText,
                onClick = onOnline2PClick,
                icon = onlineIcon
            )
            FullWidthModeTile(
                title = "Nearby Multiplayer",
                subtitle = "2P Phone-to-phone",
                badgeText = "LOCAL NETWORK",
                badgeColor = modeBadgeBg,
                badgeTextColor = modeBadgeText,
                onClick = onNearby2PClick,
                icon = nearbyIcon
            )
            FullWidthModeTile(
                title = "Local Multiplayer",
                subtitle = "2P on same device",
                badgeText = "ON DEVICE",
                badgeColor = modeBadgeBg,
                badgeTextColor = modeBadgeText,
                onClick = on2PClick,
                icon = localIcon
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MultiplayerBentoTile(
                title = "Online Multiplayer",
                subtitle = "2P Internet",
                badgeText = "INTERNET",
                badgeColor = modeBadgeBg,
                badgeTextColor = modeBadgeText,
                onClick = onOnline2PClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = onlineIcon
            )

            MultiplayerBentoTile(
                title = "Nearby Multiplayer",
                subtitle = "2P Phone-to-phone",
                badgeText = "LOCAL NETWORK",
                badgeColor = modeBadgeBg,
                badgeTextColor = modeBadgeText,
                onClick = onNearby2PClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = nearbyIcon
            )

            MultiplayerBentoTile(
                title = "Local Multiplayer",
                subtitle = "2P on same device",
                badgeText = "ON DEVICE",
                badgeColor = modeBadgeBg,
                badgeTextColor = modeBadgeText,
                onClick = on2PClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = localIcon
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // 3. Bento Row 2: Load Game & Custom Board
    if (stackBentoTiles) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FullWidthModeTile(
                title = "Saved Games",
                subtitle = savedGamesSubtitle,
                onClick = onLoadGameClick,
                icon = savedIcon
            )
            FullWidthModeTile(
                title = "Custom Board",
                subtitle = "Setup any position",
                onClick = onCustomSetupClick,
                icon = customIcon
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BentoModeTile(
                title = "Saved Games",
                subtitle = savedGamesSubtitle,
                onClick = onLoadGameClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = savedIcon
            )

            BentoModeTile(
                title = "Custom Board",
                subtitle = "Setup any position",
                onClick = onCustomSetupClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = customIcon
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // 4. Compact Full-Width Settings Bar
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onSettingsClick),
        shape = RoundedCornerShape(18.dp),
        color = colors.cardBg.copy(alpha = if (colors.isDark) 0.90f else 1f),
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (colors.isDark) Color(0xFF1A2552) else Color(0xFFE2E8F0)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SettingsGearIcon,
                    contentDescription = "Settings",
                    tint = colors.accent,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Appearance, board style, and gameplay",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = ChevronRightIcon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun FullWidthModeTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeColor: Color = Color.Transparent,
    badgeTextColor: Color = Color.Unspecified,
    icon: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = colors.cardBg.copy(alpha = if (colors.isDark) 0.90f else 1f),
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            color = badgeTextColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = ChevronRightIcon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun MultiplayerBentoTile(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    badgeTextColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = modifier
            .heightIn(min = 132.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = colors.cardBg.copy(alpha = if (colors.isDark) 0.90f else 1f),
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                icon()
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.25.sp,
                        color = badgeTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 12.sp,
                    lineHeight = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BentoModeTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeColor: Color = Color.Transparent,
    badgeTextColor: Color = Color.Unspecified,
    icon: @Composable () -> Unit
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = modifier
            .heightIn(min = 118.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = colors.cardBg.copy(alpha = if (colors.isDark) 0.90f else 1f),
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = if (colors.isDark) 0.dp else 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 118.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                icon()
                if (badgeText != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            color = badgeTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FooterCredits() {
    val colors = LocalAppColors.current

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Powered by Stockfish 19",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Developed by konainm",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Preview(name = "Home Screen Dark", showBackground = true, widthDp = 412, heightDp = 892)
@Composable
fun MainMenuDarkPreview() {
    StockfishChessTheme(darkTheme = true) {
        Box(modifier = Modifier.fillMaxSize().background(LocalAppColors.current.backgroundBrush)) {
            MainMenuScreen({}, {}, {}, {}, {}, {}, {}, savedGamesCount = 3)
        }
    }
}

@Preview(name = "Home Screen Light", showBackground = true, widthDp = 412, heightDp = 892)
@Composable
fun MainMenuLightPreview() {
    StockfishChessTheme(darkTheme = false) {
        Box(modifier = Modifier.fillMaxSize().background(LocalAppColors.current.backgroundBrush)) {
            MainMenuScreen({}, {}, {}, {}, {}, {}, {}, savedGamesCount = 3)
        }
    }
}
