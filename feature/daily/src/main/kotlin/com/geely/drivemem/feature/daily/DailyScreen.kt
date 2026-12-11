package com.geely.drivemem.feature.daily

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.pick
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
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
import com.geely.drivemem.core.designsystem.component.DaSegmented
import com.geely.drivemem.core.designsystem.component.DaWeatherIcon
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.energy.EnergySource
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.stats.Granularity
import com.geely.drivemem.feature.charging.ChargeCostDialog
import java.util.Locale
import com.geely.drivemem.feature.charging.R as ChargingR

@Composable
fun DailyRoute(modifier: Modifier = Modifier, viewModel: DailyViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(DailyAction.Refresh)
        onPauseOrDispose { }
    }
    val context = LocalContext.current
    LaunchedEffect(uiState.notice) {
        val notice = uiState.notice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
        viewModel.onAction(DailyAction.NoticeShown)
    }
    DailyScreen(uiState, viewModel::onAction, modifier, nowMs = System.currentTimeMillis())
}

@Composable
fun DailyScreen(uiState: DailyUiState, onAction: (DailyAction) -> Unit, modifier: Modifier = Modifier, nowMs: Long) {
    val lang = LocalAppLanguage.current
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        DaScreenHeader(tr("Daily Statistics", "Thống kê theo ngày")) {
            DaSegmented(
                options = Granularity.entries,
                selected = uiState.granularity,
                label = { g ->
                    when (g) {
                        Granularity.DAY -> lang.pick("Day", "Ngày")
                        Granularity.WEEK -> lang.pick("Week", "Tuần")
                        Granularity.MONTH -> lang.pick("Month", "Tháng")
                    }
                },
                onSelect = { onAction(DailyAction.SetGranularity(it)) },
            )
        }
        DaCard(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp)) {
            NavRow(uiState, onAction)
            DaBarChart(
                values = uiState.barKm,
                labels = uiState.barLabels,
                emptyText = if (uiState.barKm.isEmpty()) "" else tr("No driving recorded in this range", "Không có chuyến đi trong khoảng này"),
                height = 190.dp,
                highlightIndex = uiState.selected,
                onBarClick = { onAction(DailyAction.SelectBar(it)) },
                format = DailyText::barValue,
                alwaysShowValues = true,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        val o = uiState.overview
        Row(
            Modifier.padding(top = DaBlockGap).height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(DaBlockGap),
        ) {
            BatteryCard(o, Modifier.weight(1f).fillMaxHeight())
            TimeCard(o, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.padding(top = DaBlockGap).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(DaBlockGap)) {
            SessionsCard(uiState, onAction, nowMs, Modifier.weight(1f).fillMaxHeight())
            HourlyCard(uiState, Modifier.weight(1f).fillMaxHeight())
        }
        Spacer(Modifier.height(24.dp))
    }
    uiState.costDialog?.let { d ->
        ChargeCostDialog(
            session = d.session,
            lastDcPrice = d.lastDcPrice,
            onRememberDcPrice = { onAction(DailyAction.RememberDcPrice(it)) },
            onSave = { onAction(DailyAction.SaveCost(it)) },
            onDismiss = { onAction(DailyAction.DismissDialog) },
        )
    }
}

@Composable
private fun NavRow(uiState: DailyUiState, onAction: (DailyAction) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NavButton(tr("Previous", "Trước"), R.drawable.ic_chevron_left, iconFirst = true, enabled = uiState.canPrev) { onAction(DailyAction.Prev) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                uiState.navLabel,
                style = DaTheme.typography.headline,
                color = DaTheme.colors.text,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            uiState.dayWeather?.let { w -> WeatherLine(w, Modifier.padding(top = 2.dp)) }
        }
        NavButton(tr("Next", "Sau"), R.drawable.ic_chevron_right, iconFirst = false, enabled = uiState.canNext) { onAction(DailyAction.Next) }
    }
}

/** "☁ Rain · 24–29°C · 12 mm", with a note on wet days since rain raises consumption. */
@Composable
private fun WeatherLine(w: DayWeather, modifier: Modifier = Modifier, iconSize: Int = 26) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        DaWeatherIcon(w.condition, size = iconSize.dp)
        Text(
            w.summary(LocalAppLanguage.current),
            style = DaTheme.typography.caption,
            color = if (w.condition.wet) DaTheme.colors.accent else DaTheme.colors.textDim,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun NavButton(text: String, icon: Int, iconFirst: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(DaTheme.shapes.control)
            .background(DaTheme.colors.cardHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.35f)
            .height(54.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconFirst) Icon(painterResource(icon), null, tint = DaTheme.colors.text, modifier = Modifier.size(22.dp).padding(end = 4.dp))
        Text(text, style = DaTheme.typography.label, color = DaTheme.colors.text)
        if (!iconFirst) Icon(painterResource(icon), null, tint = DaTheme.colors.text, modifier = Modifier.size(22.dp).padding(start = 4.dp))
    }
}

