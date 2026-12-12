package com.geely.drivemem.feature.dashboard

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaCardTitle
import com.geely.drivemem.core.designsystem.component.DaWeatherIcon
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.HourWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import com.geely.drivemem.core.model.weather.WeatherSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.geely.drivemem.core.model.AppLanguage
import com.geely.drivemem.core.designsystem.i18n.pick
import java.util.TimeZone

/** What the weather panel shows, worked out from the snapshot (pure, so it can be unit tested). */
internal data class WeatherPanelModel(
    val place: String,
    val sourceLine: String,
    val condition: WeatherCondition,
    val isDay: Boolean,
    val temp: String,
    val detail: String,
    val humidity: String,
    val wind: String,
    val uv: String,
    val hours: List<HourTile>,
    val days: List<DayRow>,
    /** Coldest low and warmest high over [days], for the temperature bars. */
    val minC: Double?,
    val maxC: Double?,
) {
    data class HourTile(val label: String, val condition: WeatherCondition, val isDay: Boolean, val temp: String, val isNow: Boolean = false)
    data class DayRow(val label: String, val rain: String?, val condition: WeatherCondition, val minC: Double?, val maxC: Double?)

    companion object {
        private val WEEKDAY = SimpleDateFormat("EEE", Locale.US)

        fun from(
            w: WeatherSnapshot,
            nowMs: Long,
            headUnitZone: TimeZone = TimeZone.getDefault(),
            lang: AppLanguage = AppLanguage.English,
        ): WeatherPanelModel {
            val zone = TimeZone.getTimeZone(w.timeZone?.effectiveId ?: headUnitZone.id)
            val today = fmt("yyyy-MM-dd", zone).format(Date(nowMs))
            val hourNow = fmt("yyyy-MM-dd'T'HH:00", zone).format(Date(nowMs))
            val c = w.current
            val todayWeather = w.days[today]

            val hours = w.hours.filter { it.time >= hourNow }.ifEmpty { w.hours }.take(8).mapIndexed { i, h ->
                val now = i == 0 && h.time.startsWith(hourNow.take(13))
                HourTile(if (now) lang.pick("Now", "Bây giờ") else h.clock, h.condition, h.isDay, deg(h.tempC), now)
            }
            val dayList = w.days.keys.filter { it >= today }.sorted().take(7).mapNotNull { w.days[it] }
            val days = dayList.mapIndexed { i, d ->
                DayRow(dayLabel(d.date, i, today, lang), d.rainChancePct?.takeIf { it > 0 }?.let { "$it%" }, d.condition, d.tempMinC, d.tempMaxC)
            }

            val detail = buildList {
                add((c?.condition ?: todayWeather?.condition)?.takeIf { it != WeatherCondition.Unknown }?.label(lang) ?: lang.pick("No weather yet", "Chưa có thời tiết"))
                c?.feelsLikeC?.let { add(lang.pick("Feels like ", "Cảm giác như ") + deg(it)) }
                if (todayWeather?.tempMaxC != null && todayWeather.tempMinC != null) {
                    add(lang.pick("High ${deg(todayWeather.tempMaxC)} / Low ${deg(todayWeather.tempMinC)}", "Cao ${deg(todayWeather.tempMaxC)} / Thấp ${deg(todayWeather.tempMinC)}"))
                }
            }.joinToString(" · ")

            val source = when (w.source) {
                "gps" -> lang.pick("Position: car GPS", "Vị trí: GPS của xe")
                "ip" -> lang.pick("Position: internet (approximate)", "Vị trí: theo internet (gần đúng)")
                else -> lang.pick("Position: unknown", "Vị trí: chưa rõ")
            }
            val updated = if (w.fetchedAtMs > 0) {
                val f = fmt("HH:mm", headUnitZone)
                val day = fmt("yyyy-MM-dd", headUnitZone)
                val sameDay = day.format(Date(w.fetchedAtMs)) == day.format(Date(nowMs))
                lang.pick("Updated ", "Cập nhật ") + (if (sameDay) f.format(Date(w.fetchedAtMs)) else fmt(lang.pick("d MMM, HH:mm", "HH:mm, d/M"), headUnitZone).format(Date(w.fetchedAtMs)))
            } else {
                lang.pick("Not updated yet", "Chưa cập nhật")
            }

            return WeatherPanelModel(
                place = w.place ?: lang.pick("Current location", "Vị trí hiện tại"),
                sourceLine = "$source · $updated",
                condition = c?.condition ?: todayWeather?.condition ?: WeatherCondition.Unknown,
                isDay = c?.isDay ?: true,
                temp = c?.tempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "—",
                detail = detail,
                humidity = c?.humidityPct?.let { "$it%" } ?: "—",
                wind = c?.windKmh?.let { String.format(Locale.US, "%.0f km/h", it) } ?: "—",
                uv = c?.uvIndex?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                hours = hours,
                days = days,
                minC = dayList.mapNotNull { it.tempMinC }.minOrNull(),
                maxC = dayList.mapNotNull { it.tempMaxC }.maxOrNull(),
            )
        }

        private fun fmt(pattern: String, zone: TimeZone) = SimpleDateFormat(pattern, Locale.US).apply { timeZone = zone }

        private fun deg(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.0f°", v)

        /** "Today (11/12)", "Tomorrow (12/12)", "Sun (13/12)". */
        private fun dayLabel(date: String, index: Int, today: String, lang: AppLanguage): String {
            val parts = date.split("-")
            val dm = if (parts.size == 3) "${parts[2].toInt()}/${parts[1].toInt()}" else date
            val name = when {
                date == today -> lang.pick("Today", "Hôm nay")
                index == 1 && date > today -> lang.pick("Tomorrow", "Ngày mai")
                else -> runCatching {
                    val utc = TimeZone.getTimeZone("UTC")
                    val d = fmt("yyyy-MM-dd", utc).parse(date)!!
                    if (lang == AppLanguage.Vietnamese) {
                        val cal = java.util.Calendar.getInstance(utc).apply { time = d }
                        DashboardText.VI_WEEKDAYS_SHORT[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]
                    } else {
                        WEEKDAY.apply { timeZone = utc }.format(d)
                    }
                }.getOrDefault(date)
            }
            return "$name ($dm)"
        }
    }
}

/** Full weather panel opened from the Home weather card (look of the person's GeelyOS reference). */
@Composable
internal fun WeatherPanel(
    weather: WeatherSnapshot,
    refreshing: Boolean,
    nowMs: Long,
    onAction: (DashboardAction) -> Unit,
) {
    val close = { onAction(DashboardAction.CloseWeather) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        WeatherPanelContent(WeatherPanelModel.from(weather, nowMs, lang = LocalAppLanguage.current), refreshing, onAction) {
            // Was the weather card's footer before weather moved to the header chip.
            TimeZoneLine(weather.timeZone, nowMs, onAction)
        }
    }
}

@Composable
internal fun WeatherPanelContent(
    m: WeatherPanelModel,
    refreshing: Boolean,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    val c = DaTheme.colors
    DaCard(modifier.width(1480.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        // Header: place, source, refresh, close.
        Row(verticalAlignment = Alignment.CenterVertically) {
            PinGlyph(c.cool, Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.place, style = DaTheme.typography.headline.copy(fontWeight = FontWeight.Bold), color = c.text, maxLines = 1)
                Text(m.sourceLine, style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
            }
            IconTap(tr("Refresh weather", "Làm mới thời tiết"), { onAction(DashboardAction.RefreshWeather) }) { RefreshGlyph(c.cool, refreshing) }
            Spacer(Modifier.width(8.dp))
            IconTap(tr("Close", "Đóng"), { onAction(DashboardAction.CloseWeather) }) { CloseGlyph(c.text) }
        }
        Spacer(Modifier.height(16.dp))

        // Now: big temperature with the three metric squares on the right.
        Row(
            Modifier
                .fillMaxWidth()
                .clip(DaTheme.shapes.card)
                .background(Brush.horizontalGradient(listOf(c.accentSoft, c.accentSoft.copy(alpha = 0.55f))))
                .padding(horizontal = 26.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DaWeatherIcon(m.condition, size = 84.dp, isDay = m.isDay)
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                Text(m.temp, style = DaTheme.typography.display.copy(fontSize = 60.sp, lineHeight = 66.sp), color = c.text)
                Text(m.detail, style = DaTheme.typography.body, color = c.text, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric(m.humidity, tr("Humidity", "Độ ẩm")) { DropGlyph(c.cool, Modifier.size(24.dp)) }
                Metric(m.wind, tr("Wind", "Gió")) { WindGlyph(c.text, Modifier.size(24.dp)) }
                Metric(m.uv, tr("UV index", "Chỉ số UV")) { DaWeatherIcon(WeatherCondition.Clear, size = 26.dp) }
            }
        }
        Spacer(Modifier.height(16.dp))

        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Section(tr("Hourly forecast", "Dự báo theo giờ"), Modifier.weight(1f).fillMaxHeight()) {
                if (m.hours.isEmpty()) {
                    Text(tr("No hourly forecast yet. Tap refresh when online.", "Chưa có dự báo theo giờ. Chạm làm mới khi có mạng."), style = DaTheme.typography.caption, color = c.textDim)
                } else {
                    m.hours.chunked(4).forEach { row ->
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { HourTileView(it, Modifier.weight(1f)) }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Section(tr("Next days", "Các ngày tới"), Modifier.weight(1.15f).fillMaxHeight()) {
                if (m.days.isEmpty()) {
                    Text(tr("No forecast yet. Tap refresh when online.", "Chưa có dự báo. Chạm làm mới khi có mạng."), style = DaTheme.typography.caption, color = c.textDim)
                }
                m.days.forEach { DayRowView(it, m.minC, m.maxC) }
            }
        }
        footer()
    }
}

@Composable
private fun Section(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    val c = DaTheme.colors
    Column(
        modifier
            .clip(DaTheme.shapes.card)
            .background(if (c.isLight) c.card else c.bgTop.copy(alpha = 0.6f))
            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.card)
            .padding(18.dp),
    ) {
        DaCardTitle(title)
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun Metric(value: String, label: String, icon: @Composable () -> Unit) {
    val c = DaTheme.colors
    Column(
        Modifier
            .width(118.dp)
            .clip(DaTheme.shapes.control)
            .background(c.tile)
            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { icon() }
        Text(value, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = c.text, maxLines = 1)
        Text(label, style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
    }
}

@Composable
private fun HourTileView(h: WeatherPanelModel.HourTile, modifier: Modifier) {
    val c = DaTheme.colors
    Column(
        modifier
            .clip(DaTheme.shapes.control)
            .background(c.tile)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(h.label, style = DaTheme.typography.caption, color = if (h.isNow) c.text else c.textDim)
        DaWeatherIcon(h.condition, size = 34.dp, isDay = h.isDay, modifier = Modifier.padding(vertical = 6.dp))
        Text(h.temp, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = c.text)
    }
}

@Composable
private fun DayRowView(d: WeatherPanelModel.DayRow, minC: Double?, maxC: Double?) {
    val c = DaTheme.colors
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(d.label, style = DaTheme.typography.label, color = c.text, modifier = Modifier.width(200.dp), maxLines = 1)
        Row(Modifier.width(78.dp), verticalAlignment = Alignment.CenterVertically) {
            if (d.rain != null) {
                DropGlyph(c.cool, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(d.rain, style = DaTheme.typography.caption, color = c.cool)
            }
        }
        DaWeatherIcon(d.condition, size = 30.dp)
        Text(
            d.minC?.let { String.format(Locale.US, "%.0f°", it) } ?: "—",
            style = DaTheme.typography.label,
            color = c.textDim,
            modifier = Modifier.width(58.dp).padding(start = 10.dp),
        )
        TempBar(d.minC, d.maxC, minC, maxC, Modifier.weight(1f).height(8.dp))
        Text(
            d.maxC?.let { String.format(Locale.US, "%.0f°", it) } ?: "—",
            style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold),
            color = c.text,
            modifier = Modifier.width(56.dp).padding(start = 12.dp),
        )
    }
}

/** Track spanning the week's coldest..warmest; the day's range is filled cool→warm. */
@Composable
private fun TempBar(lo: Double?, hi: Double?, weekMin: Double?, weekMax: Double?, modifier: Modifier) {
    val c = DaTheme.colors
    BoxWithConstraints(modifier.clip(RoundedCornerShape(4.dp)).background(c.tile)) {
        if (lo != null && hi != null && weekMin != null && weekMax != null && weekMax > weekMin) {
            val span = weekMax - weekMin
            val start = ((lo - weekMin) / span).toFloat().coerceIn(0f, 1f)
            val end = ((hi - weekMin) / span).toFloat().coerceIn(start, 1f)
            val w: Dp = maxWidth
            Box(
                Modifier
                    .padding(start = w * start)
                    .width(w * (end - start).coerceAtLeast(0.04f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.horizontalGradient(listOf(c.cool, c.heat))),
            )
        }
    }
}

@Composable
private fun IconTap(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(DaTheme.spacing.touchTarget)
            .clip(DaTheme.shapes.control)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun RefreshGlyph(color: Color, spinning: Boolean) {
    val angle = if (spinning) {
        val t = rememberInfiniteTransition(label = "refresh")
        val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "spin")
        a
    } else {
        0f
    }
    Canvas(Modifier.size(32.dp).rotate(angle)) {
        val s = size.minDimension
        val stroke = s * 0.1f
        val r = s * 0.34f
        val cx = s / 2
        val cy = s / 2
        // Clockwise circle with a gap at the top right; it ends at 12 o'clock.
        drawArc(color, -40f, 310f, false, topLeft = Offset(cx - r, cy - r), size = Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
        // Arrow head at 12 o'clock pointing along the circle (to the right).
        val h = s * 0.2f
        val head = Path().apply {
            moveTo(cx + h, cy - r)
            lineTo(cx - h * 0.35f, cy - r - h * 0.85f)
            lineTo(cx - h * 0.35f, cy - r + h * 0.85f)
            close()
        }
        drawPath(head, color)
    }
}

@Composable
private fun CloseGlyph(color: Color) {
    Canvas(Modifier.size(28.dp)) {
        val s = size.minDimension
        val stroke = s * 0.1f
        drawLine(color, Offset(s * 0.2f, s * 0.2f), Offset(s * 0.8f, s * 0.8f), stroke, StrokeCap.Round)
        drawLine(color, Offset(s * 0.8f, s * 0.2f), Offset(s * 0.2f, s * 0.8f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun PinGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val r = s * 0.3f
        val cx = s / 2
        val cy = s * 0.38f
        val p = Path().apply {
            moveTo(cx, s * 0.95f)
            lineTo(cx - r * 0.95f, cy + r * 0.45f)
            lineTo(cx + r * 0.95f, cy + r * 0.45f)
            close()
        }
        drawPath(p, color)
        drawCircle(color, r, Offset(cx, cy))
        drawCircle(Color.White, r * 0.4f, Offset(cx, cy))
    }
}

@Composable
private fun DropGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val r = s * 0.3f
        val cx = s / 2
        val cy = s * 0.62f
        val p = Path().apply {
            moveTo(cx, s * 0.05f)
            lineTo(cx - r * 0.95f, cy - r * 0.3f)
            lineTo(cx + r * 0.95f, cy - r * 0.3f)
            close()
        }
        drawPath(p, color)
        drawCircle(color, r, Offset(cx, cy))
    }
}

@Composable
private fun WindGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = s * 0.09f
        drawLine(color, Offset(s * 0.1f, s * 0.3f), Offset(s * 0.75f, s * 0.3f), stroke, StrokeCap.Round)
        drawLine(color, Offset(s * 0.1f, s * 0.52f), Offset(s * 0.9f, s * 0.52f), stroke, StrokeCap.Round)
        drawLine(color, Offset(s * 0.1f, s * 0.74f), Offset(s * 0.6f, s * 0.74f), stroke, StrokeCap.Round)
    }
}
