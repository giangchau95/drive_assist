package com.geely.drivemem.feature.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.designsystem.component.DaBarChart
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaScreenHeader
import com.geely.drivemem.core.designsystem.component.DaWeatherIcon
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.dashboard.LiveCar
import com.geely.drivemem.core.model.home.VolumeState
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.weather.WeatherSnapshot
import java.util.Locale


@Composable
fun DashboardRoute(
    onOpenInspector: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val live by viewModel.live.collectAsStateWithLifecycle()
    val volume by viewModel.volume.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(DashboardAction.Resume)
        onPauseOrDispose { }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    DashboardScreen(
        uiState = uiState,
        live = live,
        volume = volume,
        onAction = {
            when (it) {
                DashboardAction.OpenInspector -> onOpenInspector()
                DashboardAction.OpenSystemDateSettings -> runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_DATE_SETTINGS)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                else -> viewModel.onAction(it)
            }
        },
        modifier = modifier,
        nowMs = minuteClock(),
    )
}

/** Wall time that changes once a minute, so live updates don't recompose date texts for nothing. */
@Composable
private fun minuteClock(): Long {
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(60_000L - value % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    live: LiveCar,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier = Modifier,
    nowMs: Long,
    volume: VolumeState = VolumeState(),
) {
    // Fixed to one screen (no scrolling): the three rows share the height by weight.
    Column(modifier.fillMaxSize()) {
        // HAL Inspector is hidden: long-press the header to open it (only needed to read car specs).
        Box(
            Modifier.pointerInput(Unit) {
                detectTapGestures(onLongPress = { onAction(DashboardAction.OpenInspector) })
            },
        ) {
            DaScreenHeader("Home", subtitle = DashboardText.headerDate(nowMs))
        }
        Row(Modifier.weight(1.65f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DaBlockGap)) {
            WeatherCard(uiState.weather, live, uiState.today, nowMs, onAction, Modifier.weight(1f).fillMaxHeight())
            DriveBatteryCard(live, Modifier.weight(1.75f).fillMaxHeight())
            VolumeCard(volume, onAction, Modifier.weight(0.62f).fillMaxHeight())
        }
        Row(
            Modifier.padding(top = DaBlockGap).weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DaBlockGap),
        ) {
            val s = uiState.summary
            val today = s?.today
            StatCard(
                title = "Today",
                value = DashboardText.km(today?.distanceKm),
                unit = "km",
                lines = listOf(
                    "Driving" to (today?.let { DashboardText.duration(it.drivingMinutes) } ?: "—"),
                    "Efficiency" to (today?.let { DashboardText.efficiency(it.efficiencyKwh100km) + " kWh/100km" } ?: "—"),
                    "Trips" to (today?.sessions?.count { it is DaySession.Drive }?.toString() ?: "—"),
                ),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            val month = s?.month
            StatCard(
                title = "This month",
                value = DashboardText.whole(month?.distanceKm),
                unit = "km",
                lines = listOf(
                    "Efficiency" to (month?.let { DashboardText.efficiency(it.efficiencyKwh100km) + " kWh/100km" } ?: "—"),
                    "Charged" to (month?.let { String.format(Locale.US, "%.0f kWh", it.chargeKwh) } ?: "—"),
                    "Charging cost" to (month?.let { DashboardText.vnd(it.chargeCost) } ?: "—"),
                ),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            val last = s?.lastCharge
            StatCard(
                title = "Last charge",
                value = last?.let { String.format(Locale.US, "+%.1f", it.kwh) } ?: "—",
                unit = if (last != null) "kWh" else "",
                lines = listOf(
                    "When" to (last?.let { DashboardText.dateTime(it.startWallMs) } ?: "No charge in 30 days"),
                    "Battery" to (last?.let { "${it.socStart}% → ${it.socEnd}%" } ?: "—"),
                    "Cost" to (last?.cost?.let(DashboardText::vnd) ?: "Not entered"),
                ),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            val full = s?.fullCharge
            StatCard(
                title = "Full charge (LFP)",
                value = full?.takeIf { it.lastFullMs > 0 }?.daysSince?.toString() ?: "—",
                unit = "days ago",
                valueColor = if (full?.isDue == true) DaTheme.colors.warn else DaTheme.colors.text,
                lines = listOf(
                    "Goal" to (full?.let { "every ${it.intervalDays} days" } ?: "—"),
                    "Status" to when {
                        full == null -> "—"
                        full.lastFullMs <= 0 -> "None recorded"
                        full.isDue -> "Charge to 100% soon"
                        else -> "OK"
                    },
                ),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        AppsCard(uiState.pinnedApps, onAction, Modifier.padding(top = DaBlockGap).weight(0.9f))
    }
    if (uiState.timeZoneDialog) TimeZoneDialog(uiState.weather.timeZone, nowMs, onAction)
    if (uiState.weatherPanel) WeatherPanel(uiState.weather, uiState.weatherRefreshing, nowMs, onAction)
    uiState.appPicker?.let { AppPicker(it, uiState.pinnedApps.map { a -> a.packageName }.toSet(), onAction) }
}

@Composable
internal fun CardTitle(text: String) = com.geely.drivemem.core.designsystem.component.DaCardTitle(text)

@Composable
internal fun BigValue(value: String, unit: String, color: Color = DaTheme.colors.text, size: Int = 56) {
    Text(
        buildAnnotatedString {
            append(value)
            if (unit.isNotEmpty()) withStyle(SpanStyle(fontSize = (size * 0.4).sp, fontWeight = FontWeight.SemiBold)) { append(" $unit") }
        },
        style = DaTheme.typography.display.copy(fontSize = size.sp, lineHeight = (size * 1.15).sp),
        color = color,
    )
}

@Composable
private fun WeatherCard(
    weather: WeatherSnapshot,
    live: LiveCar,
    today: String,
    nowMs: Long,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier,
) {
    val c = DaTheme.colors
    val current = weather.current
    val day = weather.days[today]
    DaCard(
        modifier
            .clip(DaTheme.shapes.card)
            .clickable(role = androidx.compose.ui.semantics.Role.Button) { onAction(DashboardAction.OpenWeather) },
        contentPadding = PaddingValues(22.dp),
    ) {
        com.geely.drivemem.core.designsystem.component.DaCardTitle("Weather") {
            Text("Details ›", style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = c.cool)
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            DaWeatherIcon(current?.condition ?: day?.condition ?: com.geely.drivemem.core.model.weather.WeatherCondition.Unknown, size = 72.dp, isDay = current?.isDay ?: true)
            Spacer(Modifier.width(14.dp))
            Column {
                BigValue(DashboardText.temp(current?.tempC ?: live.outsideTempC), "", size = 48)
                Text(current?.condition?.label ?: day?.condition?.label ?: "No weather yet", style = DaTheme.typography.label, color = c.text)
            }
        }
        Spacer(Modifier.weight(1f).height(10.dp))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FactTile("Car sensor", DashboardText.temp(live.outsideTempC), Modifier.weight(1f))
            FactTile("Today", day?.tempRange ?: "—", Modifier.weight(1f))
            FactTile("Rain", day?.precipitationMm?.let { String.format(Locale.US, "%.0f mm", it) } ?: "—", Modifier.weight(0.8f))
        }
        TimeZoneLine(weather.timeZone, nowMs, onAction)
    }
}

@Composable
internal fun Fact(label: String, value: String, modifier: Modifier = Modifier, color: Color = DaTheme.colors.text) {
    Column(modifier) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim)
        Text(value, style = DaTheme.typography.label, color = color, maxLines = 1)
    }
}

/** Fact inside a small raised tile, like the metric squares of the reference look. */
@Composable
internal fun FactTile(label: String, value: String, modifier: Modifier = Modifier, color: Color = DaTheme.colors.text) {
    val c = DaTheme.colors
    Column(
        modifier
            .clip(DaTheme.shapes.control)
            .background(c.tile)
            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
        Text(value, style = DaTheme.typography.label, color = color, maxLines = 1)
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    unit: String,
    lines: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    valueColor: Color = DaTheme.colors.text,
) {
    DaCard(modifier, contentPadding = PaddingValues(20.dp)) {
        CardTitle(title)
        BigValue(value, unit, valueColor, size = 44)
        Spacer(Modifier.height(8.dp))
        lines.forEach { (l, v) -> LineRow(l, v) }
    }
}

@Composable
private fun ColumnScope.LineRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, modifier = Modifier.weight(1f))
        Text(value, style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = DaTheme.colors.text, maxLines = 1)
    }
}
