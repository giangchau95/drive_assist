package com.geely.drivemem.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.data.weather.WeatherTimeZones
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaSegmented
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.weather.WeatherTimeZone
import com.geely.drivemem.core.model.weather.WeatherTimeZoneMode

internal object TimeZoneText {
    fun zone(id: String, nowMs: Long): String = "$id (${WeatherTimeZones.offsetLabel(id, nowMs)})"

    fun line(tz: WeatherTimeZone, nowMs: Long): String =
        "Days in ${zone(tz.effectiveId, nowMs)} · ${tz.mode.label.lowercase()}"

    /** Shown when the head unit's zone does not match where the car is. */
    fun mismatch(tz: WeatherTimeZone, nowMs: Long): String? {
        val loc = tz.locationId ?: return null
        if (!tz.headUnitMismatch) return null
        return "The head unit is set to ${zone(tz.headUnitId, nowMs)} but the car is in ${zone(loc, nowMs)}. " +
            "Statistics count days in the head unit's zone, so fix it in Date & time settings."
    }

    fun daysNote(tz: WeatherTimeZone): String? =
        if (tz.daysDifferFromStats) "Weather days are in another zone than the statistics, so a day's weather and its numbers may not line up." else null
}

/** Footer of the weather card: which zone the days are in; tap to change it. */
@Composable
internal fun TimeZoneLine(tz: WeatherTimeZone?, nowMs: Long, onAction: (DashboardAction) -> Unit) {
    val c = DaTheme.colors
    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) { onAction(DashboardAction.OpenTimeZone) }
            .padding(vertical = 4.dp),
    ) {
        Text(
            tz?.let { TimeZoneText.line(it, nowMs) } ?: "Time zone: head unit",
            style = DaTheme.typography.caption,
            color = c.textDim,
            maxLines = 1,
        )
        val warning = tz?.let { TimeZoneText.mismatch(it, nowMs) ?: TimeZoneText.daysNote(it) }
        if (warning != null) {
            Text("⚠ Time zone needs a look. Tap for details.", style = DaTheme.typography.caption, color = c.warn, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimeZoneDialog(tz: WeatherTimeZone?, nowMs: Long, onAction: (DashboardAction) -> Unit) {
    val c = DaTheme.colors
    val close = { onAction(DashboardAction.CloseTimeZone) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(Modifier.width(860.dp)) {
            Text("Weather time zone", style = DaTheme.typography.title, color = c.text)
            Text(
                "Weather is fetched per day. Counting those days in the head unit's zone keeps them on the same " +
                    "days as your statistics.",
                style = DaTheme.typography.bodyDim,
                color = c.textDim,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (tz != null) {
                Spacer(Modifier.height(14.dp))
                InfoRow("Head unit", TimeZoneText.zone(tz.headUnitId, nowMs))
                InfoRow("Car location", tz.locationId?.let { TimeZoneText.zone(it, nowMs) } ?: "Not known yet")
                InfoRow("Weather days", TimeZoneText.zone(tz.effectiveId, nowMs))
                TimeZoneText.mismatch(tz, nowMs)?.let { Text(it, style = DaTheme.typography.caption, color = c.warn, modifier = Modifier.padding(top = 8.dp)) }
                TimeZoneText.daysNote(tz)?.let { Text(it, style = DaTheme.typography.caption, color = c.warn, modifier = Modifier.padding(top = 4.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            val mode = tz?.mode ?: WeatherTimeZoneMode.HeadUnit
            DaSegmented(
                options = WeatherTimeZoneMode.entries,
                selected = mode,
                label = { if (it == WeatherTimeZoneMode.HeadUnit) "Head unit (recommended)" else it.label },
                onSelect = { onAction(DashboardAction.SetTimeZone(it, if (it == WeatherTimeZoneMode.Manual) tz?.manualId else null)) },
            )
            if (mode == WeatherTimeZoneMode.Manual) {
                val choices = (listOfNotNull(tz?.locationId, tz?.headUnitId) + WeatherTimeZones.choices).distinct()
                FlowRow(
                    Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    choices.forEach { id ->
                        val on = id == (tz?.manualId ?: tz?.effectiveId)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) c.accent else c.cardHigh)
                                .clickable(role = Role.Button) { onAction(DashboardAction.SetTimeZone(WeatherTimeZoneMode.Manual, id)) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${id.substringAfterLast('/').replace('_', ' ')}  ${WeatherTimeZones.offsetLabel(id, nowMs)}",
                                style = DaTheme.typography.caption,
                                color = if (on) c.onAccent else c.text,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DaTheme.spacing.sm, Alignment.End)) {
                DaButton("Date & time settings", { onAction(DashboardAction.OpenSystemDateSettings) })
                DaButton("Done", close, style = DaButtonStyle.Primary)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, modifier = Modifier.width(180.dp))
        Text(value, style = DaTheme.typography.caption, color = DaTheme.colors.text)
    }
}
