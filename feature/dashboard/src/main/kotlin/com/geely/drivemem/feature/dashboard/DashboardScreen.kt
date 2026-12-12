package com.geely.drivemem.feature.dashboard

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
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
import com.geely.drivemem.core.model.home.HomeCard
import com.geely.drivemem.core.model.home.VehicleStatus
import com.geely.drivemem.core.model.home.VolumeState
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.weather.WeatherSnapshot
import java.util.Locale


@Composable
fun DashboardRoute(
    onOpenInspector: () -> Unit,
    modifier: Modifier = Modifier,
    language: com.geely.drivemem.core.model.AppLanguage = com.geely.drivemem.core.model.AppLanguage.Default,
    onToggleLanguage: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val live by viewModel.live.collectAsStateWithLifecycle()
    val volume by viewModel.volume.collectAsStateWithLifecycle()
    val supplyVolts by viewModel.supplyVolts.collectAsStateWithLifecycle()
    val vehicle by viewModel.vehicle.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(DashboardAction.Resume)
        onPauseOrDispose { }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = androidx.compose.runtime.remember(context) { shortVersion(context) }
    DashboardScreen(
        uiState = uiState,
        live = live,
        volume = volume,
        vehicle = vehicle,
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
        header = HeaderInfo(version, supplyVolts, language, onToggleLanguage),
    )
}

/** What the Home header shows besides the date. */
data class HeaderInfo(
    val version: String = "",
    val supplyVolts: Double? = null,
    val language: com.geely.drivemem.core.model.AppLanguage = com.geely.drivemem.core.model.AppLanguage.Default,
    val onToggleLanguage: () -> Unit = {},
)

/** "v1.8.1" from "1.8.1-29949894". */
private fun shortVersion(context: android.content.Context): String = runCatching {
    @Suppress("DEPRECATION")
    val name = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    name.substringBefore('-').takeIf { it.isNotEmpty() }?.let { "v$it" }.orEmpty()
}.getOrDefault("")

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
    header: HeaderInfo = HeaderInfo(),
    vehicle: VehicleStatus = VehicleStatus(),
    compact: Boolean = com.geely.drivemem.core.designsystem.layout.LocalCompact.current,
) {
    if (compact) {
        CompactDashboard(uiState, live, onAction, modifier, nowMs, volume, header, vehicle)
    } else {
        WideDashboard(uiState, live, onAction, modifier, nowMs, volume, header, vehicle)
    }
    if (uiState.timeZoneDialog) TimeZoneDialog(uiState.weather.timeZone, nowMs, onAction)
    if (uiState.weatherPanel) WeatherPanel(uiState.weather, uiState.weatherRefreshing, nowMs, onAction)
    uiState.appPicker?.let { AppPicker(it, uiState.pinnedApps.map { a -> a.packageName }.toSet(), onAction, launches = uiState.appPickerLaunches) }
}

@Composable
private fun Header(uiState: DashboardUiState, live: LiveCar, onAction: (DashboardAction) -> Unit, nowMs: Long, header: HeaderInfo, compact: Boolean) =
    HomeHeader(
        weather = weatherChip(uiState.weather, live, uiState.today),
        onOpenWeather = { onAction(DashboardAction.OpenWeather) },
        nowMs = nowMs,
        version = header.version,
        supplyVolts = header.supplyVolts,
        language = header.language,
        onToggleLanguage = header.onToggleLanguage,
        onOpenInspector = { onAction(DashboardAction.OpenInspector) },
        arranging = uiState.arranging,
        onToggleArrange = { onAction(DashboardAction.ToggleArrange) },
        onResetLayout = { onAction(DashboardAction.ResetLayout) },
        compact = compact,
    )

/** Header weather chip: current weather, else today's forecast, else the car's outside sensor. */
@Composable
private fun weatherChip(weather: WeatherSnapshot, live: LiveCar, today: String): WeatherChip {
    val lang = LocalAppLanguage.current
    val current = weather.current
    val day = weather.days[today]
    val condition = current?.condition ?: day?.condition ?: com.geely.drivemem.core.model.weather.WeatherCondition.Unknown
    return WeatherChip(
        temp = DashboardText.temp(current?.tempC ?: live.outsideTempC),
        label = current?.condition?.label(lang) ?: day?.condition?.label(lang) ?: tr("Weather", "Thời tiết"),
        condition = condition,
        isDay = current?.isDay ?: true,
    )
}

/**
 * Split screen / narrow window: one scrolling column. Drive & Battery gets a full-width row, the
 * other cards go two per row in the user's order; a card left alone takes the full width.
 */
