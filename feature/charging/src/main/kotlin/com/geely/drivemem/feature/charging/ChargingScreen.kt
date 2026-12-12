package com.geely.drivemem.feature.charging

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.pick
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaKpiCard
import com.geely.drivemem.core.designsystem.component.DaKpiRowHeight
import com.geely.drivemem.core.designsystem.component.kpiValue
import androidx.compose.ui.text.AnnotatedString
import com.geely.drivemem.core.designsystem.component.DaScreenHeader
import com.geely.drivemem.core.designsystem.component.DaSegmented
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.charging.ChargingOverview
import java.util.Locale

@Composable
fun ChargingRoute(modifier: Modifier = Modifier, viewModel: ChargingViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(ChargingAction.Refresh)
        onPauseOrDispose { }
    }
    val context = LocalContext.current
    LaunchedEffect(uiState.notice) {
        val notice = uiState.notice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
        viewModel.onAction(ChargingAction.NoticeShown)
    }
    ChargingScreen(uiState, viewModel::onAction, modifier)
}

@Composable
fun ChargingScreen(uiState: ChargingUiState, onAction: (ChargingAction) -> Unit, modifier: Modifier = Modifier) {
    val lang = LocalAppLanguage.current
    val compact = com.geely.drivemem.core.designsystem.layout.LocalCompact.current
    // Full screen fits like Home (session list scrolls inside its card); split screen scrolls.
    Column(if (compact) modifier.fillMaxSize().verticalScroll(rememberScrollState()) else modifier.fillMaxSize()) {
        DaScreenHeader(tr("Charging stats", "Thống kê sạc")) {
            DaSegmented(
                options = listOf(30, 365),
                selected = uiState.periodDays,
                label = { if (it == 30) lang.pick("Last 30 days", "30 ngày qua") else lang.pick("Last 12 months", "12 tháng qua") },
                onSelect = { onAction(ChargingAction.SelectPeriod(it)) },
            )
        }
        KpiRow(uiState.overview)
        com.geely.drivemem.core.designsystem.layout.DaAdaptiveRow(
            Modifier.padding(top = DaBlockGap).then(if (compact) Modifier else Modifier.weight(1f)),
            weights = listOf(46f, 54f),
            equalHeight = true,
        ) { i, m ->
            if (i == 0) {
                SessionsCard(uiState, onAction, if (compact) m.height(560.dp) else m)
            } else {
                DaCard(m, contentPadding = PaddingValues(16.dp)) {
                    CardLabel(tr("Energy balance · 30 days", "Cân bằng năng lượng · 30 ngày"))
                    EnergyBalanceChart(
                        uiState.overview?.balance.orEmpty(),
                        if (compact) Modifier.padding(top = 8.dp) else Modifier.weight(1f).padding(top = 8.dp),
                        fill = !compact,
                    )
                }
            }
        }
        if (compact) Spacer(Modifier.height(24.dp))
    }
    ChargingDialogs(uiState, onAction)
}

@Composable
private fun CardLabel(text: String, modifier: Modifier = Modifier) =
    com.geely.drivemem.core.designsystem.component.DaCardTitle(text, modifier)

/** Four Home-style cards; cost per 100 km is the number people compare, so it is highlighted. */
@Composable
private fun KpiRow(o: ChargingOverview?) {
    val compact = com.geely.drivemem.core.designsystem.layout.LocalCompact.current
    val costed = o?.takeIf { it.costedCount > 0 }
    val ac = o?.sessions?.count { !it.isDcfc } ?: 0
    val dc = o?.sessions?.count { it.isDcfc } ?: 0
    com.geely.drivemem.core.designsystem.layout.DaAdaptiveRow(
        if (compact) Modifier else Modifier.height(DaKpiRowHeight),
        weights = listOf(1f, 1f, 1f, 1f),
        equalHeight = true,
    ) { i, m ->
        when (i) {
            0 -> DaKpiCard(
                tr("Energy charged", "Điện đã sạc"),
                kpiValue(o?.let { String.format(Locale.US, "%.1f", it.totalKwh) } ?: "—", "kWh"),
                listOf(tr("Avg per charge", "TB mỗi lần") to o?.takeIf { it.count > 0 }?.let { String.format(Locale.US, "%.1f kWh", it.totalKwh / it.count) }),
                m,
                valueColor = DaTheme.colors.good,
            )
            1 -> DaKpiCard(
                tr("Total cost", "Tổng chi phí"),
                AnnotatedString(costed?.let { ChargeLabels.vnd(it.totalCost) } ?: "—"),
                listOf(
                    tr("Per kWh", "Giá / kWh") to o?.costPerKwh?.let(ChargeLabels::vnd),
                    tr("Sessions with cost", "Phiên có giá") to costed?.takeIf { it.costedCount < it.count }?.let { "${it.costedCount}/${it.count}" },
                ),
                m,
            )
            2 -> DaKpiCard(
                tr("Cost / 100 km", "Chi phí / 100 km"),
                AnnotatedString(o?.costPer100Km?.let(ChargeLabels::vnd) ?: "—"),
                listOf(tr("Distance driven", "Quãng đường đã chạy") to o?.takeIf { it.distanceKm > 0 }?.let { String.format(Locale.US, "%.0f km", it.distanceKm) }),
                m,
                valueColor = DaTheme.colors.accent,
                highlight = true,
            )
            else -> DaKpiCard(
                tr("Charges", "Số lần sạc"),
                AnnotatedString(o?.count?.toString() ?: "—"),
                listOf("AC" to ac.takeIf { it > 0 }?.toString(), "DC" to dc.takeIf { it > 0 }?.toString()),
                m,
            )
        }
    }
}

