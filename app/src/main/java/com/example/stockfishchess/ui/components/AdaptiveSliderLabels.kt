package com.example.stockfishchess.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.stockfishchess.ui.theme.LocalAppColors

/**
 * Consistent stacked header for sliders (e.g. "Engine Strength" above "3650 ELO (Max)").
 * Always places the live value directly beneath the label so dragging the slider never
 * shifts layout and labels remain readable at any system font or display size.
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
    Column(modifier = modifier.fillMaxWidth()) {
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
}

/**
 * Adaptive min/max range footer below sliders so endpoint labels never collide
 * on narrow display sizes or large font scales.
 */
@Composable
fun AdaptiveSliderRangeRow(
    minLabel: String,
    maxLabel: String,
    modifier: Modifier = Modifier,
    highlightMin: Boolean = false,
    highlightMax: Boolean = false,
    enabled: Boolean = true,
    onMinClick: (() -> Unit)? = null,
    onMaxClick: (() -> Unit)? = null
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
            fontWeight = if (highlightMin) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlightMin) colors.accent else colors.textSecondary,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onMinClick != null) {
                        Modifier.clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onMinClick
                        )
                    } else {
                        Modifier
                    }
                )
        )
        Text(
            text = maxLabel,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (highlightMax) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlightMax) colors.accent else colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onMaxClick != null) {
                        Modifier.clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onMaxClick
                        )
                    } else {
                        Modifier
                    }
                )
        )
    }
}
