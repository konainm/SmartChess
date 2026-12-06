package com.example.stockfishchess.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.game.TimeControlPreset
import com.example.stockfishchess.game.TimeControls
import com.example.stockfishchess.ui.theme.LocalAppColors

private val BulletIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BulletTimeIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Stylized angled chess bullet / projectile with speed trails
        path(fill = SolidColor(Color.White)) {
            moveTo(20.5f, 3.5f)
            curveTo(16.8f, 3.5f, 13.4f, 5.0f, 10.9f, 7.5f)
            lineTo(8.1f, 10.3f)
            lineTo(13.7f, 15.9f)
            lineTo(16.5f, 13.1f)
            curveTo(19.0f, 10.6f, 20.5f, 7.2f, 20.5f, 3.5f)
            close()
            moveTo(6.7f, 11.7f)
            lineTo(5.2f, 13.2f)
            lineTo(10.8f, 18.8f)
            lineTo(12.3f, 17.3f)
            close()
            // Speed lines
            moveTo(3.5f, 15.4f)
            lineTo(6.6f, 18.5f)
            lineTo(5.6f, 19.5f)
            lineTo(2.5f, 16.4f)
            close()
            moveTo(2.5f, 19.8f)
            lineTo(4.2f, 21.5f)
            lineTo(3.3f, 22.4f)
            lineTo(1.6f, 20.7f)
            close()
        }
    }.build()
}

private val BlitzIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "BlitzTimeIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Crisp lightning bolt
        path(fill = SolidColor(Color.White)) {
            moveTo(13.2f, 2.0f)
            lineTo(4.5f, 13.2f)
            horizontalLineTo(11.3f)
            lineTo(9.8f, 22.0f)
            lineTo(19.5f, 10.2f)
            horizontalLineTo(12.6f)
            close()
        }
    }.build()
}

private val RapidIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "RapidTimeIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Stopwatch ring + crown + pointer hand
        path(fill = SolidColor(Color.White)) {
            moveTo(9.5f, 2.0f)
            horizontalLineTo(14.5f)
            verticalLineTo(4.0f)
            horizontalLineTo(9.5f)
            close()
            moveTo(12.0f, 5.5f)
            curveTo(7.58f, 5.5f, 4.0f, 9.08f, 4.0f, 13.5f)
            curveTo(4.0f, 17.92f, 7.58f, 21.5f, 12.0f, 21.5f)
            curveTo(16.42f, 21.5f, 20.0f, 17.92f, 20.0f, 13.5f)
            curveTo(20.0f, 9.08f, 16.42f, 5.5f, 12.0f, 5.5f)
            close()
            moveTo(12.0f, 19.2f)
            curveTo(8.85f, 19.2f, 6.3f, 16.65f, 6.3f, 13.5f)
            curveTo(6.3f, 10.35f, 8.85f, 7.8f, 12.0f, 7.8f)
            curveTo(15.15f, 7.8f, 17.7f, 10.35f, 17.7f, 13.5f)
            curveTo(17.7f, 16.65f, 15.15f, 19.2f, 12.0f, 19.2f)
            close()
            moveTo(11.1f, 9.3f)
            horizontalLineTo(12.9f)
            verticalLineTo(14.2f)
            horizontalLineTo(11.1f)
            close()
        }
    }.build()
}