@Composable
private fun SessionsCard(uiState: ChargingUiState, onAction: (ChargingAction) -> Unit, modifier: Modifier = Modifier) {
    val sessions = uiState.overview?.sessions.orEmpty()
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.selectedId) {
        val i = sessions.indexOfFirst { it.id == uiState.selectedId }
        if (i >= 0) listState.animateScrollToItem(i)
    }
    DaCard(modifier, contentPadding = PaddingValues(14.dp)) {
        CardLabel(tr("Charging sessions", "Các phiên sạc"))
        if (uiState.overview != null && sessions.isEmpty()) {
            Text(
                tr("No charging session recorded yet.", "Chưa ghi nhận phiên sạc nào."),
                style = DaTheme.typography.bodyDim,
                color = DaTheme.colors.textDim,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        LazyColumn(Modifier.weight(1f), state = listState) {
            items(sessions, key = { it.id }) { s ->
                SessionRow(s, s.id == uiState.selectedId, onAction)
            }
        }
    }
}

@Composable
private fun SessionRow(s: ChargeSummary, selected: Boolean, onAction: (ChargingAction) -> Unit) {
    val color = sessionColor(s)
    val shape = DaTheme.shapes.card
    val dim = DaTheme.colors.textDim
    val unit = SpanStyle(fontSize = 15.sp, color = dim, fontWeight = FontWeight.Medium)
    Column(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(DaTheme.colors.card)
            .border(if (selected) BorderStroke(2.dp, if (s.isDcfc) DaTheme.colors.good else DaTheme.colors.accent) else BorderStroke(1.dp, DaTheme.colors.stroke), shape)
            .clickable { onAction(ChargingAction.Select(s.id)) }
            .padding(start = 16.dp, end = 24.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(if (s.isDcfc) R.drawable.ic_ev_plug_ccs2 else R.drawable.ic_power_plug),
                contentDescription = if (s.isDcfc) "DC" else "AC",
                tint = color,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(ChargeLabels.title(s), style = DaTheme.typography.label, color = DaTheme.colors.text)
            Spacer(Modifier.width(8.dp))
            Text(ChargeLabels.duration(s), style = DaTheme.typography.caption, color = dim, modifier = Modifier.weight(1f))
            Text(
                buildAnnotatedString {
                    append("${s.socStart}")
                    withStyle(unit) { append("%") }
                    append(" → ${s.socEnd}")
                    withStyle(unit) { append("%") }
                    append(String.format(Locale.US, "  +%.1f", s.kwh))
                    withStyle(unit) { append(" kWh") }
                },
                style = DaTheme.typography.headline,
                color = DaTheme.colors.text,
            )
        }
        SocRangeBar(s.socStart, s.socEnd, color, Modifier.padding(start = 32.dp, top = 6.dp))
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(32.dp))
            Text(
                buildAnnotatedString {
                    append(String.format(Locale.US, "%.1f", s.avgPowerW / 1000))
                    withStyle(unit) { append(tr(" kW avg.", " kW TB")) }
                },
                style = DaTheme.typography.headline,
                color = DaTheme.colors.text,
            )
            Box(
                Modifier
                    .size(48.dp)
                    .clip(DaTheme.shapes.control)
                    .clickable { onAction(ChargingAction.ShowCurve(s)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_chart_line), contentDescription = tr("Charging power over time", "Công suất sạc theo thời gian"), tint = dim, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.weight(1f))
            val cost = ChargeLabels.cost(s)
            if (cost != null && s.cost!! >= 0) {
                Text(
                    buildAnnotatedString {
                        append(cost)
                        ChargeLabels.costPerKwh(s)?.let { withStyle(unit) { append("  $it") } }
                    },
                    style = DaTheme.typography.headline,
                    color = DaTheme.colors.accent,
                    modifier = Modifier.clip(DaTheme.shapes.control).clickable { onAction(ChargingAction.EditCost(s)) }.padding(8.dp),
                )
            } else {
                DaButton(tr("+ Cost", "+ Chi phí"), { onAction(ChargingAction.EditCost(s)) })
            }
        }
    }
}

/** Thin 0–100 % track with the charged range filled; replaces the separate "Battery range" chart. */
@Composable
private fun SocRangeBar(start: Int, end: Int, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val track = DaTheme.colors.cardHigh
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val a = start.coerceIn(0, 100) / 100f * size.width
        val b = end.coerceIn(0, 100) / 100f * size.width
        if (b > a) {
            drawRoundRect(color, topLeft = androidx.compose.ui.geometry.Offset(a, 0f), size = androidx.compose.ui.geometry.Size(b - a, size.height), cornerRadius = r)
        }
    }
}
