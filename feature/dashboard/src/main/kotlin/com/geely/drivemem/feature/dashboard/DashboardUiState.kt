package com.geely.drivemem.feature.dashboard

import com.geely.drivemem.core.model.dashboard.DashboardSummary
import com.geely.drivemem.core.model.AppLanguage
import com.geely.drivemem.core.model.dashboard.LiveCar
import com.geely.drivemem.core.model.home.HomeCard
import com.geely.drivemem.core.model.home.HomeLayout
import com.geely.drivemem.core.model.home.LauncherApp
import com.geely.drivemem.core.model.weather.WeatherSnapshot
import com.geely.drivemem.core.model.weather.WeatherTimeZoneMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DashboardUiState(
    val summary: DashboardSummary? = null,
    val weather: WeatherSnapshot = WeatherSnapshot(null, emptyMap(), null),
    val today: String = "",
    val timeZoneDialog: Boolean = false,
    val weatherPanel: Boolean = false,
    val weatherRefreshing: Boolean = false,
    val pinnedApps: List<LauncherApp> = emptyList(),
    /** Apps to pick from, loaded when the picker opens; null while closed. */
    val appPicker: List<LauncherApp>? = null,
    /** The picker opened as the "All apps" drawer: a tap opens the app instead of pinning it. */
    val appPickerLaunches: Boolean = false,
    /** Order of the movable cards. */
    val layout: HomeLayout = HomeLayout(),
    /** Arrange mode: cards show move handles instead of their own controls. */
    val arranging: Boolean = false,
    /** Trip meter shown on the Trip card. */
    val tripSelected: com.geely.drivemem.core.model.home.TripMeterId = com.geely.drivemem.core.model.home.TripMeterId.A,
    val tripMeters: Map<com.geely.drivemem.core.model.home.TripMeterId, com.geely.drivemem.core.model.home.TripMeter> = emptyMap(),
    val tripStats: Map<com.geely.drivemem.core.model.home.TripMeterId, com.geely.drivemem.core.model.home.TripMeterStats> = emptyMap(),
)

sealed interface DashboardAction {
    data object Resume : DashboardAction
    data object OpenInspector : DashboardAction
    data object OpenTimeZone : DashboardAction
    data object CloseTimeZone : DashboardAction
    data object OpenWeather : DashboardAction
    data object CloseWeather : DashboardAction
    data object RefreshWeather : DashboardAction
    data class SetVolume(val level: Int) : DashboardAction
    data class StepVolume(val delta: Int) : DashboardAction
    data class LaunchApp(val packageName: String) : DashboardAction
    data object OpenAppPicker : DashboardAction
    data object OpenAllApps : DashboardAction
    data object CloseAppPicker : DashboardAction
    data class TogglePin(val packageName: String) : DashboardAction
    data class SetTimeZone(val mode: WeatherTimeZoneMode, val manualId: String? = null) : DashboardAction

    data object ToggleArrange : DashboardAction
    data class MoveCard(val card: HomeCard, val delta: Int) : DashboardAction
    data object ResetLayout : DashboardAction

    data class SelectTrip(val id: com.geely.drivemem.core.model.home.TripMeterId) : DashboardAction
    data class ResetTrip(val id: com.geely.drivemem.core.model.home.TripMeterId) : DashboardAction

    /** Opens Android's Date & time settings (handled by the route). */
    data object OpenSystemDateSettings : DashboardAction
}

internal object DashboardText {
    /** "95,2%" (VI) / "95.2%" (EN): one decimal when the car gives one, else the whole percent. */
    fun socPercent(exact: Double?, rounded: Int?, lang: com.geely.drivemem.core.model.AppLanguage): String {
        val v = exact ?: rounded?.toDouble() ?: return "—"
        val s = String.format(Locale.US, "%.1f", v)
        return (if (lang == com.geely.drivemem.core.model.AppLanguage.Vietnamese) s.replace('.', ',') else s) + "%"
    }
    fun km(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.1f", v)
    fun whole(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.0f", v)
    fun efficiency(v: Double): String = if (v > 0) String.format(Locale.US, "%.1f", v) else "—"
    fun duration(minutes: Double): String {
        val m = Math.round(minutes)
        return String.format(Locale.US, "%dh %02dm", m / 60, m % 60)
    }
    fun vnd(v: Double): String = String.format(Locale.US, "%,.0f đ", v)
    /** "14:05 · 35m", with the date in front when not today; "14:05 · driving" while in progress. */
    fun tripWhen(startMs: Long, endMs: Long, lang: AppLanguage, nowMs: Long = System.currentTimeMillis()): String {
        val start = Date(startMs)
        val sameDay = SimpleDateFormat("yyyyMMdd", Locale.US).let { it.format(start) == it.format(Date(nowMs)) }
        val time = SimpleDateFormat("HH:mm", Locale.US).format(start)
        val head = if (sameDay) time else SimpleDateFormat("d/M", Locale.US).format(start) + " " + time
        val tail = if (endMs <= 0) (if (lang == AppLanguage.Vietnamese) "đang đi" else "driving") else {
            val m = Math.round((endMs - startMs) / 60_000.0)
            if (m >= 60) String.format(Locale.US, "%dh %02dm", m / 60, m % 60) else "${m}m"
        }
        return "$head · $tail"
    }

    fun temp(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.0f°", v)
    fun dateTime(ms: Long, lang: AppLanguage = AppLanguage.English): String =
        if (lang == AppLanguage.Vietnamese) SimpleDateFormat("HH:mm, d/M", Locale.US).format(Date(ms))
        else SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(ms))

    /** "Friday, 11 December" / "Thứ Sáu, 11 tháng 12". */
    fun headerDate(ms: Long, lang: AppLanguage = AppLanguage.English): String {
        if (lang != AppLanguage.Vietnamese) return SimpleDateFormat("EEEE, d MMMM", Locale.US).format(Date(ms))
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = ms }
        val dow = VI_WEEKDAYS[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]
        return "$dow, ${cal.get(java.util.Calendar.DAY_OF_MONTH)} tháng ${cal.get(java.util.Calendar.MONTH) + 1}"
    }

    /** Sunday first, as Calendar.DAY_OF_WEEK counts. */
    val VI_WEEKDAYS = listOf("Chủ nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")
    val VI_WEEKDAYS_SHORT = listOf("CN", "T2", "T3", "T4", "T5", "T6", "T7")

    fun gearName(g: String?, lang: AppLanguage = AppLanguage.English): String {
        val vi = lang == AppLanguage.Vietnamese
        return when (g) {
            "P" -> if (vi) "Đỗ xe" else "Park"
            "R" -> if (vi) "Số lùi" else "Reverse"
            "N" -> if (vi) "Số mo" else "Neutral"
            "D" -> if (vi) "Số tiến" else "Drive"
            null -> if (vi) "Chưa có dữ liệu xe" else "No car data"
            else -> if (vi) "Số $g" else "Gear $g"
        }
    }

    fun chargeState(live: LiveCar, lang: AppLanguage = AppLanguage.English): String {
        val vi = lang == AppLanguage.Vietnamese
        return when {
            live.charging == true -> if (vi) "Đang sạc" else "Charging"
            live.plugged == true -> if (vi) "Đã cắm sạc" else "Plugged in"
            live.socPct == null -> if (vi) "Đang chờ xe" else "Waiting for the car"
            else -> if (vi) "Không sạc" else "Not charging"
        }
    }
}
