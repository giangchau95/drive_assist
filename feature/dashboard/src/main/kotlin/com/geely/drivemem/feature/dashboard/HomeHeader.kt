package com.geely.drivemem.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.AppLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Top bar of Home, in the GeelyOS launcher manner: a stylised "Drive Assist" wordmark with a
 * version pill and the date on the left; 12 V battery, clock and language switch on the right.
 * Long-press the wordmark to open the hidden HAL Inspector.
 */
@Composable
internal fun HomeHeader(
    nowMs: Long,
    version: String,
    supplyVolts: Double?,
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    onOpenInspector: () -> Unit,
    modifier: Modifier = Modifier,
    arranging: Boolean = false,
    onToggleArrange: () -> Unit = {},
    onResetLayout: () -> Unit = {},
    compact: Boolean = false,
    weather: WeatherChip? = null,
    onOpenWeather: () -> Unit = {},
) {
    // Narrow window: the chips go on their own line under the title.
    if (compact) {
        Column(modifier.fillMaxWidth().padding(bottom = DaBlockGap)) {
            HeaderTitle(nowMs, version, language, onOpenInspector, Modifier.fillMaxWidth())
            HeaderChips(nowMs, supplyVolts, language, onToggleLanguage, arranging, onToggleArrange, onResetLayout, weather, onOpenWeather, Modifier.padding(top = 10.dp))
        }
        return
    }
    Row(
        modifier.fillMaxWidth().padding(bottom = DaBlockGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderTitle(nowMs, version, language, onOpenInspector, Modifier.weight(1f))
        HeaderChips(nowMs, supplyVolts, language, onToggleLanguage, arranging, onToggleArrange, onResetLayout, weather, onOpenWeather)
    }
}

@Composable
private fun HeaderTitle(nowMs: Long, version: String, language: AppLanguage, onOpenInspector: () -> Unit, modifier: Modifier) {
        Column(
            modifier
                .pointerInput(Unit) { detectTapGestures(onLongPress = { onOpenInspector() }) },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Wordmark()
                if (version.isNotEmpty()) {
                    Spacer(Modifier.width(12.dp))
                    VersionPill(version)
                }
            }
            Text(
                DashboardText.headerDate(nowMs, language),
                style = DaTheme.typography.bodyDim,
                color = DaTheme.colors.textDim,
            )
        }
}

@Composable
private fun HeaderChips(
    nowMs: Long,
    supplyVolts: Double?,
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    arranging: Boolean,
    onToggleArrange: () -> Unit,
    onResetLayout: () -> Unit,
    weather: WeatherChip?,
    onOpenWeather: () -> Unit,
    modifier: Modifier = Modifier,
) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (arranging) TextChip(tr("Default", "Mặc định"), highlighted = false, onClick = onResetLayout)
            TextChip(if (arranging) tr("Done", "Xong") else tr("⇄ Arrange", "⇄ Sắp xếp"), highlighted = arranging, onClick = onToggleArrange)
            if (weather != null) WeatherHeaderChip(weather, onOpenWeather)
            if (supplyVolts != null) BatteryChip(supplyVolts)
            ClockChip(nowMs)
            LanguageSwitch(language, onToggleLanguage)
        }
}

/** "Drive Assist" in a slanted, gradient wordmark: the app's name styled like a logo. */
@Composable
private fun Wordmark() {
    val c = DaTheme.colors
    val base = DaTheme.typography.title
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            "Drive",
            style = base.copy(
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = FontStyle.Italic,
                letterSpacing = (-0.5).sp,
                brush = Brush.linearGradient(listOf(c.accent, c.cool)),
                shadow = Shadow(c.accent.copy(alpha = 0.35f), Offset(0f, 2f), blurRadius = 12f),
            ),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Assist",
            style = base.copy(
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Light,
                fontStyle = FontStyle.Italic,
                letterSpacing = 0.5.sp,
            ),
            color = c.text,
        )
    }
}

@Composable
private fun VersionPill(version: String) {
    val c = DaTheme.colors
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(c.accentSoft)
            .border(1.dp, c.accent.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        Text(version, style = DaTheme.typography.caption.copy(fontWeight = FontWeight.Bold), color = c.accent)
    }
}

/** Raised chip of the header (same tile look as the controls). */
@Composable
private fun HeaderChip(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = DaTheme.colors
    Box(
        modifier
            .height(64.dp)
            .clip(DaTheme.shapes.control)
            .background(c.tile)
            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Header button with a text label (Arrange / Done). */
@Composable
private fun TextChip(text: String, highlighted: Boolean, onClick: () -> Unit) {
    val c = DaTheme.colors
    Box(
        Modifier
            .height(64.dp)
            .clip(DaTheme.shapes.control)
            .background(if (highlighted) c.accent else c.tile)
            .border(DaTheme.shapes.strokeWidth, if (highlighted) c.accent else c.stroke, DaTheme.shapes.control)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = if (highlighted) c.onAccent else c.text)
    }
}

/** 12 V battery: a healthy supply is green, low is amber, very low is red. */
internal fun supplyColor(volts: Double, good: Color, warn: Color, danger: Color): Color = when {
    volts < 11.8 -> danger
    volts < 12.3 -> warn
    else -> good
}

@Composable
private fun BatteryChip(volts: Double) {
    val c = DaTheme.colors
    val tint = supplyColor(volts, c.good, c.warn, c.danger)
    HeaderChip {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BatteryGlyph(tint)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    String.format(Locale.US, "%.2f V", volts),
                    style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                )
                Text(tr("12V battery", "Ắc quy"), style = DaTheme.typography.caption.copy(fontSize = 14.sp, lineHeight = 17.sp), color = c.textDim)
            }
        }
    }
}

