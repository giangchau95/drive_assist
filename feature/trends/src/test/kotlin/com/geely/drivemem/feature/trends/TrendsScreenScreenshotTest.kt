package com.geely.drivemem.feature.trends

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.trends.MonthSummary
import com.geely.drivemem.core.model.trends.TrendPeriod
import com.geely.drivemem.core.model.trends.TrendSeries
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Trends tab content area (screen minus the rail). Record: ./gradlew :feature:trends:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], qualifiers = "w1650dp-h1036dp-land-mdpi")
class TrendsScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val months = TrendSeries(
        labels = listOf("7/26", "8/26", "9/26", "10/26", "11/26", "12/26"),
        distanceKm = listOf(640.0, 910.0, 780.0, 1020.0, 870.0, 310.0),
        cost = listOf(310_000.0, 455_000.0, 0.0, 520_000.0, 402_000.0, 150_000.0),
    )

    private fun shot(name: String, appearance: Appearance, state: TrendsUiState) {
        compose.setContent {
            DaTheme(appearance) {
                DaBackground { TrendsScreen(uiState = state, onAction = {}) }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun months_dark() = shot(
        "trends_months_dark",
        Appearance.Dark,
        TrendsUiState(
            period = TrendPeriod.MONTH,
            series = months,
            fullCharge = FullChargeStatus(lastFullMs = 1_764_000_000_000, daysSince = 34, intervalDays = 30, isDue = true),
            acPrice = 5500,
        ),
    )

    @Test
    fun days_light() = shot(
        "trends_days_light",
        Appearance.Light,
        TrendsUiState(
            period = TrendPeriod.DAY,
            series = TrendSeries(
                labels = (1..14).map { "$it/12" },
                distanceKm = listOf(32.0, 0.0, 54.0, 41.0, 12.0, 88.0, 25.0, 30.0, 0.0, 61.0, 45.0, 22.0, 39.0, 14.0),
                cost = List(14) { 0.0 },
            ),
            fullCharge = FullChargeStatus(lastFullMs = 0, daysSince = 3, intervalDays = 15, isDue = false),
            acPrice = 5500,
        ),
    )

    @Test
    fun summary_dark() {
        compose.setContent {
            DaTheme(Appearance.Dark) {
                DaBackground {
                    MonthSummaryDialog(
                        MonthSummary("2026-11", "November 2026", 870.0, 140.0, 402_000.0, 7, 1, 1020.0, 520_000.0, true),
                        onClose = {},
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/trends_summary_dark.png")
    }
}