@Composable
private fun CompactDashboard(
    uiState: DashboardUiState,
    live: LiveCar,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier,
    nowMs: Long,
    volume: VolumeState,
    header: HeaderInfo,
    vehicle: VehicleStatus,
) {
    val layout = uiState.layout
    val move: (HomeCard, Int) -> Unit = { card, d -> onAction(DashboardAction.MoveCard(card, d)) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = DaBlockGap)) {
        Header(uiState, live, onAction, nowMs, header, compact = true)
        val topRows = layout.top.filter { it == HomeCard.DriveBattery }.map { listOf(it) } +
            listOf(layout.top.filter { it != HomeCard.DriveBattery }).filter { it.isNotEmpty() }
        topRows.forEach { cards ->
            val h = if (cards.first() == HomeCard.DriveBattery) 360.dp else 330.dp
            Row(Modifier.padding(bottom = DaBlockGap).fillMaxWidth().height(h), horizontalArrangement = Arrangement.spacedBy(DaBlockGap)) {
                cards.forEach { card ->
                    val i = layout.top.indexOf(card)
                    val w = 1f
                    ArrangeSlot(card, i, layout.top.size, uiState.arranging, move, Modifier.weight(w).fillMaxHeight()) { m ->
                        TopCard(card, uiState, live, vehicle, nowMs, onAction, m)
                    }
                }
            }
        }
        layout.stats.chunked(2).forEach { cards ->
            val h = 260.dp
            Row(Modifier.padding(bottom = DaBlockGap).fillMaxWidth().height(h), horizontalArrangement = Arrangement.spacedBy(DaBlockGap)) {
                cards.forEach { card ->
                    ArrangeSlot(card, layout.stats.indexOf(card), layout.stats.size, uiState.arranging, move, Modifier.weight(1f).fillMaxHeight()) { m ->
                        StatsCard(card, uiState, live, volume, onAction, m)
                    }
                }
            }
        }
        AppsCard(uiState.pinnedApps, onAction, Modifier.fillMaxWidth().height(230.dp))
    }
}

/**
 * Full screen: fixed to one screen (no scrolling), the three rows share the height by weight.
 * Sized for the car's app window (1768 x 866 dp after rail and padding): top ~335, stats ~225, Apps ~200.
 */
@Composable
private fun WideDashboard(
    uiState: DashboardUiState,
    live: LiveCar,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier,
    nowMs: Long,
    volume: VolumeState,
    header: HeaderInfo,
    vehicle: VehicleStatus,
) {
    Column(modifier.fillMaxSize()) {
        // HAL Inspector is hidden: long-press the wordmark to open it (only needed to read car specs).
        Header(uiState, live, onAction, nowMs, header, compact = false)
        // Weather is as wide as one stat card below it (Today); Volume keeps its width; the
        // Drive & Battery card takes the rest. Both rows can be reordered (arrange mode).
        val layout = uiState.layout
        val move: (HomeCard, Int) -> Unit = { card, d -> onAction(DashboardAction.MoveCard(card, d)) }
        // Top row: Drive & Battery and Doors, 6 : 4. Weather lives in the header chip.
        Row(Modifier.weight(1.5f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DaBlockGap)) {
            layout.top.forEachIndexed { i, card ->
                val slot = Modifier.weight(if (card == HomeCard.DriveBattery) 6f else 4f).fillMaxHeight()
                ArrangeSlot(card, i, layout.top.size, uiState.arranging, move, slot) { m ->
                    TopCard(card, uiState, live, vehicle, nowMs, onAction, m)
                }
            }
        }
        Row(
            Modifier.padding(top = DaBlockGap).weight(1.0f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DaBlockGap),
        ) {
            layout.stats.forEachIndexed { i, card ->
                // Stats 1.5 each, Volume 4 (person's ratio 1.5-1.5-1.5-1.5-4).
                val w = if (card == HomeCard.Volume) 4f else 1.5f
                ArrangeSlot(card, i, layout.stats.size, uiState.arranging, move, Modifier.weight(w).fillMaxHeight()) { m ->
                    StatsCard(card, uiState, live, volume, onAction, m)
                }
            }
        }
        AppsCard(uiState.pinnedApps, onAction, Modifier.padding(top = DaBlockGap).weight(0.9f))
    }
}

/** One card of the top row. */
@Composable
private fun TopCard(
    card: HomeCard,
    uiState: DashboardUiState,
    live: LiveCar,
    vehicle: VehicleStatus,
    nowMs: Long,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier,
) = when (card) {
    HomeCard.Weather -> WeatherCard(uiState.weather, live, uiState.today, nowMs, onAction, modifier)
    HomeCard.Status -> DoorsCard(vehicle, modifier)
    else -> DriveBatteryCard(live, modifier)
}

