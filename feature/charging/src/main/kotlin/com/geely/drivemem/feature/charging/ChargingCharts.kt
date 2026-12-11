package com.geely.drivemem.feature.charging

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.designsystem.theme.Onest
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.charging.ChargeCurve
import com.geely.drivemem.core.model.charging.CurvePoint
import com.geely.drivemem.core.model.energy.EnergySource
import com.geely.drivemem.core.model.stats.DayEnergyBalance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private val axisStyle = TextStyle(fontFamily = Onest, fontSize = 14.sp)

private fun DrawScope.text(m: TextMeasurer, s: String, style: TextStyle, x: Float, y: Float, align: Float = 0.5f) {
    val r = m.measure(s, style)
    drawText(r, topLeft = Offset(x - r.size.width * align, y - r.size.height / 2f))
}

@Composable
internal fun sessionColor(s: ChargeSummary): Color = when {
    !s.hasChargeVoltage -> DaTheme.colors.textDim
    s.isDcfc -> DaTheme.colors.good
    else -> DaTheme.colors.accent
}

/** One horizontal bar per session from start to end SoC, newest first (ChargeSocChart). Tap selects. */
@Composable
fun ChargeSocChart(
    sessions: List<ChargeSummary>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val m = rememberTextMeasurer()
    val dim = DaTheme.colors.textDim
    val strong = DaTheme.colors.text
    val track = DaTheme.colors.cardHigh
    val below = DaTheme.colors.accent.copy(alpha = 0.18f)
    val colors = sessions.map { sessionColor(it) }
    val onColors = colors.map { if (it.luminance() > 0.55f) Color.Black else Color.White }
    val dateFmt = remember { SimpleDateFormat("d/M", Locale.US) }
    Canvas(
        modifier
            .fillMaxWidth()
            .height((maxOf(1, sessions.size) * ROW + 42).dp)
            .pointerInput(sessions) {
                detectTapGestures { p ->
                    val i = ((p.y - TOP.dp.toPx()) / ROW.dp.toPx()).toInt()
                    if (i in sessions.indices) onSelect(sessions[i].id)
                }
            },
    ) {
        val left = LEFT.dp.toPx()
        val top = TOP.dp.toPx()
        val right = size.width - 16.dp.toPx()
        val w = right - left
        val bottom = size.height - 8.dp.toPx()
        for (pct in 0..100 step 25) {
            val x = left + w * pct / 100f
            drawLine(track, Offset(x, top), Offset(x, bottom), strokeWidth = 1f)
            text(m, "$pct%", axisStyle.copy(color = dim), x, top - 12.dp.toPx())
        }
        sessions.forEachIndexed { i, s ->
            val cy = ((i * ROW) + 57).dp.toPx()
            val half = (if (s.id == selectedId) 13 else 11).dp.toPx()
            val lo = left + w * minOf(clamp(s.socStart), clamp(s.socEnd)) / 100f
            val hi = left + w * maxOf(clamp(s.socStart), clamp(s.socEnd)) / 100f
            val r = CornerRadius(7f)
            drawRoundRect(track, Offset(left, cy - half), Size(w, half * 2), r)
            if (lo > left) drawRoundRect(below, Offset(left, cy - half), Size(lo - left, half * 2), r)
            val end = maxOf(lo + half * 2, hi)
            drawRoundRect(colors[i].copy(alpha = if (s.id == selectedId) 1f else 0.8f), Offset(lo, cy - half), Size(end - lo, half * 2), r)
            text(
                m,
                ChargeLabels.duration(s),
                TextStyle(fontFamily = Onest, fontWeight = FontWeight.Bold, fontSize = (half * 0.9f).toSp(), color = onColors[i]),
                (lo + end) / 2f,
                cy,
            )
            if (s.id == selectedId) {
                drawRoundRect(
                    strong,
                    Offset(lo - 3f, cy - half - 3f),
                    Size(end - lo + 6f, half * 2 + 6f),
                    CornerRadius(9f),
                    style = Stroke(3.dp.toPx()),
                )
            }
            text(m, dateFmt.format(Date(s.startWallMs)), axisStyle.copy(color = dim), left - 8.dp.toPx(), cy, align = 1f)
        }
    }
}

private const val ROW = 46
private const val TOP = 34
private const val LEFT = 52

