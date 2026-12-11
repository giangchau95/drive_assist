package com.geely.drivemem.feature.dashboard

import com.geely.drivemem.core.model.weather.WeatherSnapshot
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestDashboardRepository
import com.geely.drivemem.core.testing.TestWeatherRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
        val vm = DashboardViewModel(repo, weather)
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
        val vm = DashboardViewModel(repo, weather)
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
}
