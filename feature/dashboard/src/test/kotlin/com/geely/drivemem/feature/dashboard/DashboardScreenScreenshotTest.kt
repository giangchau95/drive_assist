package com.geely.drivemem.feature.dashboard

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.dashboard.DashboardSummary
import com.geely.drivemem.core.model.dashboard.LiveCar
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.weather.CurrentWeather
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import com.geely.drivemem.core.model.weather.WeatherSnapshot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

/** Record: ./gradlew :feature:dashboard:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], qualifiers = "w1650dp-h1036dp-land-mdpi")
class DashboardScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 11, 15, 20, 0) }.timeInMillis

    private val summary = DashboardSummary(
        today = DayOverview(
            "2026-12-11", "Friday, December 11", distanceKm = 42.6, drivingMinutes = 71.0, efficiencyKwh100km = 13.4,
            sessions = listOf(
                DaySession.Drive(1, 0, 0, 20.0, 80, 74, 4.0, 2.0, 0.2, 2.9, 2.7, 13.0, com.geely.drivemem.core.model.energy.EnergySource.MEASURED),
                DaySession.Drive(2, 0, 0, 22.6, 74, 67, 4.0, 2.0, 0.2, 3.3, 3.1, 13.8, com.geely.drivemem.core.model.energy.EnergySource.MEASURED),
            ),
        ),
        month = DayOverview("2026-12", "December 2026", distanceKm = 512.0, efficiencyKwh100km = 12.9, chargeKwh = 71.4, chargeCost = 392_700.0),
        lastCharge = ChargeSummary(7, now - 86_400_000L, now - 80_000_000L, 31, 100, 27.3, 6600.0, 400.0, 100, 12000.0, 150_150.0, false),
        fullCharge = FullChargeStatus(now - 3 * 86_400_000L, 3, 30, false),
        recentDays = (28..41).map { i ->
            val d = if (i <= 30) "2026-11-%02d".format(i) else "2026-12-%02d".format(i - 30)
            com.geely.drivemem.core.model.stats.DayItem(d, d.substring(8).trimStart('0') + "/" + d.substring(5, 7).trimStart('0'), listOf(32.0, 0.0, 18.5, 61.0, 33.0, 12.0, 0.0, 88.0, 40.0, 25.0, 7.5, 54.0, 31.0, 42.6)[i - 28])
        },
    )

    private val weather = WeatherSnapshot(
        current = CurrentWeather(WeatherCondition.PartlyCloudy, 31.0, 9.0, true, now),
        days = (28..41).associate { i ->
            val d = if (i <= 30) "2026-11-%02d".format(i) else "2026-12-%02d".format(i - 30)
            val c = listOf(WeatherCondition.Clear, WeatherCondition.PartlyCloudy, WeatherCondition.Rain, WeatherCondition.Cloudy, WeatherCondition.Thunderstorm)[i % 5]
            d to DayWeather(d, c, 32.0, 25.0, 6.4, 14.0)
        },
        source = "gps",
        timeZone = com.geely.drivemem.core.model.weather.WeatherTimeZone(
            mode = com.geely.drivemem.core.model.weather.WeatherTimeZoneMode.HeadUnit,
            manualId = null,
            headUnitId = "Asia/Ho_Chi_Minh",
            locationId = "Asia/Ho_Chi_Minh",
            effectiveId = "Asia/Ho_Chi_Minh",
            headUnitMismatch = false,
            daysDifferFromStats = false,
        ),
    )

    private val wrongZone = weather.copy(
        timeZone = weather.timeZone!!.copy(
            mode = com.geely.drivemem.core.model.weather.WeatherTimeZoneMode.Manual,
            manualId = "Asia/Bangkok",
            headUnitId = "UTC",
            effectiveId = "Asia/Bangkok",
            headUnitMismatch = true,
            daysDifferFromStats = true,
        ),
    )

    private val live = LiveCar(72, 288.0, 0.0, "P", 12_345.0, 29.5, charging = false, plugged = true, acOn = true)

    private fun shot(name: String, appearance: Appearance, live: LiveCar, state: DashboardUiState) {
        compose.setContent { DaTheme(appearance) { DaBackground { DashboardScreen(state, live, {}, nowMs = now) } } }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun dark() = shot("dashboard_dark", Appearance.Dark, live, DashboardUiState(summary, weather, "2026-12-11"))

    @Test
    fun light() = shot("dashboard_light", Appearance.Light, live.copy(gear = "D", speedKmh = 54.0, plugged = false), DashboardUiState(summary, weather, "2026-12-11"))

    @Test
    fun timeZoneDialog() = shot(
        "dashboard_timezone_dark",
        Appearance.Dark,
        live,
        DashboardUiState(summary, wrongZone, "2026-12-11", timeZoneDialog = true),
    )

    @Test
    fun empty() = shot("dashboard_empty_dark", Appearance.Dark, LiveCar(), DashboardUiState())
}
