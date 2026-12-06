package com.example.stockfishchess.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.ui.theme.LocalAppColors

/**
 * Adaptive header row for sliders (e.g. "Engine Strength" + "3650 ELO (Max)").
 * Renders side-by-side when horizontal space permits, and stacks cleanly into
 * two rows on higher system font scales or smaller display widths so labels
 * never collide, clip, or wrap into cramped columns.
 */
@Composable
fun AdaptiveSliderHeader(
    title: String,
    valueText: String,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
    valueStyle: TextStyle = MaterialTheme.typography.titleMedium,
    titleColor: Color = LocalAppColors.current.textPrimary,
    valueColor: Color = LocalAppColors.current.accent
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val combinedChars = title.length + valueText.length
        val shouldStack = fontScale >= 1.25f ||
            maxWidth < 290.dp ||
            (combinedChars >= 28 && (fontScale >= 1.1f || maxWidth < 340.dp))

        if (shouldStack) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = valueText,
                    style = valueStyle,
                    fontWeight = FontWeight.Bold,
                    color = valueColor
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                )
                Text(
                    text = valueText,
                    style = valueStyle,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

/**
 * Adaptive min/max range footer below sliders so endpoint labels never collide
 * on narrow display sizes or large font scales.
 */
@Composable
fun AdaptiveSliderRangeRow(
    minLabel: String,
    maxLabel: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = minLabel,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = maxLabel,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