private fun clamp(v: Int) = v.coerceIn(0, 100).toFloat()

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** Per day: driving energy down, regen + AC + DC up (EnergyBalanceChart). Tap a bar for the numbers. */
@Composable
fun EnergyBalanceChart(days: List<DayEnergyBalance>, modifier: Modifier = Modifier) {
    val m = rememberTextMeasurer()
    var selected by remember(days) { mutableIntStateOf(-1) }
    val c = DaTheme.colors
    val segments = listOf(c.heat, c.purple, c.accent, c.good)
    val dim = c.textDim
    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(250.dp)
                .pointerInput(days) {
                    detectTapGestures { p ->
                        val left = 44.dp.toPx()
                        val slot = (size.width - left) / maxOf(1, days.size)
                        val i = ((p.x - left) / slot).toInt()
                        selected = if (i in days.indices) i else -1
                    }
                },
        ) {
            val left = 44.dp.toPx()
            val bottomPad = 22.dp.toPx()
            val maxUp = maxOf(1.0, days.maxOfOrNull { it.regenKwh + it.acKwh + it.dcKwh } ?: 0.0) * 1.15
            val maxDown = maxOf(1.0, days.maxOfOrNull { it.spentKwh } ?: 0.0) * 1.15
            val plotH = size.height - bottomPad
            val zero = (plotH * maxUp / (maxUp + maxDown)).toFloat()
            val scale = plotH / (maxUp + maxDown).toFloat()
            val step = niceStep((maxUp + maxDown) / 5)
            var v = -Math.floor(maxDown / step) * step
            while (v <= maxUp) {
                val y = zero - (v * scale).toFloat()
                drawLine(dim.copy(alpha = 0.2f), Offset(left, y), Offset(size.width, y), strokeWidth = 1f)
                text(m, String.format(Locale.US, "%.0f", v), axisStyle.copy(color = dim), left - 6.dp.toPx(), y, align = 1f)
                v += step
            }
            drawLine(dim, Offset(left, zero), Offset(size.width, zero), strokeWidth = 1.2.dp.toPx())
            val slot = (size.width - left) / maxOf(1, days.size)
            val barW = slot * 0.7f
            val labelEvery = maxOf(1, ceil(days.size / 10.0).toInt())
            days.forEachIndexed { i, d ->
                val x = left + slot * i + (slot - barW) / 2f
                val alpha = if (selected < 0 || selected == i) 1f else 0.45f
                val spentH = (d.spentKwh * scale).toFloat()
                if (spentH > 0) drawRect(segments[0].copy(alpha = alpha), Offset(x, zero), Size(barW, spentH))
                var y = zero
                listOf(d.regenKwh, d.acKwh, d.dcKwh).forEachIndexed { k, kwh ->
                    val h = (kwh * scale).toFloat()
                    if (h > 0) {
                        y -= h
                        drawRect(segments[k + 1].copy(alpha = alpha), Offset(x, y), Size(barW, h))
                    }
                }
                if ((days.size - 1 - i) % labelEvery == 0) {
                    text(m, shortDay(d.date), axisStyle.copy(color = dim), x + barW / 2f, size.height - bottomPad / 2f)
                }
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            listOf(tr("Spent", "Tiêu hao"), tr("Regen", "Tái sinh"), "AC", "DC").forEachIndexed { i, label ->
                Text("● $label", style = DaTheme.typography.caption, color = segments[i])
            }
        }
        val detail = days.getOrNull(selected)?.let(::balanceDetail) ?: tr("Tap a bar for details", "Chạm vào cột để xem chi tiết")
        Text(detail, style = DaTheme.typography.caption, color = dim, modifier = Modifier.padding(top = 6.dp))
    }
}

internal fun balanceDetail(d: DayEnergyBalance): String {
    val text = String.format(
        Locale.US,
        com.geely.drivemem.core.model.tx("%s  ·  Spent −%.2f  ·  Regen +%.2f  ·  AC +%.2f  ·  DC +%.2f kWh", "%s  ·  Tiêu hao −%.2f  ·  Tái sinh +%.2f  ·  AC +%.2f  ·  DC +%.2f kWh"),
        shortDay(d.date), d.spentKwh, d.regenKwh, d.acKwh, d.dcKwh,
    )
    return if (d.energySource == EnergySource.ESTIMATED || d.energySource == EnergySource.MIXED) "$text ~" else text
}