/** One card of the stats row. */
@Composable
private fun StatsCard(
    card: HomeCard,
    uiState: DashboardUiState,
    live: LiveCar,
    volume: VolumeState,
    onAction: (DashboardAction) -> Unit,
    modifier: Modifier,
) {
    val s = uiState.summary
    when (card) {
        HomeCard.Volume -> VolumeCard(volume, onAction, modifier)
        HomeCard.Month -> {
            val month = s?.month
            StatCard(
                title = tr("This month", "Tháng này"),
                value = DashboardText.whole(month?.distanceKm),
                unit = "km",
                lines = listOf(
                    tr("Efficiency", "Tiêu thụ") to (month?.let { DashboardText.efficiency(it.efficiencyKwh100km) + " kWh/100km" } ?: "—"),
                    tr("Charged", "Đã sạc") to (month?.let { String.format(Locale.US, "%.0f kWh", it.chargeKwh) } ?: "—"),
                    tr("Charging cost", "Chi phí sạc") to (month?.let { DashboardText.vnd(it.chargeCost) } ?: "—"),
                ),
                modifier = modifier,
            )
        }
        HomeCard.LastTrip -> LastTripCard(uiState.summary?.lastTrip, modifier)
        HomeCard.FullCharge -> {
            val full = s?.fullCharge
            StatCard(
                title = tr("Full charge (LFP)", "Sạc đầy (LFP)"),
                value = full?.takeIf { it.lastFullMs > 0 }?.daysSince?.toString() ?: "—",
                unit = tr("days ago", "ngày trước"),
                valueColor = if (full?.isDue == true) DaTheme.colors.warn else DaTheme.colors.text,
                lines = listOf(
                    tr("Goal", "Mục tiêu") to (full?.let { tr("every ${it.intervalDays} days", "mỗi ${it.intervalDays} ngày") } ?: "—"),
                    tr("Status", "Trạng thái") to when {
                        full == null -> "—"
                        full.lastFullMs <= 0 -> tr("None recorded", "Chưa ghi nhận")
                        full.isDue -> tr("Charge to 100% soon", "Nên sạc đầy 100%")
                        else -> tr("OK", "Ổn")
                    },
                ),
                modifier = modifier,
            )
        }
        else -> {
            val today = s?.today
            StatCard(
                title = tr("Today", "Hôm nay"),
                value = DashboardText.km(today?.distanceKm),
                unit = "km",
                lines = listOf(
                    tr("Driving", "Thời gian lái") to (today?.let { DashboardText.duration(it.drivingMinutes) } ?: "—"),
                    tr("Efficiency", "Tiêu thụ") to (today?.let { DashboardText.efficiency(it.efficiencyKwh100km) + " kWh/100km" } ?: "—"),
                    tr("Trips", "Số chuyến") to (today?.sessions?.count { it is DaySession.Drive }?.toString() ?: "—"),
                ),
                modifier = modifier,
            )
        }
    }
}

/** Most recent drive: distance, when and how long, battery used, consumption. */
@Composable
private fun LastTripCard(trip: DaySession.Drive?, modifier: Modifier) {
    val lang = LocalAppLanguage.current
    StatCard(
        title = tr("Last trip", "Chuyến gần nhất"),
        value = DashboardText.km(trip?.distanceKm),
        unit = "km",
        lines = listOf(
            tr("When", "Lúc") to (trip?.let { DashboardText.tripWhen(it.startMs, it.endMs, lang) } ?: tr("No trip in 14 days", "Chưa có chuyến")),
            tr("Battery", "Pin") to (trip?.let { "${it.socStart}% → ${it.socEnd}%" } ?: "—"),
            tr("Efficiency", "Tiêu thụ") to (trip?.let { DashboardText.efficiency(it.efficiencyKwh100km) + " kWh/100km" } ?: "—"),
        ),
        modifier = modifier,
    )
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
        com.geely.drivemem.core.designsystem.component.DaCardTitle(tr("Weather", "Thời tiết")) {
            Text(tr("Details ›", "Chi tiết ›"), style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = c.cool)
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            DaWeatherIcon(current?.condition ?: day?.condition ?: com.geely.drivemem.core.model.weather.WeatherCondition.Unknown, size = 72.dp, isDay = current?.isDay ?: true)
            Spacer(Modifier.width(14.dp))
            Column {
                BigValue(DashboardText.temp(current?.tempC ?: live.outsideTempC), "", size = 48)
                Text(current?.condition?.label(LocalAppLanguage.current) ?: day?.condition?.label(LocalAppLanguage.current) ?: tr("No weather yet", "Chưa có thời tiết"), style = DaTheme.typography.label, color = c.text)
            }
        }
        Spacer(Modifier.weight(1f).height(10.dp))
        // Narrow card (one stat column wide): two tiles, rain folds into the second.
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FactTile(tr("Car sensor", "Cảm biến xe"), DashboardText.temp(live.outsideTempC), Modifier.weight(1f))
            FactTile(tr("Today", "Hôm nay"), day?.tempRange ?: "—", Modifier.weight(1.15f))
        }
        day?.precipitationMm?.takeIf { it >= 0.5 }?.let {
            Text(
                tr("Rain", "Mưa") + String.format(Locale.US, " %.0f mm", it),
                style = DaTheme.typography.caption,
                color = c.cool,
                modifier = Modifier.padding(top = 6.dp),
                maxLines = 1,
            )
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
    DaCard(modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
        CardTitle(title)
        BigValue(value, unit, valueColor, size = 40)
        Spacer(Modifier.height(4.dp))
        lines.forEach { (l, v) -> LineRow(l, v) }
    }
}

@Composable
private fun ColumnScope.LineRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, modifier = Modifier.weight(1f))
        Text(value, style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = DaTheme.colors.text, maxLines = 1)
    }
}
