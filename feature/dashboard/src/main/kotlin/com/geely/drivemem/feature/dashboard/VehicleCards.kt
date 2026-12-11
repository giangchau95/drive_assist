package com.geely.drivemem.feature.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaCardTitle
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.AppLanguage
import com.geely.drivemem.core.model.dashboard.LiveCar
import com.geely.drivemem.core.model.home.CarOpening
import com.geely.drivemem.core.model.home.CarWindow
import com.geely.drivemem.core.model.home.VehicleStatus
import java.util.Locale
import kotlin.math.abs

/** What the battery is doing, from the sign and size of the power. */
internal enum class PowerState { Unknown, Using, Regen, Charging, Idle }

/** Texts and rules of the Power and Vehicle status cards (pure, unit-testable). */
internal object VehicleText {
    fun powerState(kw: Double?, live: LiveCar): PowerState = when {
        kw == null -> PowerState.Unknown
        kw < -0.2 && (live.plugged == true || live.charging == true) -> PowerState.Charging
        kw < -0.2 -> PowerState.Regen
        kw > 0.5 && (live.speedKmh ?: 0.0) > 1.0 -> PowerState.Using
        else -> PowerState.Idle
    }

    fun stateLabel(s: PowerState, lang: AppLanguage): String {
        val vi = lang == AppLanguage.Vietnamese
        return when (s) {
            PowerState.Unknown -> if (vi) "Xe chưa báo công suất" else "Not reported by the car"
            PowerState.Using -> if (vi) "Đang tiêu thụ" else "Using energy"
            PowerState.Regen -> if (vi) "Đang tái sinh" else "Regenerating"
            PowerState.Charging -> if (vi) "Đang sạc vào pin" else "Charging the battery"
            PowerState.Idle -> if (vi) "Đứng yên" else "Idle"
        }
    }

    /** "12.4" (one decimal under 100 kW), sign kept: regen and charging are negative. */
    fun kw(v: Double?): String = when {
        v == null -> "—"
        abs(v) >= 100 -> String.format(Locale.US, "%.0f", v)
        else -> String.format(Locale.US, "%.1f", v).let { if (it == "-0.0") "0.0" else it }
    }

    fun opening(o: CarOpening, lang: AppLanguage): String {
        val vi = lang == AppLanguage.Vietnamese
        return when (o) {
            CarOpening.FrontLeft -> if (vi) "cửa trước trái" else "front left door"
            CarOpening.FrontRight -> if (vi) "cửa trước phải" else "front right door"
            CarOpening.RearLeft -> if (vi) "cửa sau trái" else "rear left door"
            CarOpening.RearRight -> if (vi) "cửa sau phải" else "rear right door"
            CarOpening.Hood -> if (vi) "nắp capo" else "hood"
            CarOpening.Trunk -> if (vi) "cốp sau" else "trunk"
        }
    }

    fun window(w: CarWindow, lang: AppLanguage): String {
        val vi = lang == AppLanguage.Vietnamese
        return when (w) {
            CarWindow.FrontLeft -> if (vi) "TT" else "FL"
            CarWindow.FrontRight -> if (vi) "TP" else "FR"
            CarWindow.RearLeft -> if (vi) "ST" else "RL"
            CarWindow.RearRight -> if (vi) "SP" else "RR"
            CarWindow.Sunroof -> if (vi) "Cửa sổ trời" else "Sunroof"
        }
    }

    /** "Closed" or "FL 30% · Sunroof 100%". */
    fun windows(w: Map<CarWindow, Int>, lang: AppLanguage): String {
        val open = w.filterValues { it > 0 }
        if (open.isEmpty()) return if (lang == AppLanguage.Vietnamese) "Đóng hết" else "All closed"
        return open.entries.joinToString(" · ") { (k, v) -> "${window(k, lang)} $v%" }
    }

    /** "All closed" or "Open: trunk, front left door". */
    fun doors(d: Map<CarOpening, Boolean>, lang: AppLanguage): String {
        val vi = lang == AppLanguage.Vietnamese
        val open = d.filterValues { it }.keys
        if (open.isEmpty()) return if (vi) "Đóng hết" else "All closed"
        return (if (vi) "Mở " else "Open: ") + open.joinToString(", ") { opening(it, lang) }
    }
}

private val UseColor = Color(0xFFF97316)
private val RegenColor = Color(0xFF22C55E)

