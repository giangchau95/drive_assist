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
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        DaScreenHeader(tr("Charging stats", "Thống kê sạc")) {
            DaSegmented(
                options = listOf(30, 365),
                selected = uiState.periodDays,
                label = { if (it == 30) lang.pick("Last 30 days", "30 ngày qua") else lang.pick("Last 12 months", "12 tháng qua") },
                onSelect = { onAction(ChargingAction.SelectPeriod(it)) },
            )
        }
        KpiCard(uiState.overview)
        com.geely.drivemem.core.designsystem.layout.DaAdaptiveRow(Modifier.padding(top = DaBlockGap), weights = listOf(46f, 54f)) { i, m ->
          if (i == 0) SessionsCard(uiState, onAction, m) else
            Column(m, verticalArrangement = Arrangement.spacedBy(DaBlockGap)) {
                DaCard(contentPadding = PaddingValues(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardLabel(tr("Battery range · chronological", "Mức pin · theo thời gian"), Modifier.weight(1f))
                        Text("● AC", style = DaTheme.typography.caption, color = DaTheme.colors.accent)
                        Spacer(Modifier.width(12.dp))
                        Text("● DC", style = DaTheme.typography.caption, color = DaTheme.colors.good)
                    }
                    Box(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                        ChargeSocChart(
                            sessions = uiState.overview?.sessions.orEmpty(),
                            selectedId = uiState.selectedId,
                            onSelect = { onAction(ChargingAction.Select(it)) },
                        )
                    }
                }
                DaCard(contentPadding = PaddingValues(16.dp)) {
                    CardLabel(tr("Energy Balance", "Cân bằng năng lượng"))
                    EnergyBalanceChart(uiState.overview?.balance.orEmpty(), Modifier.padding(top = 8.dp))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    ChargingDialogs(uiState, onAction)
}

@Composable
private fun CardLabel(text: String, modifier: Modifier = Modifier) =
    com.geely.drivemem.core.designsystem.component.DaCardTitle(text, modifier)

@Composable
private fun KpiCard(o: ChargingOverview?, modifier: Modifier = Modifier) {
    val dash = "—"
    DaCard(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)) {
        // One row of six on the wide head-unit screen; two rows of three in split screen.
        val tiles: List<@Composable (Modifier) -> Unit> = listOf(
            { m -> Tile(o?.count?.toString() ?: dash, tr("charges", "lần sạc"), m) },
            { m -> Tile(o?.let { String.format(Locale.US, "%.1f kWh", it.totalKwh) } ?: dash, tr("Energy", "Năng lượng"), m, DaTheme.colors.cool) },
            { m -> Tile(o?.takeIf { it.costedCount > 0 }?.let { ChargeLabels.vnd(it.totalCost) } ?: dash, tr("Total cost", "Tổng chi phí"), m) },
            { m -> Tile(o?.costPerKwh?.let(ChargeLabels::vnd) ?: dash, tr("Cost / kWh", "Giá / kWh"), m) },
            { m -> Tile(o?.costPer100Km?.let(ChargeLabels::vnd) ?: dash, tr("Cost / 100 km", "Chi phí / 100 km"), m) },
            { m -> Tile(o?.let { String.format(Locale.US, "%.0f km", it.distanceKm) } ?: dash, tr("Distance", "Quãng đường"), m, DaTheme.colors.textDim) },
        )
        val perRow = if (com.geely.drivemem.core.designsystem.layout.LocalCompact.current) 3 else 6
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tiles.chunked(perRow).forEach { row -> Row { row.forEach { it(Modifier.weight(1f)) } } }
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = DaTheme.colors.text) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = DaTheme.typography.headline.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp), color = color)
        Text(label, style = DaTheme.typography.caption, color = DaTheme.colors.textDim)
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
        CardLabel(tr("Charging sessions · newest first", "Các phiên sạc · mới nhất trước"))
        if (uiState.overview != null && sessions.isEmpty()) {
            Text(
                tr("No charging session recorded yet.", "Chưa ghi nhận phiên sạc nào."),
                style = DaTheme.typography.bodyDim,
                color = DaTheme.colors.textDim,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        LazyColumn(Modifier.height(620.dp), state = listState) {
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
            .padding(top = 16.dp)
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
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
