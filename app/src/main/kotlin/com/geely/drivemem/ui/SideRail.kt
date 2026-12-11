package com.geely.drivemem.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.geely.drivemem.R
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.navigation.TopLevelDestination

/** Left rail (84 dp): the four tabs centred, appearance + update buttons at the bottom. */
@Composable
fun SideRail(
    selected: TopLevelDestination,
    appearance: Appearance,
    updateAvailable: Boolean,
    onSelect: (TopLevelDestination) -> Unit,
    onCycleAppearance: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = DaTheme.shapes.card
    Column(
        modifier = modifier
            .width(DaTheme.spacing.railWidth)
            .fillMaxHeight()
            .clip(shape)
            .background(DaTheme.colors.card)
            .border(DaTheme.shapes.strokeWidth, DaTheme.colors.stroke, shape)
            .padding(vertical = DaTheme.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.weight(1f))
        TopLevelDestination.railTabs.forEach { tab ->
            RailButton(
                selected = selected == tab || (tab == TopLevelDestination.Home && selected == TopLevelDestination.Inspector),
                label = stringResource(tab.label),
                onClick = { onSelect(tab) },
            ) { tint ->
                Icon(painterResource(tab.icon!!), contentDescription = null, tint = tint, modifier = Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        RailButton(selected = false, label = stringResource(R.string.appearance_toggle), onClick = onCycleAppearance) { tint ->
            AppearanceGlyph(appearance, tint)
        }
        RailButton(
            selected = selected == TopLevelDestination.Update,
            label = stringResource(R.string.tab_update),
            onClick = { onSelect(TopLevelDestination.Update) },
        ) { tint ->
            UpdateGlyph(if (updateAvailable) DaTheme.colors.good else tint)
        }
    }
}

/** Selected: tinted tile with an accent outline (GeelyOS style); others plain and dim. */
@Composable
private fun RailButton(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    content: @Composable (tint: Color) -> Unit,
) {
    val colors = DaTheme.colors
    val shape = DaTheme.shapes.control
    val bg by animateColorAsState(if (selected) colors.accentSoft else Color.Transparent, label = "rail-bg")
    val line by animateColorAsState(if (selected) colors.accent else Color.Transparent, label = "rail-line")
    val tint by animateColorAsState(if (selected) colors.text else colors.textDim, label = "rail-tint")
    Box(
        modifier = Modifier
            .size(DaTheme.spacing.touchTarget)
            .clip(shape)
            .background(bg)
            .border(1.5.dp, line, shape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.accent),
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content(tint)
    }
}

/** Arrow into a tray, drawn like the smali update button. */
@Composable
private fun UpdateGlyph(color: Color) {
    Canvas(Modifier.size(40.dp)) {
        val w = size.width
        val stroke = w * 0.09f
        val c = w / 2f
        line(color, Offset(c, w * 0.15f), Offset(c, w * 0.62f), stroke)
        line(color, Offset(c - w * 0.2f, w * 0.42f), Offset(c, w * 0.62f), stroke)
        line(color, Offset(c + w * 0.2f, w * 0.42f), Offset(c, w * 0.62f), stroke)
        line(color, Offset(w * 0.2f, w * 0.84f), Offset(w * 0.8f, w * 0.84f), stroke)
    }
}

/** Sun (light), moon (dark) or half disc (auto). */
@Composable
private fun AppearanceGlyph(appearance: Appearance, color: Color) {
    // Offscreen so the moon's BlendMode.Clear cut-out only clears this glyph.
    Canvas(Modifier.size(36.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val r = size.minDimension * 0.3f
        val center = Offset(size.width / 2, size.height / 2)
        val stroke = size.minDimension * 0.08f
        when (appearance) {
            Appearance.Light -> {
                drawCircle(color, r * 0.75f, center, style = Stroke(stroke))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                    line(color, center + dir * (r * 1.15f), center + dir * (r * 1.55f), stroke)
                }
            }
            Appearance.Dark -> {
                drawCircle(color, r * 1.2f, center)
                drawCircle(Color.Black, r * 1.0f, center + Offset(r * 0.55f, -r * 0.45f), blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
            }
            Appearance.Auto -> {
                drawCircle(color, r * 1.2f, center, style = Stroke(stroke))
                drawArc(color, 90f, 180f, true, topLeft = center - Offset(r * 1.2f, r * 1.2f), size = androidx.compose.ui.geometry.Size(r * 2.4f, r * 2.4f))
            }
        }
    }
}

private fun DrawScope.line(color: Color, a: Offset, b: Offset, width: Float) =
    drawLine(color, a, b, strokeWidth = width, cap = StrokeCap.Round)