/** Instant battery power: big kW figure, a regen | use bar around zero and the last minute. */
@Composable
internal fun PowerCard(status: VehicleStatus, history: List<Float>, live: LiveCar, modifier: Modifier) {
    val c = DaTheme.colors
    val lang = LocalAppLanguage.current
    val kw = status.powerKw
    val state = VehicleText.powerState(kw, live)
    val color = when (state) {
        PowerState.Using -> UseColor
        PowerState.Regen, PowerState.Charging -> RegenColor
        PowerState.Idle -> c.text
        PowerState.Unknown -> c.textDim
    }
    DaCard(modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
        DaCardTitle(tr("Power", "Công suất"))
        BigValue(VehicleText.kw(kw), "kW", color, size = 40)
        Text(VehicleText.stateLabel(state, lang), style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
        // Bar around zero: regen grows to the left (green), use to the right (orange).
        val scale = if (state == PowerState.Charging) 80f else 60f
        val f by animateFloatAsState(((kw ?: 0.0).toFloat() / scale).coerceIn(-1f, 1f), label = "power-bar")
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.tile)) {
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val mid = size.width / 2
                val w = mid * abs(f)
                val left = if (f < 0) mid - w else mid
                drawRect(if (f < 0) RegenColor else UseColor, Offset(left, 0f), Size(w, size.height))
                drawLine(c.textDim, Offset(mid, 0f), Offset(mid, size.height), 2f)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(tr("Regen", "Tái sinh"), style = DaTheme.typography.caption, color = RegenColor, modifier = Modifier.weight(1f), maxLines = 1)
            Text(tr("Use", "Tiêu thụ"), style = DaTheme.typography.caption, color = UseColor, maxLines = 1)
        }
        // Last minute, one point a second; zero line in the middle of the range.
        if (history.size >= 2) {
            Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().weight(1f)) { sparkline(history, c.stroke) }
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

private fun DrawScope.sparkline(values: List<Float>, axis: Color) {
    val hi = maxOf(5f, values.max())
    val lo = minOf(-5f, values.min())
    fun y(v: Float) = size.height * (hi - v) / (hi - lo)
    val step = size.width / (60 - 1).coerceAtLeast(1)
    val x0 = size.width - step * (values.size - 1)
    drawLine(axis, Offset(0f, y(0f)), Offset(size.width, y(0f)), 1.5f)
    for (i in 1 until values.size) {
        val a = values[i - 1]
        val b = values[i]
        drawLine(
            if ((a + b) / 2 < 0) RegenColor else UseColor,
            Offset(x0 + step * (i - 1), y(a)),
            Offset(x0 + step * i, y(b)),
            strokeWidth = 3f,
            cap = StrokeCap.Round,
        )
    }
}

/** Doors, windows, lock, parking brake and lights. Items the car does not report are left out. */
@Composable
internal fun VehicleStatusCard(status: VehicleStatus, modifier: Modifier) {
    val c = DaTheme.colors
    val lang = LocalAppLanguage.current
    DaCard(modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
        DaCardTitle(tr("Vehicle status", "Trạng thái xe")) {
            status.locked?.let { locked ->
                Text(
                    if (locked) tr("🔒 Locked", "🔒 Đã khoá") else tr("🔓 Unlocked", "🔓 Chưa khoá"),
                    style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = if (locked) c.good else c.warn,
                    maxLines = 1,
                )
            }
        }
        val nothing = !status.hasBodyData && status.parkingBrake == null && status.headlights == null
        if (nothing) {
            Text(
                tr("The car does not report doors, windows or locks.", "Xe chưa báo trạng thái cửa, kính hay khoá."),
                style = DaTheme.typography.caption,
                color = c.textDim,
                modifier = Modifier.padding(top = 10.dp),
            )
            return@DaCard
        }
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (status.doors.isNotEmpty() || status.windows.isNotEmpty()) {
                CarTopView(status, Modifier.width(84.dp).fillMaxHeight())
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                if (status.doors.isNotEmpty()) {
                    val open = status.doors.values.any { it }
                    StatusLine(tr("Doors", "Cửa"), VehicleText.doors(status.doors, lang), if (open) c.warn else c.good)
                }
                if (status.windows.isNotEmpty()) {
                    val open = status.windows.values.any { it > 0 }
                    StatusLine(tr("Windows", "Kính"), VehicleText.windows(status.windows, lang), if (open) c.cool else c.good)
                }
                status.parkingBrake?.let {
                    StatusLine(tr("Parking brake", "Phanh tay"), if (it) tr("On", "Đang kéo") else tr("Off", "Đã nhả"), if (it) c.text else c.textDim)
                }
                status.headlights?.let {
                    val label = when (it) {
                        0 -> tr("Off", "Tắt")
                        2 -> tr("Daytime", "Ban ngày")
                        else -> tr("On", "Bật")
                    }
                    StatusLine(tr("Headlights", "Đèn pha"), label, if (it == 1) c.cool else c.textDim)
                }
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, maxLines = 1, modifier = Modifier.padding(end = 8.dp))
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End),
            color = color,
            maxLines = 2,
        )
    }
}

