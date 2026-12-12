package com.geely.drivemem.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaCardTitle
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.home.TripMeterId
import com.geely.drivemem.core.model.home.TripMeterStats
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Trip A / Trip B: distance, energy used, average consumption, energy charged and its cost since
 * the meter was last reset. A/B switch in the title; reset asks for a second tap.
 */
@Composable
internal fun TripMeterCard(uiState: DashboardUiState, onAction: (DashboardAction) -> Unit, modifier: Modifier) {
    val c = DaTheme.colors
    val id = uiState.tripSelected
    val meter = uiState.tripMeters[id]
    val st = uiState.tripStats[id] ?: TripMeterStats()
    val started = meter?.started == true
    DaCard(modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
        DaCardTitle("Trip") {
            Row(
                Modifier.clip(DaTheme.shapes.control).background(c.tile)
                    .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control).padding(2.dp),
            ) {
                TripMeterId.entries.forEach { t ->
                    val on = t == id
                    Box(
                        Modifier.clip(DaTheme.shapes.control).background(if (on) c.accent else c.tile)
                            .clickable(role = Role.Tab) { onAction(DashboardAction.SelectTrip(t)) }
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                    ) {
                        Text(t.label, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = if (on) c.onAccent else c.textDim)
                    }
                }
            }
        }
        if (!started) {
            Text(
                tr("Not started. Tap Start to measure from now.", "Chưa bắt đầu. Bấm Bắt đầu để đo từ bây giờ."),
                style = DaTheme.typography.caption, color = c.textDim, modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            ResetButton(tr("Start", "Bắt đầu"), confirm = false) { onAction(DashboardAction.ResetTrip(id)) }
            return@DaCard
        }
        BigValue(DashboardText.km(st.distanceKm), "km", size = 40)
        TripLine(tr("Avg use", "Tiêu hao TB"), if (st.efficiencyKwh100km > 0) DashboardText.efficiency(st.efficiencyKwh100km) + " kWh/100km" else "—")
        TripLine(tr("Energy used", "Điện đã dùng"), String.format(Locale.US, "%.1f kWh", st.energyKwh))
        TripLine(tr("Charged", "Đã sạc"), String.format(Locale.US, "%.1f kWh · ", st.chargedKwh) + DashboardText.vnd(st.chargeCost))
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Since ", "Từ ") + SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(meter!!.startMs)),
                style = DaTheme.typography.caption, color = c.textDim, maxLines = 1, modifier = Modifier.weight(1f),
            )
            ResetButton(tr("Reset", "Đặt lại"), confirm = true) { onAction(DashboardAction.ResetTrip(id)) }
        }
    }
}

@Composable
private fun TripLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, modifier = Modifier.weight(1f), maxLines = 1)
        Text(value, style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = DaTheme.colors.text, maxLines = 1)
    }
}

/** Small button; with [confirm] the first tap arms it ("Tap again") for 3 s, the second one acts. */
@Composable
private fun ResetButton(label: String, confirm: Boolean, onConfirmed: () -> Unit) {
    val c = DaTheme.colors
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            kotlinx.coroutines.delay(3_000)
            armed = false
        }
    }
    Box(
        Modifier.clip(DaTheme.shapes.control)
            .background(if (armed) c.warn.copy(alpha = 0.2f) else c.tile)
            .border(DaTheme.shapes.strokeWidth, if (armed) c.warn else c.stroke, DaTheme.shapes.control)
            .clickable(role = Role.Button) {
                if (!confirm || armed) {
                    armed = false
                    onConfirmed()
                } else {
                    armed = true
                }
            }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            if (armed) tr("Tap again", "Chạm lần nữa") else "↺ $label",
            style = DaTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
            color = if (armed) c.warn else c.text,
            maxLines = 1,
        )
    }
}
