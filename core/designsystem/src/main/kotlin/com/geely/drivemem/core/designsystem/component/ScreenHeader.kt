package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.designsystem.theme.DaTheme

/** Gap between the screen header and the first block, and between blocks of a screen. */
val DaBlockGap = 16.dp

/**
 * Title row shared by every tab: title (and optional subtitle) on the left, controls on the right,
 * always one touch target tall so the content starts at the same height on every tab.
 */
@Composable
fun DaScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DaTheme.spacing.touchTarget)
            .padding(bottom = DaBlockGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = DaTheme.typography.title, color = DaTheme.colors.text)
            if (!subtitle.isNullOrEmpty()) {
                Text(subtitle, style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim)
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(DaTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/** One-of-n pill control (Day / Week / Month, 30 days / 12 months). */
@Composable
fun <T> DaSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DaTheme.colors
    Row(
        modifier
            .height(DaTheme.spacing.touchTarget)
            .clip(DaTheme.shapes.control)
            .background(colors.tile)
            .border(DaTheme.shapes.strokeWidth, colors.stroke, DaTheme.shapes.control)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier
                    .height(DaTheme.spacing.touchTarget - 8.dp)
                    .defaultMinSize(minWidth = 104.dp)
                    .clip(DaTheme.shapes.control)
                    .background(if (on) colors.accent else Color.Transparent)
                    .clickable(
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = colors.accent),
                        onClick = { onSelect(option) },
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), style = DaTheme.typography.label, color = if (on) colors.onAccent else colors.text)
            }
        }
    }
}

/**
 * Card heading in the GeelyOS style: a short accent bar, then the title in strong text,
 * with optional trailing content (a value or a link) on the right.
 */
@Composable
fun DaCardTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = DaTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .padding(end = 10.dp)
                .width(4.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.accent),
        )
        Text(
            text,
            style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold),
            color = colors.text,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}
