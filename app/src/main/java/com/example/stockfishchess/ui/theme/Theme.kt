package com.example.stockfishchess.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class AppColors(
    val isDark: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val activeCardBorder: Color,
    val chipUnselectedBg: Color,
    val chipUnselectedBorder: Color,
    val chipSelectedBg: Color,
    val chipSelectedBorder: Color,
    val buttonPrimaryBg: Color,
    val buttonDisabledBg: Color,
    val buttonDisabledText: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textBody: Color,
    val accent: Color,
    val boardBorder: Color,
    val progressTrack: Color,
    val progressActive: Color,
    val progressHigh: Color,
    val divider: Color,
    val dialogBg: Color,
    val moveHighlightBg: Color
) {
    val backgroundBrush: Brush = Brush.verticalGradient(colors = listOf(bgTop, bgMid, bgBottom))
    val cardElevation: Dp = if (isDark) 0.dp else 3.dp
}

val AppDarkColors = AppColors(
    isDark = true,
    bgTop = Color(0xFF070C20),
    bgMid = Color(0xFF0E183C),
    bgBottom = Color(0xFF080D22),
    cardBg = Color(0xFF121D47),
    cardBorder = Color(0x444EE2FF),
    activeCardBorder = Color(0xFF8CF0FF),
    chipUnselectedBg = Color(0xFF0B1330),
    chipUnselectedBorder = Color(0x336C85CC),
    chipSelectedBg = Color(0xFF2848A8),
    chipSelectedBorder = Color(0xFF6CF2FF),
    buttonPrimaryBg = Color(0xFF2848A8),
    buttonDisabledBg = Color(0xFF121D47),
    buttonDisabledText = Color(0x559AB2E8),
    textPrimary = Color.White,
    textSecondary = Color(0xFF9AB2E8),
    textBody = Color(0xFFB8D4FF),
    accent = Color(0xFF8CF0FF),
    boardBorder = Color(0x664EE2FF),
    progressTrack = Color(0xFF121D47),
    progressActive = Color(0xFF4F7EFF),
    progressHigh = Color(0xFF6CF2FF),
    divider = Color(0x334EE2FF),
    dialogBg = Color(0xFF121D47),
    moveHighlightBg = Color(0xFF2848A8)
)

val AppLightColors = AppColors(
    isDark = false,
    bgTop = Color(0xFFE6EEFD),
    bgMid = Color(0xFFD8E4FC),
    bgBottom = Color(0xFFECF2FE),
    cardBg = Color(0xFFFFFFFF),
    cardBorder = Color(0x472848A8),
    activeCardBorder = Color(0xFF1D4ED8),
    chipUnselectedBg = Color(0xFFE9F0FD),
    chipUnselectedBorder = Color(0x442848A8),
    chipSelectedBg = Color(0xFF2848A8),
    chipSelectedBorder = Color(0xFF1E3A8A),
    buttonPrimaryBg = Color(0xFF2848A8),
    buttonDisabledBg = Color(0xFFD6E0F5),
    buttonDisabledText = Color(0x9933476E),
    textPrimary = Color(0xFF0A1433),
    textSecondary = Color(0xFF33476E),
    textBody = Color(0xFF1A2D57),
    accent = Color(0xFF1D4ED8),
    boardBorder = Color(0x702848A8),
    progressTrack = Color(0xFFD0DDF7),
    progressActive = Color(0xFF2848A8),
    progressHigh = Color(0xFF0284C7),
    divider = Color(0x2E2848A8),
    dialogBg = Color(0xFFFFFFFF),
    moveHighlightBg = Color(0xFFCDE0FF)
)

val LocalAppColors = staticCompositionLocalOf { AppDarkColors }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8CF0FF),
    secondary = Color(0xFF4F7EFF),
    tertiary = Color(0xFF7C4DFF),
    background = Color(0xFF070C20),
    surface = Color(0xFF121D47),
    inverseSurface = Color(0xFF1E2952),
    inverseOnSurface = Color(0xFFFFFFFF)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2848A8),
    secondary = Color(0xFF1A56DB),
    tertiary = Color(0xFF5B3CE8),
    background = Color(0xFFF3F6FF),
    surface = Color(0xFFFFFFFF),
    inverseSurface = Color(0xFF0F172A),
    inverseOnSurface = Color(0xFFFFFFFF)
)

@Composable
fun StockfishChessTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val appColors = if (darkTheme) AppDarkColors else AppLightColors

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
