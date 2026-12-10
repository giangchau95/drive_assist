package com.geely.drivemem.feature.trends

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.designsystem.component.DaBarChart
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaDialog
import com.geely.drivemem.core.designsystem.component.DaNumberInputDialog
import com.geely.drivemem.core.designsystem.format.DaFormat
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.trends.TrendPeriod
import java.util.Calendar
import java.util.TimeZone

@Composable
fun TrendsRoute(
    modifier: Modifier = Modifier,
    viewModel: TrendsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Coming back to the app (e.g. after a charge) reloads like the old tab did on show.
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(TrendsAction.Refresh)
        onPauseOrDispose { }
    }
    val context = LocalContext.current
    LaunchedEffect(uiState.notice) {
        val notice = uiState.notice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
        viewModel.onAction(TrendsAction.NoticeShown)
    }
    TrendsScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier)
}

@Composable
fun TrendsScreen(
    uiState: TrendsUiState,
    onAction: (TrendsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DaTheme.spacing
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            "TRENDS",
            style = DaTheme.typography.label.copy(letterSpacing = 0.8.sp),
            color = DaTheme.colors.textDim,
        )
        PeriodRow(uiState.period, onAction, Modifier.padding(top = 14.dp, bottom = 16.dp))
        val chart = uiState.chart
        val series = uiState.series
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartCard(
                title = "Distance driven",
                head = chart?.distanceHead ?: "…",
                sub = chart?.distanceSub.orEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                DaBarChart(
                    values = series?.distanceKm.orEmpty(),
                    labels = series?.labels.orEmpty(),
                    emptyText = if (series == null) "" else "No data yet",
                    format = DaFormat::whole,
                )
            }
            ChartCard(
                title = "Charging cost",
                head = chart?.costHead ?: "…",
                sub = chart?.costSub.orEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                DaBarChart(
                    values = series?.cost.orEmpty(),
                    labels = series?.labels.orEmpty(),
                    emptyText = if (series == null) "" else "No costs entered yet",
                    barColor = DaTheme.colors.heat,
                    format = DaFormat::compactVnd,
                )
            }
        }
        Text(
            chart?.note.orEmpty(),
            style = DaTheme.typography.caption,
            color = DaTheme.colors.textDim,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 4.dp),
        )
        Row(
            Modifier.padding(top = 16.dp).height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FullChargeCard(uiState, onAction, Modifier.weight(1f).fillMaxHeight())
            PriceCard(uiState.acPrice, onAction, Modifier.weight(1f).fillMaxHeight())
        }
        Spacer(Modifier.height(spacing.md))
    }
    TrendsDialogs(uiState, onAction)
}

