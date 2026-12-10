package com.geely.drivemem.feature.update

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.UpdateInfo
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the Update tab at the EX2 head-unit size (1920x1080 px, mdpi assumed until the
 * real density is read off the car). Record with: ./gradlew :feature:update:recordRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], qualifiers = "w1784dp-h1036dp-land-mdpi")
class UpdateScreenScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val info = UpdateInfo(
        versionCode = 29_960_000,
        versionName = "1.8.0-29960000",
        apkUrl = "https://example.com/a.apk",
        changelog = "Drive Assist rebuilt with Jetpack Compose. Same data, same updates, new look.",
        helperVersionCode = 29_911_176,
        helperUrl = "https://example.com/h.apk",
    )
    private val installed = InstalledVersions(29_948_574, "1.7.5-29948574", 29_911_176)
    private val display = DisplayInfo(1920, 1080, 160, 1f)

    private fun shot(name: String, appearance: Appearance, state: UpdateUiState) {
        compose.setContent {
            DaTheme(appearance) {
                DaBackground {
                    UpdateScreen(uiState = state, onAction = {}, display = display)
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun available_dark() = shot("update_available_dark", Appearance.Dark,
        UpdateUiState(installed, UpdateStatus.Available(info), release = info))

    @Test
    fun available_light() = shot("update_available_light", Appearance.Light,
        UpdateUiState(installed, UpdateStatus.Available(info), release = info))

    @Test
    fun blocked_dark() = shot("update_blocked_dark", Appearance.Dark,
        UpdateUiState(
            installed,
            UpdateStatus.ActionFailed(
                com.geely.drivemem.core.model.OtaActionResult.Failed(com.geely.drivemem.core.model.OtaFailure.NotParked),
                retryInstall = true,
            ),
            release = info,
        ))
}
