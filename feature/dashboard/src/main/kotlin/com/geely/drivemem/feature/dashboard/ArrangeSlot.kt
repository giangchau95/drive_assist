package com.geely.drivemem.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.home.HomeCard

@Composable
internal fun cardName(card: HomeCard): String = when (card) {
    HomeCard.Weather -> tr("Weather", "Thời tiết")
    HomeCard.DriveBattery -> tr("Drive & battery", "Lái xe & pin")
    HomeCard.Volume -> tr("Volume", "Âm lượng")
    HomeCard.Today -> tr("Today", "Hôm nay")
    HomeCard.Month -> tr("This month", "Tháng này")
    HomeCard.Tires -> tr("Tyres & service", "Lốp & bảo dưỡng")
    HomeCard.FullCharge -> tr("Full charge", "Sạc đầy")
    HomeCard.Power -> tr("Power", "Công suất")
    HomeCard.Status -> tr("Doors", "Cửa xe") // not on Home any more
    HomeCard.LastTrip -> tr("Last trip", "Chuyến gần nhất")
    HomeCard.TripMeter -> tr("Trip A / B", "Trip A / B")
}

/**
 * One movable card of Home. In arrange mode a scrim covers the card (its own controls stop
 * working): drag it sideways, or tap the arrows, to move it inside its row.
 */
@Composable
internal fun ArrangeSlot(
    card: HomeCard,
    index: Int,
    count: Int,
    arranging: Boolean,
    onMove: (HomeCard, Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val c = DaTheme.colors
    var dragX by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(1) }
    val gapPx = with(LocalDensity.current) { DaBlockGap.toPx() }
    val move by rememberUpdatedState(onMove)
    Box(
        modifier
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .zIndex(if (dragX != 0f) 1f else 0f)
            .graphicsLayer {
                translationX = dragX
                if (dragX != 0f) {
                    scaleX = 1.03f
                    scaleY = 1.03f
                }
            },
    ) {
        content(Modifier.fillMaxSize())
        if (arranging) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(DaTheme.shapes.card)
                    .background(c.bgBottom.copy(alpha = 0.9f))
                    .border(2.dp, c.accent, DaTheme.shapes.card)
                    .pointerInput(card) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val step = Math.round(dragX / (widthPx + gapPx))
                                dragX = 0f
                                if (step != 0) move(card, step)
                            },
                            onDragCancel = { dragX = 0f },
                        ) { change, amount ->
                            change.consume()
                            dragX += amount
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(cardName(card), style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = c.text, maxLines = 1)
                    Text(tr("Drag or use the arrows", "Kéo hoặc bấm mũi tên"), style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ArrowButton("‹", enabled = index > 0) { move(card, -1) }
                        ArrowButton("›", enabled = index < count - 1) { move(card, 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArrowButton(glyph: String, enabled: Boolean, onClick: () -> Unit) {
    val c = DaTheme.colors
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(if (enabled) c.accent else c.cardHigh)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, style = DaTheme.typography.title.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold), color = if (enabled) c.onAccent else c.textDim)
    }
}
