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

@Composable
fun MoveClassificationBadge(
    classification: MoveClassification,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val badgeColor = Color(classification.badgeColorHex)
    val borderWidth = if (size >= 20.dp) 1.3.dp else 1.dp
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeColor)
            .border(borderWidth, Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when (classification) {
            MoveClassification.BEST -> {
                Icon(
                    imageVector = StarBadgeIcon,
                    contentDescription = classification.label,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.64f)
                )
            }

            MoveClassification.BOOK -> {
                Icon(
                    imageVector = BookBadgeIcon,
                    contentDescription = classification.label,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.62f)
                )
            }

            else -> {
                val fontScaleFactor = if (classification.symbol.length > 1) 0.50f else 0.62f
                val fontSizeSp = with(density) { (size * fontScaleFactor).toSp() }
                Text(
                    text = classification.symbol,
                    color = Color.White,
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
