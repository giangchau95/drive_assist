package com.geely.drivemem.feature.trends

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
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
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaScreenHeader
import com.geely.drivemem.core.designsystem.component.DaSegmented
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
    val lang = LocalAppLanguage.current
    val spacing = DaTheme.spacing
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        DaScreenHeader(tr("Trends", "Xu hướng"), subtitle = tr(uiState.period.subtitle, uiState.period.subtitleVi).replaceFirstChar { it.uppercase() }) {
            DaButton(tr("Last month summary", "Tổng kết tháng trước"), { onAction(TrendsAction.ShowLastMonth) })
            DaSegmented(
                options = TrendPeriod.entries,
                selected = uiState.period,
                label = { it.label(lang) },
                onSelect = { onAction(TrendsAction.SelectPeriod(it)) },
            )
        }
        val chart = uiState.chart
        val series = uiState.series
        Row(horizontalArrangement = Arrangement.spacedBy(DaBlockGap)) {
            ChartCard(
                title = tr("Distance driven", "Quãng đường đã đi"),
                head = chart?.distanceHead ?: "…",
                sub = chart?.distanceSub.orEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                DaBarChart(
                    values = series?.distanceKm.orEmpty(),
                    labels = series?.labels.orEmpty(),
                    emptyText = if (series == null) "" else tr("No data yet", "Chưa có dữ liệu"),
                    format = DaFormat::whole,
                )
            }
            ChartCard(
                title = tr("Charging cost", "Chi phí sạc"),
                head = chart?.costHead ?: "…",
                sub = chart?.costSub.orEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                DaBarChart(
                    values = series?.cost.orEmpty(),
                    labels = series?.labels.orEmpty(),
                    emptyText = if (series == null) "" else tr("No costs entered yet", "Chưa nhập chi phí"),
                    barColor = DaTheme.colors.heat,
                    format = DaFormat::compactVnd,
                )
            }
        }
        Text(
            chart?.note.orEmpty(),
            style = DaTheme.typography.caption,
            color = DaTheme.colors.textDim,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )
        Row(
            Modifier.padding(top = 12.dp).height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(DaBlockGap),
        ) {
            FullChargeCard(uiState, onAction, Modifier.weight(1f).fillMaxHeight())
            PriceCard(uiState.acPrice, onAction, Modifier.weight(1f).fillMaxHeight())
        }
        Spacer(Modifier.height(spacing.md))
    }
    TrendsDialogs(uiState, onAction)
}

private fun TrendPeriod.label(lang: com.geely.drivemem.core.model.AppLanguage): String =
    (if (lang == com.geely.drivemem.core.model.AppLanguage.Vietnamese) unitVi else unit).replaceFirstChar { it.uppercase() }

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
private fun CardTitle(text: String) = com.geely.drivemem.core.designsystem.component.DaCardTitle(text)

@Composable
private fun FullChargeCard(uiState: TrendsUiState, onAction: (TrendsAction) -> Unit, modifier: Modifier = Modifier) {
    val status = uiState.fullCharge
    val text = status?.let(FullChargeText::of)
    DaCard(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        CardTitle(tr("Full charge (LFP battery)", "Sạc đầy (pin LFP)"))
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
                    tr("Goal: every ${status.intervalDays} days  →  $other", "Mục tiêu: mỗi ${status.intervalDays} ngày  →  $other"),
                    { onAction(TrendsAction.ToggleInterval) },
                    Modifier.fillMaxWidth(),
                )
                DaButton(tr("I charged to 100% on…", "Tôi đã sạc đầy 100% vào…"), { onAction(TrendsAction.PickFullChargeDate) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PriceCard(acPrice: Long, onAction: (TrendsAction) -> Unit, modifier: Modifier = Modifier) {
    DaCard(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        CardTitle(tr("Charging price", "Giá sạc"))
        Text(
            "AC: " + DaFormat.vnd(acPrice.toDouble()).replace(" đ", " đ/kWh"),
            style = DaTheme.typography.title,
            color = DaTheme.colors.text,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            tr(
                "AC sessions are costed automatically. For DC fast charging the price depends on the provider: " +
                    "open Charging history and enter the price per kWh (or the total) for each DC session.",
                "Phiên sạc AC được tính tiền tự động. Sạc nhanh DC thì giá tuỳ nhà cung cấp: " +
                    "mở Lịch sử sạc và nhập giá mỗi kWh (hoặc tổng tiền) cho từng phiên DC.",
            ),
            style = DaTheme.typography.bodyDim,
            color = DaTheme.colors.textDim,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DaButton(tr("Change AC price", "Đổi giá AC"), { onAction(TrendsAction.EditAcPrice) }, Modifier.fillMaxWidth())
            DaButton(tr("Recalculate AC sessions", "Tính lại các phiên AC"), { onAction(TrendsAction.AskRecalc) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TrendsDialogs(uiState: TrendsUiState, onAction: (TrendsAction) -> Unit) {
    val dismiss = { onAction(TrendsAction.DismissDialog) }
    when (val dialog = uiState.dialog) {
        null -> Unit
        TrendsDialog.AcPrice -> DaNumberInputDialog(
            title = tr("AC price (VND per kWh)", "Giá AC (VND mỗi kWh)"),
            initial = uiState.acPrice.toString(),
            onConfirm = { onAction(TrendsAction.AcPriceEntered(it)) },
            onDismiss = dismiss,
        )
        TrendsDialog.ConfirmRecalc -> DaDialog(
            title = tr("Recalculate AC sessions?", "Tính lại các phiên AC?"),
            message = tr(
                "The cost of every finished AC session will be replaced by kWh × " +
                    DaFormat.vnd(uiState.acPrice.toDouble()) + ". Costs you typed by hand for AC sessions will be " +
                    "overwritten. DC sessions are not touched.",
                "Chi phí mọi phiên AC đã xong sẽ được thay bằng kWh × " +
                    DaFormat.vnd(uiState.acPrice.toDouble()) + ". Chi phí AC bạn nhập tay sẽ bị ghi đè. " +
                    "Phiên DC không bị ảnh hưởng.",
            ),
            onDismiss = dismiss,
        ) {
            DaButton(tr("Cancel", "Huỷ"), dismiss)
            DaButton(tr("Recalculate", "Tính lại"), { onAction(TrendsAction.ConfirmRecalc) }, style = DaButtonStyle.Primary)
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
        dismissButton = { DaButton(tr("Cancel", "Huỷ"), onDismiss) },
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

