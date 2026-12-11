package com.geely.drivemem.feature.inspector

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestVhalInspectorRepository
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Record: ./gradlew :feature:inspector:recordRoborazziDebug */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], qualifiers = "w1650dp-h1036dp-land-mdpi")
class InspectorTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestVhalInspectorRepository()

    @Test
    fun `scans once, filters and searches, exports`() = runTest(main.testDispatcher) {
        val vm = InspectorViewModel(repo)
        runCurrent()
        assertEquals(1, repo.scans)
        assertEquals(4, vm.uiState.value.visible.size) // readable by default
        vm.onAction(InspectorAction.Filter(InspectorFilter.All))
        assertEquals(5, vm.uiState.value.visible.size)
        vm.onAction(InspectorAction.Filter(InspectorFilter.Vendor))
        assertEquals(3, vm.uiState.value.visible.size)
        vm.onAction(InspectorAction.Filter(InspectorFilter.All))
        vm.onAction(InspectorAction.Query("gear"))
        assertEquals(listOf("CURRENT_GEAR"), vm.uiState.value.visible.map { it.name })
        vm.onAction(InspectorAction.Query("0x2160"))
        assertEquals(1, vm.uiState.value.visible.size)
        vm.onAction(InspectorAction.Export)
        runCurrent()
        assertEquals(1, repo.exports.size)
        assertTrue(vm.uiState.value.notice!!.startsWith("Saved: "))
        assertTrue(vm.uiState.value.summary.contains("5 properties, 4 readable"))
    }

    @Test
    fun screenshot() {
        val state = InspectorUiState(report = repo.report, filter = InspectorFilter.All)
        compose.setContent { DaTheme(Appearance.Dark) { DaBackground { InspectorScreen(state, {}) } } }
        compose.onRoot().captureRoboImage("src/test/screenshots/inspector_dark.png")
    }
}
