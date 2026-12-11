package com.geely.drivemem.feature.trends

import com.geely.drivemem.core.designsystem.format.DaFormat
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.trends.MonthSummary
import com.geely.drivemem.core.model.trends.TrendPeriod
import com.geely.drivemem.core.model.trends.TrendSeries
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.geely.drivemem.core.model.tx
import kotlin.math.abs

data class TrendsUiState(
    val period: TrendPeriod = TrendPeriod.MONTH,
    /** Null while the first load runs. */
    val series: TrendSeries? = null,
    val fullCharge: FullChargeStatus? = null,
    val acPrice: Long = 0,
    val dialog: TrendsDialog? = null,
    /** One-shot toast text, cleared with [TrendsAction.NoticeShown]. */
    val notice: String? = null,
) {
    val chart: TrendsChartText? get() = series?.let { TrendsChartText.of(it, period) }
}

sealed interface TrendsDialog {
    data object AcPrice : TrendsDialog
    data object ConfirmRecalc : TrendsDialog
    data object FullChargeDate : TrendsDialog
    data class Summary(val summary: MonthSummary) : TrendsDialog
}

sealed interface TrendsAction {
    data object Refresh : TrendsAction
    data class SelectPeriod(val period: TrendPeriod) : TrendsAction
    data object ToggleInterval : TrendsAction
    data object PickFullChargeDate : TrendsAction
    /** Local midnight of the picked day. */
    data class FullChargeDatePicked(val dayStartMs: Long) : TrendsAction
    data object EditAcPrice : TrendsAction
    data class AcPriceEntered(val text: String) : TrendsAction
    data object AskRecalc : TrendsAction
    data object ConfirmRecalc : TrendsAction
    data object ShowLastMonth : TrendsAction
    data object DismissDialog : TrendsAction
    data object NoticeShown : TrendsAction
}

/** Headline and sub lines of the two chart cards (TrendsView.show). */
data class TrendsChartText(
    val distanceHead: String,
    val distanceSub: String,
    val costHead: String,
    val costSub: String,
    val note: String,
) {
    companion object {
        fun of(series: TrendSeries, period: TrendPeriod): TrendsChartText {
            val dist = series.distanceKm
            val cost = series.cost
            val lastDist = dist.lastOrNull() ?: 0.0
            val lastCost = cost.lastOrNull() ?: 0.0
            val perKm = if (lastCost > 0 && lastDist >= 1.0) String.format(Locale.US, "%,.0f đ/km", lastCost / lastDist) else ""
            val costDelta = delta(cost, period)
            val costSub = when {
                lastCost <= 0 && cost.none { it > 0 } -> tx("No charging costs yet", "Chưa có chi phí sạc")
                costDelta.isEmpty() -> perKm
                perKm.isEmpty() -> costDelta
                else -> "$costDelta  ·  $perKm"
            }
            return TrendsChartText(
                distanceHead = DaFormat.km(lastDist),
                distanceSub = delta(dist, period),
                costHead = if (lastCost > 0) DaFormat.vnd(lastCost) else "—",
                costSub = costSub,
                note = tx("The last bar is the current ${period.unit}, still in progress.", "Cột cuối là ${period.unitVi} hiện tại, chưa kết thúc."),
            )
        }

        /** "▲ 12% vs last week" comparing the last two bars. */
        fun delta(values: List<Double>, period: TrendPeriod): String {
            if (values.size < 2) return ""
            val prev = values[values.size - 2]
            val cur = values.last()
            val against = if (period == TrendPeriod.DAY) tx("yesterday", "hôm qua") else tx("last ${period.unit}", "${period.unitVi} trước")
            if (prev <= 0) return if (cur > 0) tx("no data ", "không có dữ liệu ") + against else ""
            val pct = (cur - prev) / prev * 100.0
            val arrow = when {
                pct > 0.5 -> "▲ "
                pct < -0.5 -> "▼ "
                else -> ""
            }
            return String.format(Locale.US, tx("%s%.0f%% vs %s", "%s%.0f%% so với %s"), arrow, abs(pct), against)
        }
    }
}

/** Texts of the Full charge card. */
data class FullChargeText(val head: String, val sub: String) {
    companion object {
        fun of(status: FullChargeStatus): FullChargeText = if (status.lastFullMs > 0) {
            FullChargeText(
                head = if (status.daysSince == 0) {
                    tx("Charged to 100% today", "Đã sạc đầy 100% hôm nay")
                } else {
                    tx("${status.daysSince} days since the last 100% charge", "${status.daysSince} ngày từ lần sạc đầy 100% gần nhất")
                },
                sub = tx(
                    "Last full charge: ${dateText(status.lastFullMs)}. Goal: at least every ${status.intervalDays} days.",
                    "Lần sạc đầy gần nhất: ${dateText(status.lastFullMs)}. Mục tiêu: ít nhất mỗi ${status.intervalDays} ngày.",
                ),
            )
        } else {
            FullChargeText(
                head = tx("No 100% charge recorded yet", "Chưa ghi nhận lần sạc đầy 100%"),
                sub = tx(
                    "Counting from the first run (${status.daysSince} days ago). Goal: at least every " +
                        "${status.intervalDays} days. If you charged to 100% before, set the date below.",
                    "Tính từ lần chạy đầu (${status.daysSince} ngày trước). Mục tiêu: ít nhất mỗi " +
                        "${status.intervalDays} ngày. Nếu đã sạc đầy trước đó, hãy chọn ngày bên dưới.",
                ),
            )
        }

        fun dateText(ms: Long): String = SimpleDateFormat(tx("d MMM yyyy", "d/M/yyyy"), Locale.US).format(Date(ms))
    }
}
