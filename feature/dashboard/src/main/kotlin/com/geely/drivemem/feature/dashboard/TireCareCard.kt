package com.geely.drivemem.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaNumberInputDialog
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.AppLanguage
import com.geely.drivemem.core.model.home.ServiceStatus
import com.geely.drivemem.core.model.home.TireCareSettings
import com.geely.drivemem.core.model.home.TireReading
import com.geely.drivemem.core.model.home.Wheel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Texts of the Tyres & service card (pure, unit-testable). */
internal object TireText {
    fun bar(r: TireReading): String = r.bar?.let { String.format(Locale.US, "%.1f", it) } ?: "—"

    fun wheel(w: Wheel, lang: AppLanguage): String {
        val vi = lang == AppLanguage.Vietnamese
        return when (w) {
            Wheel.FrontLeft -> if (vi) "Trước trái" else "Front left"
            Wheel.FrontRight -> if (vi) "Trước phải" else "Front right"
            Wheel.RearLeft -> if (vi) "Sau trái" else "Rear left"
            Wheel.RearRight -> if (vi) "Sau phải" else "Rear right"
        }
    }

    fun isLow(r: TireReading, lowBar: Double): Boolean = r.bar?.let { it < lowBar } == true

    /** "in 2,340 km · 85 days" / "overdue 120 km". */
    fun service(st: ServiceStatus, lang: AppLanguage): String {
        val vi = lang == AppLanguage.Vietnamese
        if (st.level == ServiceStatus.Level.NotSet) return if (vi) "Chạm để đặt mốc" else "Tap to set"
        val parts = mutableListOf<String>()
        st.kmLeft?.let { km ->
            val v = String.format(Locale.US, "%,.0f km", kotlin.math.abs(km))
            parts += if (km <= 0) (if (vi) "quá $v" else "$v over") else v
        }
        st.daysLeft?.let { d ->
            val v = if (vi) "${kotlin.math.abs(d)} ngày" else "${kotlin.math.abs(d)} days"
            parts += if (d <= 0) (if (vi) "quá $v" else "$v over") else v
        }
        val body = parts.joinToString(" · ")
        return if (st.level == ServiceStatus.Level.Due) body else (if (vi) "còn $body" else "in $body")
    }

    fun date(ms: Long): String = SimpleDateFormat("d/M/yyyy", Locale.US).format(Date(ms))
}

@Composable
private fun serviceColor(level: ServiceStatus.Level): Color = when (level) {
    ServiceStatus.Level.Due -> DaTheme.colors.danger
    ServiceStatus.Level.Soon -> DaTheme.colors.warn
    ServiceStatus.Level.Ok -> DaTheme.colors.good
    ServiceStatus.Level.NotSet -> DaTheme.colors.textDim
}

/**
 * Home card that replaces "Last charge": four tyre pressures from TPMS (left out when the car
 * reports none) plus the service reminder. Tap opens the settings.
 */
