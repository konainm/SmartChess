package com.example.stockfishchess.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.game.MoveClassification
import com.example.stockfishchess.ui.theme.LocalAppColors

private val StarBadgeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BestMoveStar",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 2.6f)
            lineTo(14.9f, 8.5f)
            lineTo(21.4f, 9.45f)
            lineTo(16.7f, 14.05f)
            lineTo(17.8f, 20.5f)
            lineTo(12f, 17.45f)
            lineTo(6.2f, 20.5f)
            lineTo(7.3f, 14.05f)
            lineTo(2.6f, 9.45f)
            lineTo(9.1f, 8.5f)
            close()
        }
    }.build()
}

private val BookBadgeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BookMove",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            // Left page
            moveTo(3.5f, 5.5f)
            curveTo(6.3f, 5.5f, 9.3f, 6.2f, 11.3f, 7.6f)
            verticalLineTo(19.2f)
            curveTo(9.3f, 17.9f, 6.3f, 17.2f, 3.5f, 17.2f)
            close()
            // Right page
            moveTo(20.5f, 5.5f)
            curveTo(17.7f, 5.5f, 14.7f, 6.2f, 12.7f, 7.6f)
            verticalLineTo(19.2f)
            curveTo(14.7f, 17.9f, 17.7f, 17.2f, 20.5f, 17.2f)
            close()
        }
    }.build()
}

private val ThumbsUpBadgeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ExcellentThumbsUp",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            // Cuff
            moveTo(2.5f, 10.5f)
            horizontalLineTo(6.2f)
            verticalLineTo(20.5f)
            horizontalLineTo(2.5f)
            close()
            // Hand & raised thumb
            moveTo(21.2f, 11.2f)
            curveTo(21.2f, 10.1f, 20.3f, 9.2f, 19.2f, 9.2f)
            horizontalLineTo(14.1f)
            lineTo(14.9f, 5.4f)
            curveTo(15.0f, 4.9f, 14.9f, 4.3f, 14.5f, 3.9f)
            lineTo(13.6f, 3.0f)
            lineTo(8.1f, 8.6f)
            curveTo(7.8f, 8.9f, 7.6f, 9.4f, 7.6f, 9.9f)
            verticalLineTo(18.5f)
            curveTo(7.6f, 19.6f, 8.5f, 20.5f, 9.6f, 20.5f)
            horizontalLineTo(17.3f)
            curveTo(18.1f, 20.5f, 18.8f, 20.0f, 19.1f, 19.3f)
            lineTo(21.1f, 13.7f)
            curveTo(21.2f, 13.4f, 21.2f, 13.1f, 21.2f, 12.8f)
            close()
        }
    }.build()
}

private val CheckBadgeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GoodCheck",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(9.2f, 16.4f)
            lineTo(5.0f, 12.2f)
            lineTo(3.1f, 14.1f)
            lineTo(9.2f, 20.2f)
            lineTo(21.0f, 8.4f)
            lineTo(19.1f, 6.5f)
            close()
        }
    }.build()
}

private val MissCrossBadgeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MissCross",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(19.0f, 6.8f)
            lineTo(17.2f, 5.0f)
            lineTo(12.0f, 10.2f)
            lineTo(6.8f, 5.0f)
            lineTo(5.0f, 6.8f)
            lineTo(10.2f, 12.0f)
            lineTo(5.0f, 17.2f)
            lineTo(6.8f, 19.0f)
            lineTo(12.0f, 13.8f)
            lineTo(17.2f, 19.0f)
            lineTo(19.0f, 17.2f)
            lineTo(13.8f, 12.0f)
            close()
        }
    }.build()
}

private val ForcedArrowBadgeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ForcedMoveArrow",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(4.2f, 9.4f)
            curveTo(4.2f, 8.7f, 4.75f, 8.15f, 5.45f, 8.15f)
            horizontalLineTo(12.1f)
            verticalLineTo(5.15f)
            curveTo(12.1f, 4.35f, 13.02f, 3.92f, 13.64f, 4.44f)
            lineTo(20.15f, 11.24f)
            curveTo(20.58f, 11.66f, 20.58f, 12.34f, 20.15f, 12.76f)
            lineTo(13.64f, 19.56f)
            curveTo(13.02f, 20.08f, 12.1f, 19.65f, 12.1f, 18.85f)
            verticalLineTo(15.85f)
            horizontalLineTo(5.45f)
            curveTo(4.75f, 15.85f, 4.2f, 15.3f, 4.2f, 14.6f)
            close()
        }
    }.build()
}

private val ForcedBadgeDarkColor = Color(0xFF769170)
private val ForcedBadgeLightColor = Color(0xFF678262)

@Composable
fun ForcedMoveBadge(
    size: Dp,
    modifier: Modifier = Modifier,
    onBoardSquare: Boolean = false
) {
    val isDark = LocalAppColors.current.isDark
    val badgeColor = if (isDark) ForcedBadgeDarkColor else ForcedBadgeLightColor
    val borderColor = when {
        onBoardSquare -> Color(0xF5FFFFFF)
        isDark -> Color(0xEEFFFFFF)
        else -> Color(0x380F172A)
    }
    val borderWidth = if (size >= 20.dp) 1.3.dp else 1.dp

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeColor)
            .border(borderWidth, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = ForcedArrowBadgeIcon,
            contentDescription = "Forced Move",
            tint = Color.White,
            modifier = Modifier.size(size * 0.62f)
        )
    }
}

@Composable
fun MoveClassificationBadge(
    classification: MoveClassification,
    size: Dp,
    modifier: Modifier = Modifier,
    onBoardSquare: Boolean = false
) {
    val isDark = LocalAppColors.current.isDark
    val badgeColor = Color(classification.resolvedBadgeColorHex(isDark))
    val contentColor = Color(classification.badgeContentColorHex)
    val borderColor = when {
        onBoardSquare -> Color(0xF5FFFFFF)
        isDark -> Color(0xEEFFFFFF)
        else -> Color(0x380F172A)
    }
    val borderWidth = if (size >= 20.dp) 1.3.dp else 1.dp
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeColor)
            .border(borderWidth, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when (classification) {
            MoveClassification.BEST -> {
                Icon(
                    imageVector = StarBadgeIcon,
                    contentDescription = classification.label,
                    tint = contentColor,
                    modifier = Modifier.size(size * 0.64f)
                )
            }

            MoveClassification.EXCELLENT -> {
                Icon(
                    imageVector = ThumbsUpBadgeIcon,
                    contentDescription = classification.label,
                    tint = contentColor,
                    modifier = Modifier.size(size * 0.58f)
                )
            }

            MoveClassification.GOOD -> {
                Icon(
                    imageVector = CheckBadgeIcon,
                    contentDescription = classification.label,
                    tint = contentColor,
                    modifier = Modifier.size(size * 0.64f)
                )
            }

            MoveClassification.BOOK -> {
                Icon(
                    imageVector = BookBadgeIcon,
                    contentDescription = classification.label,
                    tint = contentColor,
                    modifier = Modifier.size(size * 0.62f)
                )
            }

            MoveClassification.MISS -> {
                Icon(
                    imageVector = MissCrossBadgeIcon,
                    contentDescription = classification.label,
                    tint = contentColor,
                    modifier = Modifier.size(size * 0.60f)
                )
            }

            else -> {
                val fontScaleFactor = if (classification.symbol.length > 1) 0.50f else 0.62f
                val fontSizeSp = with(density) { (size * fontScaleFactor).toSp() }
                Text(
                    text = classification.symbol,
                    color = contentColor,
                    fontSize = fontSizeSp,
                    lineHeight = fontSizeSp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
