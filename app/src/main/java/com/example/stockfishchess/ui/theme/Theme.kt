package com.example.stockfishchess.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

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
    val backgroundBrush: Brush
        get() = Brush.verticalGradient(colors = listOf(bgTop, bgMid, bgBottom))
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
    bgTop = Color(0xFFF3F6FF),
    bgMid = Color(0xFFE5EDFE),
    bgBottom = Color(0xFFEEF3FD),
    cardBg = Color(0xFFFFFFFF),
    cardBorder = Color(0x332848A8),
    activeCardBorder = Color(0xFF1A56DB),
    chipUnselectedBg = Color(0xFFF0F4FC),
    chipUnselectedBorder = Color(0x332848A8),
    chipSelectedBg = Color(0xFF2848A8),
    chipSelectedBorder = Color(0xFF1E3A8A),
    buttonPrimaryBg = Color(0xFF2848A8),
    buttonDisabledBg = Color(0xFFDDE5F7),
    buttonDisabledText = Color(0x884A5E8A),
    textPrimary = Color(0xFF0B1538),
    textSecondary = Color(0xFF4A5E8A),
    textBody = Color(0xFF253B6B),
    accent = Color(0xFF1A56DB),
    boardBorder = Color(0x552848A8),
    progressTrack = Color(0xFFD8E2FA),
    progressActive = Color(0xFF2848A8),
    progressHigh = Color(0xFF0284C7),
    divider = Color(0x222848A8),
    dialogBg = Color(0xFFFFFFFF),
    moveHighlightBg = Color(0xFFD9E6FF)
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
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val appColors = if (darkTheme) AppDarkColors else AppLightColors

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
