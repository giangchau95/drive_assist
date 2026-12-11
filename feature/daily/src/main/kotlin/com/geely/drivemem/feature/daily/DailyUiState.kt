package com.geely.drivemem.feature.daily

import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.stats.Granularity
import com.geely.drivemem.core.model.stats.HourlySpeed
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyUiState(
    val granularity: Granularity = Granularity.DAY,
    val barLabels: List<String> = emptyList(),
    val barKm: List<Double> = emptyList(),
    val selected: Int = -1,
    val navLabel: String = "",
    /** The selected day, or the totals of the selected week/month. */
    val overview: DayOverview? = null,
    /** Week/month: the days with a trip or charge, newest first. Null in Day mode. */
    val periodDays: List<DayOverview>? = null,
    val hourly: HourlySpeed? = null,
    val costDialog: CostDialog? = null,
    val notice: String? = null,
    /** Weather per date (yyyy-MM-dd) at the car's approximate position. */
    val weather: Map<String, DayWeather> = emptyMap(),
) {
    /** Weather of the selected day, Day mode only. */
    val dayWeather: DayWeather? get() = if (granularity == Granularity.DAY) overview?.date?.let(weather::get) else null

    val canPrev: Boolean get() = selected > 0
    val canNext: Boolean get() = selected in 0 until barKm.lastIndex
}

data class CostDialog(val session: ChargeSummary, val lastDcPrice: Long)

sealed interface DailyAction {
    data object Refresh : DailyAction
    data class SetGranularity(val granularity: Granularity) : DailyAction
    data class SelectBar(val index: Int) : DailyAction
    data object Prev : DailyAction
    data object Next : DailyAction
    data class EditChargeCost(val session: DaySession.Charge) : DailyAction
    data class RememberDcPrice(val vndPerKwh: Long) : DailyAction
    data class SaveCost(val vnd: Long) : DailyAction
    data object DismissDialog : DailyAction
    data object NoticeShown : DailyAction
}

/** Text helpers of DailyStatsView / DailyStatsProvider. */
object DailyText {
    private fun time(ms: Long) = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))

    /** "08:15 – 09:02" or "08:15 – in progress". */
    fun timeRange(s: DaySession): String = time(s.startMs) + " – " + if (s.endMs > 0) time(s.endMs) else com.geely.drivemem.core.model.tx("in progress", "đang diễn ra")

    /** "1h 05m" / "12m" (DailyStatsProvider.formatDuration). */
    fun duration(startMs: Long, endMs: Long): String {
        val sec = maxOf(0L, (endMs - startMs) / 1000)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        return if (h > 0) "${h}h ${if (m < 10) "0" else ""}${m}m" else "${m}m"
    }

    /** "Parked 2h 05min" between two sessions. */
    fun gap(ms: Long): String {
        val min = ms / 60_000
        val h = min / 60
        return com.geely.drivemem.core.model.tx("Parked ", "Đỗ ") + if (h > 0) String.format(Locale.US, "%dh %02dmin", h, min % 60) else "${min % 60}min"
    }

    fun summary(sessions: List<DaySession>): String {
        val trips = sessions.count { it is DaySession.Drive }
        val charges = sessions.count { it is DaySession.Charge }
        return com.geely.drivemem.core.model.tx(
            "$trips ${if (trips == 1) "trip" else "trips"} · $charges ${if (charges == 1) "charge" else "charges"}",
            "$trips chuyến · $charges lần sạc",
        )
    }

    fun soc(start: Int, end: Int): String = when {
        start >= 0 && end >= 0 -> "$start% → $end%"
        start >= 0 -> "$start%"
        else -> "—"
    }

    fun barValue(km: Double): String = when {
        km <= 0 -> ""
        km >= 10 -> String.format(Locale.US, "%.0f km", km)
        else -> String.format(Locale.US, "%.1f km", km)
    }

    /** Week bars show the week number of the year. */
    fun weekLabel(firstDay: String): String = runCatching {
        Calendar.getInstance().apply { time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(firstDay)!! }
            .get(Calendar.WEEK_OF_YEAR).toString()
    }.getOrDefault(firstDay)

    fun monthLabel(firstDay: String): String = runCatching {
        SimpleDateFormat(com.geely.drivemem.core.model.tx("MMM", "'T'M"), Locale.US).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(firstDay)!!)
    }.getOrDefault(firstDay)

    fun capitalized(s: String) = s.replaceFirstChar { it.uppercase() }

    /** Older days keep only their daily_stat totals. */
    fun noDetails(date: String, nowMs: Long): String {
        val ms = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!.time }.getOrDefault(-1L)
        return if (ms in 1 until nowMs - 90 * 86_400_000L) com.geely.drivemem.core.model.tx("Details unavailable — older than 90 days", "Không còn chi tiết, quá 90 ngày") else com.geely.drivemem.core.model.tx("No session details for this day.", "Không có chi tiết phiên cho ngày này.")
    }
}