/** Car battery outline with two terminals. */
@Composable
private fun BatteryGlyph(tint: Color) {
    Canvas(Modifier.size(width = 30.dp, height = 24.dp)) {
        val stroke = 2.4.dp.toPx()
        val top = 5.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(stroke / 2, top),
            size = Size(size.width - stroke, size.height - top - stroke / 2),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(stroke),
        )
        val tw = 6.dp.toPx()
        drawRect(tint, Offset(size.width * 0.18f, top - 4.dp.toPx()), Size(tw, 4.dp.toPx()))
        drawRect(tint, Offset(size.width * 0.82f - tw, top - 4.dp.toPx()), Size(tw, 4.dp.toPx()))
        // "-" and "+" marks
        val cy = top + (size.height - top) / 2
        val m = 3.dp.toPx()
        val lx = size.width * 0.18f + tw / 2
        val rx = size.width * 0.82f - tw / 2
        drawLine(tint, Offset(lx - m, cy), Offset(lx + m, cy), stroke * 0.8f)
        drawLine(tint, Offset(rx - m, cy), Offset(rx + m, cy), stroke * 0.8f)
        drawLine(tint, Offset(rx, cy - m), Offset(rx, cy + m), stroke * 0.8f)
    }
}

@Composable
private fun ClockChip(nowMs: Long) {
    HeaderChip {
        Text(
            SimpleDateFormat("HH:mm", Locale.US).format(Date(nowMs)),
            style = TextStyle(
                fontFamily = DaTheme.typography.display.fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 38.sp,
            ),
            color = DaTheme.colors.text,
        )
    }
}

/** EN | VI switch: tap anywhere on it to change the UI language. */
@Composable
private fun LanguageSwitch(language: AppLanguage, onToggle: () -> Unit) {
    val c = DaTheme.colors
    Row(
        Modifier
            .height(64.dp)
            .clip(DaTheme.shapes.control)
            .background(c.tile)
            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control)
            .clickable(role = Role.Switch, onClick = onToggle)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppLanguage.entries.forEach { lang ->
            val on = lang == language
            Box(
                Modifier
                    .height(52.dp)
                    .width(58.dp)
                    .clip(DaTheme.shapes.control)
                    .background(if (on) c.accent else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(lang.short, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = if (on) c.onAccent else c.textDim)
            }
        }
    }
}

/** What the header's weather chip shows (GeelyOS-style: icon, temperature, condition). */
data class WeatherChip(
    val temp: String,
    val label: String,
    val condition: com.geely.drivemem.core.model.weather.WeatherCondition,
    val isDay: Boolean,
    /** Relative humidity now, %. */
    val humidityPct: Int? = null,
    /** Highest chance of rain in the next hours (else today), %. */
    val rainChancePct: Int? = null,
    val uvIndex: Double? = null,
)

/** Weather in one chip next to the 12 V battery: now, then humidity, rain chance and UV; tap opens the details. */
@Composable
private fun WeatherHeaderChip(w: WeatherChip, onClick: () -> Unit) {
    val c = DaTheme.colors
    HeaderChip(Modifier.clip(DaTheme.shapes.control).clickable(role = Role.Button, onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.geely.drivemem.core.designsystem.component.DaWeatherIcon(w.condition, size = 40.dp, isDay = w.isDay)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(w.temp, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = c.text, maxLines = 1)
                Text(w.label, style = DaTheme.typography.caption.copy(fontSize = 14.sp, lineHeight = 17.sp), color = c.textDim, maxLines = 1)
            }
            w.humidityPct?.let { WeatherFact(tr("Humidity", "Độ ẩm"), "$it%", c.text) }
            w.rainChancePct?.let { WeatherFact(tr("Rain", "Mưa"), "$it%", if (it >= 50) c.cool else c.text) }
            w.uvIndex?.let { uv ->
                val color = when { uv >= 8 -> c.danger; uv >= 6 -> c.warn; uv >= 3 -> c.heat; else -> c.good }
                WeatherFact("UV", String.format(Locale.US, "%.0f", uv), color)
            }
        }
    }
}

/** One extra fact in the weather chip, after a thin divider. */
@Composable
private fun WeatherFact(label: String, value: String, valueColor: Color) {
    val c = DaTheme.colors
    Spacer(Modifier.width(14.dp))
    Box(Modifier.width(1.dp).height(36.dp).background(c.stroke))
    Spacer(Modifier.width(14.dp))
    Column {
        Text(value, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = valueColor, maxLines = 1)
        Text(label, style = DaTheme.typography.caption.copy(fontSize = 14.sp, lineHeight = 17.sp), color = c.textDim, maxLines = 1)
    }
}