private val unitStyle = SpanStyle(fontSize = 0.68.em)
private val heroUnit = SpanStyle(fontSize = 0.4.em)
private val Double.em get() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Em)

private fun valueUnit(value: String, unit: String, style: SpanStyle = unitStyle): AnnotatedString = buildAnnotatedString {
    append(value)
    withStyle(style) { append(" $unit") }
}

@Composable
private fun CardTitle(text: String) = com.geely.drivemem.core.designsystem.component.DaCardTitle(text)

@Composable
private fun Hero(value: AnnotatedString, label: String) {
    Text(value, style = DaTheme.typography.display.copy(fontSize = 44.sp), color = DaTheme.colors.text, modifier = Modifier.padding(top = 8.dp))
    Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim)
}

@Composable
private fun Chip(label: String, value: AnnotatedString, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(DaTheme.shapes.control)
            .background(DaTheme.colors.cardHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim)
        Text(value, style = DaTheme.typography.headline.copy(fontWeight = FontWeight.Bold), color = DaTheme.colors.text)
    }
}

@Composable
private fun ChipRows(chips: List<Pair<String, AnnotatedString>>) {
    chips.chunked(2).forEach { pair ->
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { (l, v) -> Chip(l, v, Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun BatteryCard(o: DayOverview?, modifier: Modifier) {
    DaCard(modifier, contentPadding = PaddingValues(20.dp)) {
        CardTitle(tr("Battery & Charging", "Pin & Sạc"))
        val soc = if (o == null || o.firstBatteryPct < 0 || o.lastBatteryPct < 0) {
            AnnotatedString("—")
        } else {
            buildAnnotatedString {
                append("${o.firstBatteryPct}")
                withStyle(heroUnit) { append("%") }
                append(" → ${o.lastBatteryPct}")
                withStyle(heroUnit) { append("%") }
            }
        }
        Hero(soc, tr("SoC Change", "Thay đổi pin"))
        Spacer(Modifier.height(4.dp))
        ChipRows(
            listOf(
                tr("Energy Charged", "Năng lượng sạc") to valueUnit(if ((o?.chargeKwh ?: 0.0) > 0) String.format(Locale.US, "+%.1f", o!!.chargeKwh) else "0.0", "kWh"),
                tr("Charges", "Lần sạc") to AnnotatedString((o?.chargeCount ?: 0).toString()),
                tr("Outside Temp.", "Nhiệt độ ngoài") to valueUnit(String.format(Locale.US, "%.1f", o?.avgTempC ?: 0.0), "°C"),
                tr("Min SoC", "Pin thấp nhất") to if ((o?.minBatteryPct ?: -1) >= 0) valueUnit(o!!.minBatteryPct.toString(), "%") else AnnotatedString("—"),
            ),
        )
    }
}

@Composable
private fun TimeCard(o: DayOverview?, modifier: Modifier) {
    DaCard(modifier, contentPadding = PaddingValues(20.dp)) {
        CardTitle(tr("Time & Speed", "Thời gian & Tốc độ"))
        Hero(valueUnit(String.format(Locale.US, "%.1f", o?.distanceKm ?: 0.0), "km", heroUnit), tr("Total Distance", "Tổng quãng đường"))
        Spacer(Modifier.height(4.dp))
        val min = Math.round(o?.drivingMinutes ?: 0.0)
        ChipRows(
            listOf(
                tr("Time", "Thời gian") to AnnotatedString(String.format(Locale.US, "%dh %02dm", min / 60, min % 60)),
                tr("Avg Speed", "Tốc độ TB") to valueUnit(String.format(Locale.US, "%.0f", o?.avgSpeedKmh ?: 0.0), "km/h"),
                tr("Efficiency", "Tiêu thụ") to if ((o?.efficiencyKwh100km ?: 0.0) > 0) {
                    valueUnit(String.format(Locale.US, "%.1f", o!!.efficiencyKwh100km), "kWh/100km")
                } else {
                    AnnotatedString("—")
                },
                tr("Elevation", "Độ cao") to if (o != null && (o.ascentM > 0 || o.descentM > 0)) {
                    valueUnit(String.format(Locale.US, "▲%.0f ▼%.0f", o.ascentM, o.descentM), "m")
                } else {
                    AnnotatedString("—")
                },
            ),
        )
    }
}

@Composable
private fun SectionHeading(title: String, summary: AnnotatedString, caption: String) {
    com.geely.drivemem.core.designsystem.component.DaCardTitle(title) {
        Text(summary, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, modifier = Modifier.padding(start = 12.dp))
    }
    Text(caption, style = DaTheme.typography.caption, color = DaTheme.colors.textDim, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun SessionsCard(uiState: DailyUiState, onAction: (DailyAction) -> Unit, nowMs: Long, modifier: Modifier) {
    val o = uiState.overview
    DaCard(modifier, contentPadding = PaddingValues(20.dp)) {
        SectionHeading(
            tr("Day Sessions", "Các phiên trong ngày"),
            AnnotatedString(DailyText.summary(o?.sessions.orEmpty())),
            tr("Trips and charges · most recent first", "Chuyến đi và lần sạc · mới nhất trước"),
        )
        Spacer(Modifier.height(12.dp))
        val periodDays = uiState.periodDays
        if (periodDays == null) {
            val sessions = o?.sessions.orEmpty().reversed()
            if (o != null && sessions.isEmpty()) Empty(tr("No trips or charges recorded on this date.", "Không có chuyến đi hay lần sạc nào trong ngày này."))
            sessions.forEachIndexed { i, s ->
                SessionCard(s, onAction)
                sessions.getOrNull(i + 1)?.let { older ->
                    val gap = s.startMs - older.endMs
                    if (older.endMs > 0 && gap > 0) GapRow(gap)
                }
            }
        } else {
            if (periodDays.isEmpty()) Empty(tr("No trips or charges recorded in this period.", "Không có chuyến đi hay lần sạc nào trong khoảng này."))
            periodDays.forEach { d ->
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(DailyText.capitalized(d.displayDate), style = DaTheme.typography.caption.copy(fontWeight = FontWeight.Bold), color = DaTheme.colors.textDim)
                    uiState.weather[d.date]?.let { w -> WeatherLine(w, Modifier.padding(start = 12.dp), iconSize = 22) }
                    Spacer(Modifier.weight(1f))
                    Text(String.format(Locale.US, "%.1f km", d.distanceKm), style = DaTheme.typography.caption, color = DaTheme.colors.textDim)
                }
                Spacer(Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(DaTheme.colors.stroke))
                if (d.sessions.isEmpty()) {
                    Text(
                        DailyText.noDetails(d.date, nowMs),
                        style = DaTheme.typography.caption,
                        color = DaTheme.colors.textDim,
                        modifier = Modifier.padding(start = 30.dp, top = 2.dp, bottom = 10.dp),
                    )
                } else {
                    d.sessions.reversed().forEach { s -> SessionCard(s, onAction, Modifier.padding(top = 6.dp)) }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim, modifier = Modifier.padding(vertical = 20.dp))
}

@Composable
private fun GapRow(ms: Long) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_parking), null, tint = DaTheme.colors.textDim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(DailyText.gap(ms), style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim)
    }
}

@Composable
private fun SessionCard(s: DaySession, onAction: (DailyAction) -> Unit, modifier: Modifier = Modifier) {
    val c = DaTheme.colors
    val clickable = s is DaySession.Charge && !s.inProgress && s.chargeId > 0
    Column(
        modifier
            .fillMaxWidth()
            .clip(DaTheme.shapes.control)
            .background(c.cardHigh)
            .then(if (clickable) Modifier.clickable { onAction(DailyAction.EditChargeCost(s as DaySession.Charge)) } else Modifier)
            .padding(12.dp),
    ) {
        val icon: Int
        val tint: Color
        when (s) {
            is DaySession.Drive -> {
                icon = R.drawable.ic_car
                tint = c.textDim
            }
            is DaySession.Charge -> {
                icon = if (s.isDcfc) ChargingR.drawable.ic_ev_plug_ccs2 else ChargingR.drawable.ic_power_plug
                tint = if (s.isDcfc) c.good else c.accent
            }
        }
        val end = if (s.endMs > 0) s.endMs else System.currentTimeMillis()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(24.dp))
            Text(
                buildAnnotatedString {
                    append(DailyText.timeRange(s))
                    withStyle(SpanStyle(color = c.textDim, fontWeight = FontWeight.Normal)) { append("  ·  " + DailyText.duration(s.startMs, end)) }
                },
                style = DaTheme.typography.label,
                color = c.text,
                modifier = Modifier.padding(start = 10.dp).weight(1f),
            )
            val right = when (s) {
                is DaySession.Drive -> buildAnnotatedString {
                    append(valueUnit(String.format(Locale.US, "%.1f", s.distanceKm), "km"))
                    append("  •  ")
                    if (s.efficiencyKwh100km > 0) append(valueUnit(String.format(Locale.US, "%.1f", s.efficiencyKwh100km), "kWh/100km")) else append("—")
                }
                is DaySession.Charge -> buildAnnotatedString {
                    withStyle(SpanStyle(color = tint)) { append(String.format(Locale.US, "+%.1f", s.kwh)) }
                    withStyle(unitStyle) { append(" kWh") }
                }
            }
            Text(right, style = DaTheme.typography.headline.copy(fontWeight = FontWeight.Bold), color = c.text)
        }
        val meta = buildAnnotatedString {
            fun label(l: String, v: String, color: Color = c.text) {
                withStyle(SpanStyle(color = c.textDim)) { append(l) }
                withStyle(SpanStyle(color = color)) { append(v) }
            }
            fun divider() = withStyle(SpanStyle(color = c.textDim)) { append("  ·  ") }
            when (s) {
                is DaySession.Drive -> {
                    label(tr("SoC: ", "Pin: "), DailyText.soc(s.socStart, s.socEnd))
                    divider()
                    withStyle(SpanStyle(color = c.heat)) { append(String.format(Locale.US, "▲+%.0fm", s.ascentM)) }
                    append(" ")
                    withStyle(SpanStyle(color = c.cool)) { append(String.format(Locale.US, "▼-%.0fm", s.descentM)) }
                    divider()
                    val energy = when {
                        s.spentKwh > 0 || s.regenKwh > 0 || s.energyKwh != 0.0 -> String.format(Locale.US, "%.1f kWh", s.energyKwh)
                        s.distanceKm > 0 -> "0.0 kWh"
                        else -> "—"
                    }
                    label(tr("Consumption: ", "Tiêu thụ: "), energy)
                    if (s.energySource == EnergySource.ESTIMATED || s.energySource == EnergySource.MIXED) {
                        withStyle(SpanStyle(color = c.textDim)) { append(" ~") }
                    }
                    if (s.regenKwh > 0) {
                        withStyle(SpanStyle(color = c.textDim)) { append(tr(" (Regen ", " (Tái sinh ")) }
                        withStyle(SpanStyle(color = c.cool)) { append(String.format(Locale.US, "+%.1f", s.regenKwh)) }
                        withStyle(SpanStyle(color = c.textDim)) { append(")") }
                    }
                }
                is DaySession.Charge -> {
                    label(tr("SoC: ", "Pin: "), DailyText.soc(s.socStart, s.socEnd))
                    divider()
                    label(tr("Avg Power: ", "Công suất TB: "), String.format(Locale.US, "%.1f kW", s.avgPowerKw))
                    divider()
                    if (s.cost != null && s.cost!! >= 0) {
                        label(tr("Cost: ", "Chi phí: "), String.format(Locale.US, "%,.0f ₫", s.cost), c.accent)
                    } else {
                        withStyle(SpanStyle(color = c.textDim)) { append(tr("Cost not entered", "Chưa nhập chi phí")) }
                    }
                }
            }
        }
        Text(meta, style = DaTheme.typography.bodyDim, modifier = Modifier.padding(start = 34.dp, top = 7.dp))
    }
}

@Composable
private fun HourlyCard(uiState: DailyUiState, modifier: Modifier) {
    val hourly = uiState.hourly
    val total = hourly?.km?.sumOf { it.sum() } ?: 0.0
    DaCard(modifier, contentPadding = PaddingValues(20.dp)) {
        SectionHeading(
            tr("Distance by Hour & Speed", "Quãng đường theo giờ & tốc độ"),
            valueUnit(String.format(Locale.US, "%.1f", total), "km"),
            tr("Distance in km · colors by speed range", "Quãng đường (km) · màu theo dải tốc độ"),
        )
        val colors = speedColors()
        Row(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SPEED_LABELS.forEachIndexed { i, l ->
                Spacer(Modifier.size(12.dp).clip(DaTheme.shapes.control).background(colors[i]))
                Text(l, style = DaTheme.typography.caption, color = DaTheme.colors.text, modifier = Modifier.padding(start = 6.dp, end = 18.dp))
            }
            Text("km/h", style = DaTheme.typography.caption, color = DaTheme.colors.textDim)
        }
        HourlySpeedChart(hourly, colors)
        Text(
            tr("Hour of day", "Giờ trong ngày"),
            style = DaTheme.typography.caption,
            color = DaTheme.colors.textDim,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val SPEED_LABELS = listOf("0–40", "40–80", "80–120", "120+")

@Composable
private fun speedColors(): List<Color> = if (DaTheme.colors.isLight) {
    listOf(Color(0xFF087F78), Color(0xFF2463CC), Color(0xFFC46A09), Color(0xFFB02CA8))
} else {
    listOf(Color(0xFF2DD4BF), Color(0xFF609FFF), Color(0xFFFFB454), Color(0xFFE879F9))
}