private val UnlimitedIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "UnlimitedTimeIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Crisp infinity loop icon
        path(fill = SolidColor(Color.White)) {
            moveTo(18.6f, 6.62f)
            curveTo(17.16f, 6.62f, 15.8f, 7.18f, 14.83f, 8.15f)
            lineTo(7.8f, 14.39f)
            curveTo(7.16f, 14.95f, 6.31f, 15.28f, 5.4f, 15.28f)
            curveTo(3.53f, 15.28f, 2.0f, 13.75f, 2.0f, 11.88f)
            curveTo(2.0f, 10.01f, 3.53f, 8.48f, 5.4f, 8.48f)
            curveTo(6.31f, 8.48f, 7.16f, 8.81f, 7.8f, 9.37f)
            lineTo(8.93f, 10.37f)
            lineTo(10.42f, 9.04f)
            lineTo(9.17f, 7.93f)
            curveTo(8.14f, 7.04f, 6.81f, 6.5f, 5.4f, 6.5f)
            curveTo(2.42f, 6.5f, 0.0f, 8.92f, 0.0f, 11.9f)
            curveTo(0.0f, 14.88f, 2.42f, 17.3f, 5.4f, 17.3f)
            curveTo(6.84f, 17.3f, 8.2f, 16.74f, 9.17f, 15.77f)
            lineTo(16.2f, 9.53f)
            curveTo(16.84f, 8.97f, 17.69f, 8.64f, 18.6f, 8.64f)
            curveTo(20.47f, 8.64f, 22.0f, 10.17f, 22.0f, 12.04f)
            curveTo(22.0f, 13.91f, 20.47f, 15.44f, 18.6f, 15.44f)
            curveTo(17.69f, 15.44f, 16.84f, 15.11f, 16.2f, 14.55f)
            lineTo(15.07f, 13.55f)
            lineTo(13.58f, 14.88f)
            lineTo(14.83f, 15.99f)
            curveTo(15.86f, 16.88f, 17.19f, 17.42f, 18.6f, 17.42f)
            curveTo(21.58f, 17.42f, 24.0f, 15.0f, 24.0f, 12.02f)
            curveTo(24.0f, 9.04f, 21.58f, 6.62f, 18.6f, 6.62f)
            close()
        }
    }.build()
}

@Composable
fun TimeControlSelector(
    selectedMinutes: Int,
    selectedIncrementSeconds: Int,
    onSelect: (minutes: Int, incrementSeconds: Int) -> Unit,
    enabled: Boolean = true
) {
    val colors = LocalAppColors.current
    val bulletTint = if (colors.isDark) Color(0xFFD4A74A) else Color(0xFFB07D18)
    val blitzTint = if (colors.isDark) Color(0xFFF6C421) else Color(0xFFD69A00)
    val rapidTint = if (colors.isDark) Color(0xFF7BC043) else Color(0xFF4C8E20)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TimeControlCategoryRow(
            title = "Bullet",
            icon = BulletIcon,
            iconTint = bulletTint,
            presets = TimeControls.BULLET,
            selectedMinutes = selectedMinutes,
            selectedIncrementSeconds = selectedIncrementSeconds,
            enabled = enabled,
            onSelect = onSelect
        )

        TimeControlCategoryRow(
            title = "Blitz",
            icon = BlitzIcon,
            iconTint = blitzTint,
            presets = TimeControls.BLITZ,
            selectedMinutes = selectedMinutes,
            selectedIncrementSeconds = selectedIncrementSeconds,
            enabled = enabled,
            onSelect = onSelect
        )

        TimeControlCategoryRow(
            title = "Rapid",
            icon = RapidIcon,
            iconTint = rapidTint,
            presets = TimeControls.RAPID,
            selectedMinutes = selectedMinutes,
            selectedIncrementSeconds = selectedIncrementSeconds,
            enabled = enabled,
            onSelect = onSelect
        )

        val isUnlimitedSelected = selectedMinutes == 0 && selectedIncrementSeconds == 0
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Icon(
                    imageVector = UnlimitedIcon,
                    contentDescription = "Unlimited",
                    tint = colors.accent,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Unlimited",
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled) {
                        onSelect(TimeControls.UNLIMITED.minutes, TimeControls.UNLIMITED.incrementSeconds)
                    },
                shape = RoundedCornerShape(12.dp),
                color = if (isUnlimitedSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                border = BorderStroke(
                    width = if (isUnlimitedSelected) 2.dp else 1.dp,
                    color = if (isUnlimitedSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                )
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "∞  Unlimited",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isUnlimitedSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isUnlimitedSelected) Color.White else colors.textBody,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeControlCategoryRow(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    presets: List<TimeControlPreset>,
    selectedMinutes: Int,
    selectedIncrementSeconds: Int,
    enabled: Boolean,
    onSelect: (minutes: Int, incrementSeconds: Int) -> Unit
) {
    val colors = LocalAppColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        val fontScale = LocalDensity.current.fontScale
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val maxCols = when {
                fontScale >= 1.65f && maxWidth < 310.dp -> 1
                fontScale >= 1.35f && maxWidth < 340.dp -> 2
                else -> presets.size.coerceAtLeast(1)
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.chunked(maxCols).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            val isSelected = selectedMinutes == preset.minutes &&
                                selectedIncrementSeconds == preset.incrementSeconds
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = enabled) {
                                        onSelect(preset.minutes, preset.incrementSeconds)
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else colors.textBody,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(maxCols - rowPresets.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