/** Car seen from above, front up: open doors swing out in orange, open windows show in blue. */
@Composable
private fun CarTopView(status: VehicleStatus, modifier: Modifier) {
    val c = DaTheme.colors
    Canvas(modifier) {
        // Room on both sides for a door swung open.
        val w = minOf(size.width * 0.62f, size.height * 0.48f)
        val h = minOf(size.height, w / 0.48f)
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2
        val stroke = 3f
        fun state(o: CarOpening): Color = when (status.doors[o]) {
            true -> UseColor
            false -> c.textDim
            null -> c.stroke
        }
        // Body.
        drawRoundRect(c.textDim, Offset(left, top), Size(w, h), CornerRadius(w * 0.35f), style = Stroke(stroke))
        // Hood and trunk lids.
        val hoodY = top + h * 0.2f
        val trunkY = top + h * 0.86f
        drawLine(state(CarOpening.Hood), Offset(left + w * 0.12f, hoodY), Offset(left + w * 0.88f, hoodY), stroke)
        if (status.doors[CarOpening.Hood] == true) drawRoundRect(UseColor.copy(alpha = 0.35f), Offset(left + stroke, top + stroke), Size(w - 2 * stroke, hoodY - top - stroke), CornerRadius(w * 0.3f))
        drawLine(state(CarOpening.Trunk), Offset(left + w * 0.12f, trunkY), Offset(left + w * 0.88f, trunkY), stroke)
        if (status.doors[CarOpening.Trunk] == true) drawRoundRect(UseColor.copy(alpha = 0.35f), Offset(left + stroke, trunkY), Size(w - 2 * stroke, top + h - trunkY - stroke), CornerRadius(w * 0.3f))
        // Doors: a hinge at the front of each door; open = swung out about 40°.
        val rows = listOf(top + h * 0.3f to top + h * 0.52f, top + h * 0.54f to top + h * 0.76f)
        listOf(
            Triple(CarOpening.FrontLeft, 0, true), Triple(CarOpening.FrontRight, 0, false),
            Triple(CarOpening.RearLeft, 1, true), Triple(CarOpening.RearRight, 1, false),
        ).forEach { (o, row, isLeft) ->
            val (y0, y1) = rows[row]
            val x = if (isLeft) left else left + w
            val len = y1 - y0
            val end = if (status.doors[o] == true) Offset(x + (if (isLeft) -1 else 1) * len * 0.64f, y0 + len * 0.77f) else Offset(x, y1)
            drawLine(state(o), Offset(x, y0), end, stroke * 1.6f, cap = StrokeCap.Round)
        }
        // Windows: a pane inside each door, filled by how far it is open.
        val paneW = w * 0.16f
        listOf(
            Triple(CarWindow.FrontLeft, 0, true), Triple(CarWindow.FrontRight, 0, false),
            Triple(CarWindow.RearLeft, 1, true), Triple(CarWindow.RearRight, 1, false),
        ).forEach { (win, row, isLeft) ->
            val pct = status.windows[win] ?: return@forEach
            val (y0, y1) = rows[row]
            val x = if (isLeft) left + stroke * 2 else left + w - stroke * 2 - paneW
            val ph = (y1 - y0) * 0.8f
            drawRect(c.stroke, Offset(x, y0 + (y1 - y0) * 0.1f), Size(paneW, ph), style = Stroke(1.5f))
            if (pct > 0) drawRect(c.cool, Offset(x, y0 + (y1 - y0) * 0.1f), Size(paneW, ph * pct / 100f))
        }
        status.windows[CarWindow.Sunroof]?.let { pct ->
            val sw = w * 0.4f
            val sh = h * 0.14f
            val sx = left + (w - sw) / 2
            val sy = top + h * 0.4f
            drawRoundRect(c.stroke, Offset(sx, sy), Size(sw, sh), CornerRadius(6f), style = Stroke(1.5f))
            if (pct > 0) drawRoundRect(c.cool, Offset(sx, sy), Size(sw, sh * pct / 100f), CornerRadius(6f))
        }
        // Small "front" arrow so the view reads the right way up.
        val p = Path().apply {
            moveTo(left + w / 2, top - 2f)
            lineTo(left + w / 2 - 8f, top + 10f)
            lineTo(left + w / 2 + 8f, top + 10f)
            close()
        }
        drawPath(p, c.textDim)
    }
}
