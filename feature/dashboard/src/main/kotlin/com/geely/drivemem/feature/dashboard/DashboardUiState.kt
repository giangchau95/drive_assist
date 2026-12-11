package com.geely.drivemem.feature.dashboard

import com.geely.drivemem.core.model.dashboard.DashboardSummary
import com.geely.drivemem.core.model.dashboard.LiveCar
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
    data object CloseAppPicker : DashboardAction
    data class TogglePin(val packageName: String) : DashboardAction
    data class SetTimeZone(val mode: WeatherTimeZoneMode, val manualId: String? = null) : DashboardAction

    /** Opens Android's Date & time settings (handled by the route). */
    data object OpenSystemDateSettings : DashboardAction
}

internal object DashboardText {
    fun km(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.1f", v)
    fun whole(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.0f", v)
    fun efficiency(v: Double): String = if (v > 0) String.format(Locale.US, "%.1f", v) else "—"
    fun duration(minutes: Double): String {
        val m = Math.round(minutes)
        return String.format(Locale.US, "%dh %02dm", m / 60, m % 60)
    }
    fun vnd(v: Double): String = String.format(Locale.US, "%,.0f đ", v)
    fun temp(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.0f°", v)
    fun dateTime(ms: Long): String = SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(ms))
    fun headerDate(ms: Long): String = SimpleDateFormat("EEEE, d MMMM", Locale.US).format(Date(ms))

    fun gearName(g: String?): String = when (g) {
        "P" -> "Park"
        "R" -> "Reverse"
        "N" -> "Neutral"
        "D" -> "Drive"
        null -> "No car data"
        else -> "Gear $g"
    }

    fun chargeState(live: LiveCar): String = when {
        live.charging == true -> "Charging"
        live.plugged == true -> "Plugged in"
        live.socPct == null -> "Waiting for the car"
        else -> "Not charging"
    }
}
