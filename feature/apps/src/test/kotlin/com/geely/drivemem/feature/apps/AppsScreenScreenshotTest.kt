package com.geely.drivemem.feature.apps

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.apps.InstalledApp
import com.geely.drivemem.core.model.apps.StoreStatus
import com.geely.drivemem.core.testing.testApp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Record: ./gradlew :feature:apps:recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], qualifiers = "w1650dp-h1036dp-land-mdpi")
class AppsScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val cards = listOf(
        AppCard(testApp("com.example.music").copy(name = "Music Player", description = "Offline music with folders and equalizer."), InstalledApp(10, "1.4"), null),
        AppCard(testApp("com.example.maps").copy(name = "Maps"), InstalledApp(20, "2.0"), null),
        AppCard(testApp("com.example.video").copy(name = "Video"), null, StoreStatus("download", "12 / 25 MB", 48)),
        AppCard(testApp("com.example.radio").copy(name = "Internet Radio"), null, StoreStatus("error", "Blocked: vehicle is not in Park.")),
        AppCard(testApp("com.example.notes", hasApk = false).copy(name = "Notes"), null, null),
        AppCard(testApp("com.example.cam").copy(name = "Dash Cam"), null, StoreStatus("install")),
    )

    private fun shot(name: String, appearance: Appearance, state: AppsUiState) {
        compose.setContent {
            DaTheme(appearance) {
                DaBackground { AppsScreen(state, {}, loadIcon = { null }) }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun dark() = shot("apps_dark", Appearance.Dark, AppsUiState(cards = cards))

    @Test
    fun light() = shot("apps_light", Appearance.Light, AppsUiState(cards = cards))

    @Test
    fun uninstallDialog() = shot("apps_uninstall", Appearance.Dark, AppsUiState(cards = cards, confirmUninstall = cards[1]))
}