@Composable
internal fun TireCareCard(
    tires: List<TireReading>?,
    settings: TireCareSettings,
    odoKm: Double?,
    nowMs: Long,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = DaTheme.colors
    val lang = LocalAppLanguage.current
    val status = ServiceStatus.of(settings, odoKm, nowMs)
    val low = tires.orEmpty().filter { TireText.isLow(it, settings.lowBar) }
    DaCard(
        modifier
            .clip(DaTheme.shapes.card)
            .clickable(role = Role.Button) { onAction(DashboardAction.OpenTireCare) },
        contentPadding = PaddingValues(20.dp),
    ) {
        com.geely.drivemem.core.designsystem.component.DaCardTitle(
            if (tires != null) tr("Tyres & service", "Lốp & bảo dưỡng") else tr("Service", "Bảo dưỡng"),
        ) {
            Text(tr("Set ›", "Đặt ›"), style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = c.cool)
        }
        if (tires != null) {
            val byWheel = tires.associateBy { it.wheel }
            listOf(Wheel.FrontLeft to Wheel.FrontRight, Wheel.RearLeft to Wheel.RearRight).forEach { (l, r) ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TireTile(byWheel[l] ?: TireReading(l, null), settings.lowBar, Modifier.weight(1f))
                    TireTile(byWheel[r] ?: TireReading(r, null), settings.lowBar, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(4.dp))
            StatusRow(
                tr("Tyres", "Lốp"),
                if (low.isEmpty()) tr("OK", "Ổn") else tr("Low: ", "Non: ") + low.joinToString(", ") { TireText.wheel(it.wheel, lang) },
                if (low.isEmpty()) c.good else c.danger,
            )
        } else {
            val km = status.kmLeft
            BigValue(
                km?.let { String.format(Locale.US, "%,.0f", kotlin.math.abs(it)) } ?: "—",
                if (km == null) "" else if (km <= 0) tr("km over", "km quá") else tr("km left", "km nữa"),
                serviceColor(status.level).takeIf { status.level == ServiceStatus.Level.Due || status.level == ServiceStatus.Level.Soon } ?: c.text,
                size = 44,
            )
        }
        StatusRow(tr("Service", "Bảo dưỡng"), TireText.service(status, lang), serviceColor(status.level))
    }
}

@Composable
private fun TireTile(r: TireReading, lowBar: Double, modifier: Modifier) {
    val c = DaTheme.colors
    val low = TireText.isLow(r, lowBar)
    val lang = LocalAppLanguage.current
    Row(
        modifier
            .clip(DaTheme.shapes.control)
            .background(if (low) c.danger.copy(alpha = 0.16f) else c.tile)
            .border(DaTheme.shapes.strokeWidth, if (low) c.danger else c.stroke, DaTheme.shapes.control)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(TireText.wheel(r.wheel, lang), style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
            Text(
                TireText.bar(r) + if (r.bar != null) " bar" else "",
                style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold),
                color = if (low) c.danger else c.text,
                maxLines = 1,
            )
        }
        r.tempC?.let {
            Text(String.format(Locale.US, "%.0f°", it), style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, modifier = Modifier.padding(end = 8.dp))
        Spacer(Modifier.weight(1f))
        Text(value, style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
    }
}

private enum class TireField { LowBar, IntervalKm, IntervalMonths, LastOdo, LastDaysAgo }

/** Settings of the Tyres & service card: low-pressure threshold and the service goals. */
@Composable
internal fun TireCareDialog(
    settings: TireCareSettings,
    tires: List<TireReading>?,
    odoKm: Double?,
    nowMs: Long,
    onAction: (DashboardAction) -> Unit,
) {
    val c = DaTheme.colors
    val lang = LocalAppLanguage.current
    val close = { onAction(DashboardAction.CloseTireCare) }
    var editing by remember { mutableStateOf<TireField?>(null) }
    val status = ServiceStatus.of(settings, odoKm, nowMs)
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(Modifier.width(860.dp)) {
            Text(tr("Tyres & service", "Lốp & bảo dưỡng"), style = DaTheme.typography.title, color = c.text)
            Text(
                if (tires != null) {
                    tr("Tyre pressures come from the car's TPMS (read-only).", "Áp suất lốp đọc từ cảm biến TPMS của xe (chỉ đọc).")
                } else {
                    tr("This car does not report tyre pressures, so only the service reminder is shown.", "Xe không báo áp suất lốp, nên thẻ chỉ nhắc bảo dưỡng.")
                },
                style = DaTheme.typography.bodyDim,
                color = c.textDim,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(12.dp))
            SettingRow(tr("Warn when a tyre is below", "Cảnh báo khi lốp dưới"), String.format(Locale.US, "%.1f bar", settings.lowBar)) { editing = TireField.LowBar }
            SettingRow(
                tr("Service every (km)", "Bảo dưỡng mỗi (km)"),
                if (settings.serviceIntervalKm > 0) String.format(Locale.US, "%,d km", settings.serviceIntervalKm) else tr("Off", "Tắt"),
            ) { editing = TireField.IntervalKm }
            SettingRow(
                tr("Service every (months)", "Bảo dưỡng mỗi (tháng)"),
                if (settings.serviceIntervalMonths > 0) tr("${settings.serviceIntervalMonths} months", "${settings.serviceIntervalMonths} tháng") else tr("Off", "Tắt"),
            ) { editing = TireField.IntervalMonths }
            SettingRow(
                tr("Last service at (ODO)", "Lần bảo dưỡng trước (ODO)"),
                settings.lastServiceOdoKm?.let { String.format(Locale.US, "%,.0f km", it) } ?: tr("Not set", "Chưa đặt"),
            ) { editing = TireField.LastOdo }
            SettingRow(
                tr("Last service date", "Ngày bảo dưỡng trước"),
                settings.lastServiceMs?.let(TireText::date) ?: tr("Not set", "Chưa đặt"),
            ) { editing = TireField.LastDaysAgo }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text(tr("Next service", "Lần bảo dưỡng tới"), style = DaTheme.typography.label, color = c.textDim, modifier = Modifier.weight(1f))
                Text(TireText.service(status, lang), style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = serviceColor(status.level))
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DaTheme.spacing.sm, Alignment.End)) {
                DaButton(
                    tr("Serviced today", "Vừa bảo dưỡng hôm nay") + (odoKm?.let { String.format(Locale.US, " · %,.0f km", it) } ?: ""),
                    { onAction(DashboardAction.MarkServiced) },
                )
                DaButton(tr("Done", "Xong"), close, style = DaButtonStyle.Primary)
            }
        }
    }
    editing?.let { field ->
        val dismiss = { editing = null }
        val (title, initial) = when (field) {
            TireField.LowBar -> tr("Low pressure (bar)", "Ngưỡng lốp non (bar)") to String.format(Locale.US, "%.1f", settings.lowBar)
            TireField.IntervalKm -> tr("Service every (km, 0 = off)", "Bảo dưỡng mỗi (km, 0 = tắt)") to settings.serviceIntervalKm.toString()
            TireField.IntervalMonths -> tr("Service every (months, 0 = off)", "Bảo dưỡng mỗi (tháng, 0 = tắt)") to settings.serviceIntervalMonths.toString()
            TireField.LastOdo -> tr("ODO at the last service (km)", "ODO lúc bảo dưỡng trước (km)") to (settings.lastServiceOdoKm?.let { String.format(Locale.US, "%.0f", it) } ?: odoKm?.let { String.format(Locale.US, "%.0f", it) }.orEmpty())
            TireField.LastDaysAgo -> tr("Last service: how many days ago?", "Bảo dưỡng trước cách đây bao nhiêu ngày?") to (settings.lastServiceMs?.let { ((nowMs - it) / 86_400_000L).coerceAtLeast(0).toString() } ?: "0")
        }
        DaNumberInputDialog(
            title = title,
            initial = initial,
            onConfirm = { text ->
                val v = text.toDoubleOrNull()
                if (v != null) {
                    val next = when (field) {
                        TireField.LowBar -> settings.copy(lowBar = (if (v > 10) v / 100.0 else v).coerceIn(0.5, 5.0))
                        TireField.IntervalKm -> settings.copy(serviceIntervalKm = v.toInt().coerceIn(0, 200_000))
                        TireField.IntervalMonths -> settings.copy(serviceIntervalMonths = v.toInt().coerceIn(0, 120))
                        TireField.LastOdo -> settings.copy(lastServiceOdoKm = v.coerceAtLeast(0.0))
                        TireField.LastDaysAgo -> settings.copy(lastServiceMs = nowMs - v.toLong().coerceIn(0, 3650) * 86_400_000L)
                    }
                    onAction(DashboardAction.SetTireCare(next))
                }
                dismiss()
            },
            onDismiss = dismiss,
            message = if (field == TireField.LowBar) tr("Values above 10 are read as kPa.", "Giá trị trên 10 được hiểu là kPa.") else null,
        )
    }
}

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    val c = DaTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(DaTheme.shapes.control)
            .background(c.tile)
            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = DaTheme.typography.label, color = c.textDim, modifier = Modifier.weight(1f))
        Text("$value  ›", style = DaTheme.typography.label.copy(fontWeight = FontWeight.SemiBold), color = c.text)
    }
}
