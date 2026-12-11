package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ripple
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.designsystem.theme.DaTheme

enum class DaButtonStyle { Primary, Secondary, Danger }

/** Rounded-tile button sized for touch in the car (min 62 dp tall), with ripple feedback. */
@Composable
fun DaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: DaButtonStyle = DaButtonStyle.Secondary,
    enabled: Boolean = true,
) {
    val colors = DaTheme.colors
    val (bg, fg) = when (style) {
        DaButtonStyle.Primary -> colors.accent to colors.onAccent
        DaButtonStyle.Secondary -> colors.cardHigh to colors.text
        DaButtonStyle.Danger -> colors.cardHigh to colors.danger
    }
    val shape = DaTheme.shapes.control
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = DaTheme.spacing.touchTarget, minWidth = 120.dp)
            .clip(shape)
            .background(bg)
            .then(
                if (style == DaButtonStyle.Primary) Modifier
                else Modifier.border(DaTheme.shapes.strokeWidth, colors.stroke, shape),
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (style == DaButtonStyle.Primary) Color.White else colors.accent),
                onClick = onClick,
            )
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = DaTheme.spacing.md, vertical = DaTheme.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = DaTheme.typography.label, color = fg)
    }
}