internal fun shortDay(day: String): String = runCatching {
    val (_, mo, d) = day.split("-")
    "${d.toInt()}/${mo.toInt()}"
}.getOrDefault(day)

private fun niceStep(raw: Double): Double {
    if (raw <= 0) return 1.0
    val mag = Math.pow(10.0, Math.floor(Math.log10(raw)))
    return listOf(1.0, 2.0, 5.0, 10.0).map { it * mag }.first { it >= raw }
}

/** Power (left axis) and temperatures (right axis) over minutes of one session (ChargeCurrentCurveDialog). */
@Composable
fun ChargeCurveChart(curve: ChargeCurve, isDcfc: Boolean, modifier: Modifier = Modifier) {
    val m = rememberTextMeasurer()
    val c = DaTheme.colors
    val dim = c.textDim
    val hasTemps = curve.outsideTempC.isNotEmpty() || curve.batteryTempC.isNotEmpty()
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(330.dp)) {
            val left = 56.dp.toPx()
            val right = size.width - if (hasTemps) 64.dp.toPx() else 12.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 26.dp.toPx()
            val maxKw = if (isDcfc) 80f else 8f
            val maxMin = maxOf(1f, (curve.powerKw + curve.outsideTempC + curve.batteryTempC).maxOf { it.minute })
            fun x(min: Float) = left + (right - left) * min / maxMin
            for (i in 0..4) {
                val kw = maxKw * i / 4
                val y = bottom - (bottom - top) * i / 4
                drawLine(dim.copy(alpha = 0.2f), Offset(left, y), Offset(right, y), strokeWidth = 1f)
                text(m, "${kw.toInt()} kW", axisStyle.copy(color = dim), left - 6.dp.toPx(), y, align = 1f)
            }
            val xStep = niceStep(maxMin / 6.0).toFloat()
            var t = 0f
            while (t <= maxMin) {
                text(m, "${t.toInt()} " + com.geely.drivemem.core.model.tx("min", "phút"), axisStyle.copy(color = dim), x(t), size.height - 12.dp.toPx())
                t += xStep
            }
            drawSeries(curve.powerKw, c.accent, 2.5.dp.toPx(), ::x) { bottom - (bottom - top) * (it / maxKw).coerceIn(0f, 1.05f) }
            if (hasTemps) {
                val temps = curve.outsideTempC + curve.batteryTempC
                val lo = minOf(temps.minOf { it.value }, curve.globalMinOutsideTempC ?: Float.MAX_VALUE) - 1f
                val hiRaw = temps.maxOf { it.value }
                val hi = hiRaw + maxOf(1f, (hiRaw - temps.minOf { it.value }) * 0.1f)
                val ty: (Float) -> Float = { bottom - (bottom - top) * (it - lo) / (hi - lo) }
                drawSeries(curve.outsideTempC, c.heat, 2.dp.toPx(), ::x, ty)
                drawSeries(curve.batteryTempC, c.good, 2.dp.toPx(), ::x, ty)
                for (i in 0..4) {
                    val v = lo + (hi - lo) * i / 4
                    text(m, String.format(Locale.US, "%.1f°C", v), axisStyle.copy(color = dim), right + 6.dp.toPx(), ty(v), align = 0f)
                }
            }
        }
        if (hasTemps) {
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(tr("● Power (kW)", "● Công suất (kW)"), style = DaTheme.typography.caption, color = c.accent)
                if (curve.outsideTempC.isNotEmpty()) Text(tr("● Outside temp. (°C)", "● Nhiệt độ ngoài (°C)"), style = DaTheme.typography.caption, color = c.heat)
                if (curve.batteryTempC.isNotEmpty()) Text(tr("● Battery temp. (°C)", "● Nhiệt độ pin (°C)"), style = DaTheme.typography.caption, color = c.good)
            }
        }
    }
}

private fun DrawScope.drawSeries(
    points: List<CurvePoint>,
    color: Color,
    width: Float,
    x: (Float) -> Float,
    y: (Float) -> Float,
) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.minute), y(p.value)) else path.lineTo(x(p.minute), y(p.value)) }
    drawPath(path, color, style = Stroke(width))
}
