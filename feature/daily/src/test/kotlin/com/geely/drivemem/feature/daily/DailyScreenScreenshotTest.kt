package com.geely.drivemem.feature.daily

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.energy.EnergySource
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.stats.Granularity
import com.geely.drivemem.core.model.stats.HourlySpeed
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

/** Record: ./gradlew :feature:daily:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], qualifiers = "w1650dp-h1036dp-land-mdpi")
class DailyScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun at(h: Int, m: Int): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 10, h, m, 0)
    }.timeInMillis

    private val sessions = listOf(
        DaySession.Drive(1, at(7, 40), at(8, 25), 31.2, 82, 71, 48.0, 52.0, 0.4, 0.0, 4.4, 14.1, EnergySource.ESTIMATED),
        DaySession.Charge(3, at(12, 5), at(13, 50), 64, 100, 13.9, 7.9, false, 76_450.0),
        DaySession.Drive(2, at(17, 30), at(18, 12), 26.8, 100, 91, 20.0, 18.0, 0.0, 0.0, 3.6, 13.4, EnergySource.ESTIMATED),
    )
    private val hourly = HourlySpeed(
        List(24) { h ->
            when (h) {
                7 -> doubleArrayOf(4.0, 12.0, 6.0, 0.0)
                8 -> doubleArrayOf(3.0, 5.0, 1.0, 0.0)
                17 -> doubleArrayOf(5.0, 10.0, 2.0, 0.0)
                18 -> doubleArrayOf(3.0, 4.0, 2.8, 0.0)
                else -> DoubleArray(4)
            }
        },
        22.0,
    )
    private val state = DailyUiState(
        granularity = Granularity.DAY,
        barLabels = (27..30).map { "$it/11" } + (1..10).map { "$it/12" },
        barKm = listOf(42.0, 0.0, 18.5, 61.0, 33.0, 12.0, 0.0, 88.0, 40.0, 25.0, 7.5, 54.0, 31.0, 58.0),
        selected = 13,
        navLabel = "Thursday, December 10",
        overview = DayOverview(
            "2026-12-10", "thursday, December 10", distanceKm = 58.0, firstBatteryPct = 82, lastBatteryPct = 91,
            minBatteryPct = 64, drivingMinutes = 87.0, avgSpeedKmh = 40.0, avgTempC = 27.5, chargeCount = 1, chargeKwh = 13.9,
            netKwh = 8.0, regenKwh = 0.4, efficiencyKwh100km = 13.8, chargeCost = 76450.0,
            sessions = sessions,
        ),
        hourly = hourly,
        weather = mapOf(
            "2026-12-10" to com.geely.drivemem.core.model.weather.DayWeather(
                "2026-12-10", com.geely.drivemem.core.model.weather.WeatherCondition.Rain, 31.0, 24.0, 12.0, 18.0,
            ),
        ),
    )

    private fun shot(name: String, appearance: Appearance, s: DailyUiState) {
        compose.setContent { DaTheme(appearance) { DaBackground { DailyScreen(s, {}, nowMs = at(19, 0)) } } }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun day_dark() = shot("daily_day_dark", Appearance.Dark, state)

    /** A fresh install or a day without driving: the chart keeps its axis and labels. */
    @Test
    fun empty_dark() = shot(
        "daily_empty_dark",
        Appearance.Dark,
        DailyUiState(
            granularity = Granularity.DAY,
            barLabels = state.barLabels,
            barKm = state.barKm.map { 0.0 },
            selected = state.barKm.lastIndex,
            navLabel = "Friday, December 11",
            overview = DayOverview("2026-12-11", "Friday, December 11"),
            hourly = null,
        ),
    )

    @Test
    fun day_light() = shot("daily_day_light", Appearance.Light, state)

    @Test
    fun month_dark() = shot(
        "daily_month_dark",
        Appearance.Dark,
        state.copy(
            granularity = Granularity.MONTH,
            barLabels = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"),
            barKm = listOf(820.0, 760.0, 905.0, 870.0, 940.0, 1010.0, 980.0, 1100.0, 860.0, 920.0, 870.0, 310.0),
            selected = 11,
            navLabel = "December 2026",
            periodDays = listOf(state.overview!!, state.overview!!.copy(date = "2026-12-09", displayDate = "wednesday, December 9", sessions = emptyList(), distanceKm = 31.0)),
        ),
    )
}
