package com.geely.drivemem.feature.dashboard

import com.geely.drivemem.core.model.weather.WeatherSnapshot
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestDashboardRepository
import com.geely.drivemem.core.testing.TestWeatherRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestDashboardRepository()
    private val weather = TestWeatherRepository()

    @Test
    fun `loads the summary and weather, reloads on updates and resume`() = runTest(main.testDispatcher) {
        val vm = DashboardViewModel(repo, weather, com.geely.drivemem.core.testing.TestVolumeRepository(), com.geely.drivemem.core.testing.TestShortcutsRepository(), com.geely.drivemem.core.testing.TestSupplyVoltageRepository(), com.geely.drivemem.core.testing.TestVehicleStatusRepository(), com.geely.drivemem.core.testing.TestHomeSettingsRepository())
        runCurrent()
        assertNotNull(vm.uiState.value.summary)
        assertEquals("2026-12-11", vm.uiState.value.today)
        assertEquals(1, repo.summaryCalls)
        assertEquals(1, weather.refreshCalls)

        repo.emitUpdate()
        runCurrent()
        assertEquals(2, repo.summaryCalls)

        vm.onAction(DashboardAction.Resume)
        runCurrent()
        assertEquals(3, repo.summaryCalls)
        assertEquals(2, weather.refreshCalls)

        val snap = WeatherSnapshot(null, emptyMap(), "gps")
        weather.set(snap)
        runCurrent()
        assertEquals(snap, vm.uiState.value.weather)
    }

    @Test
    fun `time zone dialog and choice`() = runTest(main.testDispatcher) {
        val vm = DashboardViewModel(repo, weather, com.geely.drivemem.core.testing.TestVolumeRepository(), com.geely.drivemem.core.testing.TestShortcutsRepository(), com.geely.drivemem.core.testing.TestSupplyVoltageRepository(), com.geely.drivemem.core.testing.TestVehicleStatusRepository(), com.geely.drivemem.core.testing.TestHomeSettingsRepository())
        runCurrent()
        vm.onAction(DashboardAction.OpenTimeZone)
        assertEquals(true, vm.uiState.value.timeZoneDialog)
        vm.onAction(DashboardAction.SetTimeZone(com.geely.drivemem.core.model.weather.WeatherTimeZoneMode.Manual, "Asia/Bangkok"))
        runCurrent()
        assertEquals(listOf(com.geely.drivemem.core.model.weather.WeatherTimeZoneMode.Manual to "Asia/Bangkok"), weather.zoneRequests)
        vm.onAction(DashboardAction.CloseTimeZone)
        assertEquals(false, vm.uiState.value.timeZoneDialog)
    }

    @Test
    fun `gear names`() {
        assertEquals("Park", DashboardText.gearName("P"))
        assertEquals("No car data", DashboardText.gearName(null))
    }

    @Test
    fun `volume steps and slider write the clamped level`() = runTest(main.testDispatcher) {
        val volume = com.geely.drivemem.core.testing.TestVolumeRepository()
        val vm = DashboardViewModel(repo, weather, volume, com.geely.drivemem.core.testing.TestShortcutsRepository(), com.geely.drivemem.core.testing.TestSupplyVoltageRepository(), com.geely.drivemem.core.testing.TestVehicleStatusRepository(), com.geely.drivemem.core.testing.TestHomeSettingsRepository())
        val job = backgroundScope.launch { vm.volume.collect {} }
        runCurrent()
        assertEquals(12, vm.volume.value.level)
        vm.onAction(DashboardAction.StepVolume(1))
        runCurrent()
        assertEquals(13, vm.volume.value.level)
        vm.onAction(DashboardAction.SetVolume(99))
        runCurrent()
        // Writes are spaced 80 ms apart; the shown level moves at once.
        assertEquals(30, vm.volume.value.level)
        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf(13, 30), volume.writes)
        // Repeating the level asked for writes nothing more.
        vm.onAction(DashboardAction.SetVolume(30))
        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf(13, 30), volume.writes)
        job.cancel()
    }

    @Test
    fun `pin, unpin and launch apps`() = runTest(main.testDispatcher) {
        val maps = com.geely.drivemem.core.model.home.LauncherApp("com.maps", "Maps")
        val music = com.geely.drivemem.core.model.home.LauncherApp("com.music", "Music")
        val shortcuts = com.geely.drivemem.core.testing.TestShortcutsRepository(listOf(maps, music))
        val vm = DashboardViewModel(repo, weather, com.geely.drivemem.core.testing.TestVolumeRepository(), shortcuts, com.geely.drivemem.core.testing.TestSupplyVoltageRepository(), com.geely.drivemem.core.testing.TestVehicleStatusRepository(), com.geely.drivemem.core.testing.TestHomeSettingsRepository())
        runCurrent()
        vm.onAction(DashboardAction.OpenAppPicker)
        runCurrent()
        assertEquals(listOf(maps, music), vm.uiState.value.appPicker)
        vm.onAction(DashboardAction.TogglePin("com.music"))
        vm.onAction(DashboardAction.TogglePin("com.maps"))
        runCurrent()
        assertEquals(listOf(music, maps), vm.uiState.value.pinnedApps)
        vm.onAction(DashboardAction.TogglePin("com.music"))
        runCurrent()
        assertEquals(listOf(maps), vm.uiState.value.pinnedApps)
        vm.onAction(DashboardAction.CloseAppPicker)
        vm.onAction(DashboardAction.LaunchApp("com.maps"))
        assertEquals(null, vm.uiState.value.appPicker)
        assertEquals(listOf("com.maps"), shortcuts.launched)
    }
}
