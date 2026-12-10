package com.geely.drivemem.feature.charging

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.charging.ChargeCurve
import com.geely.drivemem.core.model.charging.ChargingOverview
import com.geely.drivemem.core.model.charging.ChargingProgress
import com.geely.drivemem.core.model.charging.CurvePoint
import com.geely.drivemem.core.model.energy.EnergySource
import com.geely.drivemem.core.model.stats.DayEnergyBalance
import com.geely.drivemem.core.testing.testCharge
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Record: ./gradlew :feature:charging:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], qualifiers = "w1650dp-h1036dp-land-mdpi")
class ChargingScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val sessions = listOf(
        testCharge(5, ac = true).copy(socStart = 42, socEnd = 100, kwh = 23.1, cost = 127_050.0),
        testCharge(4, ac = false).copy(socStart = 18, socEnd = 80, kwh = 24.6, cost = null),
        testCharge(3, ac = true).copy(socStart = 55, socEnd = 90, kwh = 13.9, cost = 76_450.0),
        testCharge(2, ac = true).copy(socStart = 30, socEnd = 75, kwh = 17.8, cost = 97_900.0),
    )
    private val balance = (1..30).map { d ->
        DayEnergyBalance("2026-11-%02d".format(d), (d % 7) * 2.5, (d % 3) * 0.6, if (d % 4 == 0) 18.0 else 0.0, if (d == 17) 24.0 else 0.0, EnergySource.ESTIMATED)
    }
    private val overview = ChargingOverview(30, sessions, sessions.sumOf { it.kwh }, 301_400.0, 3, 812.0, balance)

    private fun shot(name: String, appearance: Appearance, state: ChargingUiState) {
        compose.setContent {
            DaTheme(appearance) {
                DaBackground {
                    Column {
                        ChargingBanner(ChargingProgress(63, 12.4, 28.0), nowMs = 1_765_000_000_000L)
                        ChargingScreen(state, {})
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun dark() = shot("charging_dark", Appearance.Dark, ChargingUiState(overview = overview, selectedId = 4))

    @Test
    fun light() = shot("charging_light", Appearance.Light, ChargingUiState(overview = overview, selectedId = 5))

    @Test
    fun curve_dark() = shot(
        "charging_curve_dark",
        Appearance.Dark,
        ChargingUiState(
            overview = overview,
            dialog = ChargingDialog.Curve(
                sessions[0],
                ChargeCurve(
                    powerKw = (0..120).map { CurvePoint(it.toFloat(), if (it < 100) 6.6f else 6.6f - (it - 100) * 0.25f) },
                    outsideTempC = (0..120).map { CurvePoint(it.toFloat(), 29f - it * 0.02f) },
                    batteryTempC = emptyList(),
                    globalMinOutsideTempC = 18f,
                ),
            ),
        ),
    )

    @Test
    fun cost_dark() = shot(
        "charging_cost_dark",
        Appearance.Dark,
        ChargingUiState(overview = overview, dialog = ChargingDialog.Cost(sessions[1], 3_858)),
    )
}