@Composable
private fun PeriodRow(selected: TrendPeriod, onAction: (TrendsAction) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TrendPeriod.entries.forEach { p ->
            DaButton(
                text = p.label,
                onClick = { onAction(TrendsAction.SelectPeriod(p)) },
                style = if (p == selected) DaButtonStyle.Primary else DaButtonStyle.Secondary,
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(selected.subtitle, style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim)
        Spacer(Modifier.width(24.dp))
        DaButton("Last month summary", { onAction(TrendsAction.ShowLastMonth) })
    }
}

private val TrendPeriod.label: String get() = unit.replaceFirstChar { it.uppercase() }

@Composable
private fun ChartCard(
    title: String,
    head: String,
    sub: String,
    modifier: Modifier = Modifier,
    chart: @Composable () -> Unit,
) {
    DaCard(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        CardTitle(title)
        Text(head, style = DaTheme.typography.display, color = DaTheme.colors.text, modifier = Modifier.padding(top = 6.dp))
        Text(
            sub,
            style = DaTheme.typography.caption,
            color = DaTheme.colors.textDim,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )
        chart()
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(text, style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = DaTheme.colors.textDim)
}

@Composable
private fun FullChargeCard(uiState: TrendsUiState, onAction: (TrendsAction) -> Unit, modifier: Modifier = Modifier) {
    val status = uiState.fullCharge
    val text = status?.let(FullChargeText::of)
    DaCard(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        CardTitle("Full charge (LFP battery)")
        Text(
            text?.head ?: "…",
            style = DaTheme.typography.title,
            color = when {
                status == null -> DaTheme.colors.text
                status.isDue -> DaTheme.colors.warn
                else -> DaTheme.colors.good
            },
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text?.sub.orEmpty(),
            style = DaTheme.typography.bodyDim,
            color = DaTheme.colors.textDim,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        if (status != null) {
            val other = if (status.intervalDays == 30) 15 else 30
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DaButton(
                    "Goal: every ${status.intervalDays} days  →  $other",
                    { onAction(TrendsAction.ToggleInterval) },
                    Modifier.fillMaxWidth(),
                )
                DaButton("I charged to 100% on…", { onAction(TrendsAction.PickFullChargeDate) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PriceCard(acPrice: Long, onAction: (TrendsAction) -> Unit, modifier: Modifier = Modifier) {
    DaCard(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        CardTitle("Charging price")
        Text(
            "AC: " + DaFormat.vnd(acPrice.toDouble()).replace(" đ", " đ/kWh"),
            style = DaTheme.typography.title,
            color = DaTheme.colors.text,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            "AC sessions are costed automatically. For DC fast charging the price depends on the provider: " +
                "open Charging history and enter the price per kWh (or the total) for each DC session.",
            style = DaTheme.typography.bodyDim,
            color = DaTheme.colors.textDim,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DaButton("Change AC price", { onAction(TrendsAction.EditAcPrice) }, Modifier.fillMaxWidth())
            DaButton("Recalculate AC sessions", { onAction(TrendsAction.AskRecalc) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TrendsDialogs(uiState: TrendsUiState, onAction: (TrendsAction) -> Unit) {
    val dismiss = { onAction(TrendsAction.DismissDialog) }
    when (val dialog = uiState.dialog) {
        null -> Unit
        TrendsDialog.AcPrice -> DaNumberInputDialog(
            title = "AC price (VND per kWh)",
            initial = uiState.acPrice.toString(),
            onConfirm = { onAction(TrendsAction.AcPriceEntered(it)) },
            onDismiss = dismiss,
        )
        TrendsDialog.ConfirmRecalc -> DaDialog(
            title = "Recalculate AC sessions?",
            message = "The cost of every finished AC session will be replaced by kWh × " +
                DaFormat.vnd(uiState.acPrice.toDouble()) + ". Costs you typed by hand for AC sessions will be " +
                "overwritten. DC sessions are not touched.",
            onDismiss = dismiss,
        ) {
            DaButton("Cancel", dismiss)
            DaButton("Recalculate", { onAction(TrendsAction.ConfirmRecalc) }, style = DaButtonStyle.Primary)
        }
        TrendsDialog.FullChargeDate -> FullChargeDatePicker(
            onPicked = { onAction(TrendsAction.FullChargeDatePicked(it)) },
            onDismiss = dismiss,
        )
        is TrendsDialog.Summary -> MonthSummaryDialog(dialog.summary, onClose = dismiss)
    }
}

/** Date picker limited to today and earlier. Returns local midnight of the picked day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullChargeDatePicker(onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= System.currentTimeMillis()
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            DaButton("OK", {
                state.selectedDateMillis?.let { onPicked(utcDayToLocalMidnight(it)) } ?: onDismiss()
            }, style = DaButtonStyle.Primary)
        },
        dismissButton = { DaButton("Cancel", onDismiss) },
    ) {
        DatePicker(state = state)
    }
}

/** The picker returns UTC midnight of the day; the app works in local days. */
internal fun utcDayToLocalMidnight(utcMs: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
    return Calendar.getInstance().apply {
        clear()
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }.timeInMillis
}

