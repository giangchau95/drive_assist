package com.geely.drivemem.feature.daily

import com.geely.drivemem.core.model.VehicleState
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.stats.Granularity
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestChargingRepository
import com.geely.drivemem.core.testing.TestDailyRepository
import com.geely.drivemem.core.vehicle.FakeVehicleStateRepository
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DailyViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestDailyRepository()
    private val charging = TestChargingRepository()
    private val vehicle = FakeVehicleStateRepository(VehicleState(parked = true, chargeActive = false))

    private val weather = com.geely.drivemem.core.testing.TestWeatherRepository()

    private fun vm() = DailyViewModel(repo, charging, vehicle, weather)

    @Test
    fun `opens on today with 14 bars`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        val s = vm.uiState.value
        assertEquals(14, s.barKm.size)
        assertEquals(13, s.selected)
        assertEquals("Monday, 2026-12-14", s.navLabel)
        assertTrue(s.canPrev)
        assertFalse(s.canNext)
        assertEquals(listOf("2026-12-14"), repo.hourlyCalls.last())
    }

    @Test
    fun `previous and bar taps move the day`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        vm.onAction(DailyAction.Prev)
        runCurrent()
        assertEquals(12, vm.uiState.value.selected)
        assertEquals(13.0, vm.uiState.value.overview!!.distanceKm, 0.0)
        vm.onAction(DailyAction.SelectBar(0))
        runCurrent()
        assertEquals("2026-12-01", vm.uiState.value.overview!!.date)
        assertFalse(vm.uiState.value.canPrev)
    }

    @Test
    fun `week and month windows`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        vm.onAction(DailyAction.SetGranularity(Granularity.WEEK))
        runCurrent()
        assertEquals(8, vm.uiState.value.barKm.size)
        assertEquals("Week 7", vm.uiState.value.navLabel)
        assertNotNull(vm.uiState.value.periodDays)
        vm.onAction(DailyAction.SetGranularity(Granularity.MONTH))
        runCurrent()
        assertEquals(12, vm.uiState.value.barKm.size)
        assertEquals("Dec", vm.uiState.value.barLabels.last())
        vm.onAction(DailyAction.SetGranularity(Granularity.DAY))
        runCurrent()
        assertEquals(14, vm.uiState.value.barKm.size)
        assertNull(vm.uiState.value.periodDays)
    }

    @Test
    fun `a live tick updates today's bar`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        repo.dayKm["2026-12-14"] = 42.0
        repo.updates.tryEmit(Unit)
        runCurrent()
        assertEquals(42.0, vm.uiState.value.barKm.last(), 0.0)
        assertEquals(42.0, vm.uiState.value.overview!!.distanceKm, 0.0)
    }

    @Test
    fun `cost dialog for a finished charge, only in park`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        val charge = DaySession.Charge(7, 1_000, 2_000, 20, 80, 24.0, 7.0, false, null)
        vm.onAction(DailyAction.EditChargeCost(charge.copy(endMs = 0)))
        runCurrent()
        assertNull(vm.uiState.value.costDialog)
        vehicle.set(VehicleState(parked = false, chargeActive = false))
        vm.onAction(DailyAction.EditChargeCost(charge))
        runCurrent()
        assertNull(vm.uiState.value.costDialog)
        assertEquals("Cost can only be entered while parked.", vm.uiState.value.notice)
        vehicle.set(VehicleState(parked = true, chargeActive = false))
        vm.onAction(DailyAction.EditChargeCost(charge))
        runCurrent()
        assertEquals(7L, vm.uiState.value.costDialog!!.session.id)
        vm.onAction(DailyAction.SaveCost(130_000))
        assertEquals(130_000.0, charging.costs[7]!!, 0.0)
        assertNull(vm.uiState.value.costDialog)
    }

    @Test
    fun `texts`() {
        assertEquals("1h 05m", DailyText.duration(0, 65 * 60_000L))
        assertEquals("12m", DailyText.duration(0, 12 * 60_000L))
        assertEquals("Parked 2h 05min", DailyText.gap(125 * 60_000L))
        assertEquals("Parked 7min", DailyText.gap(7 * 60_000L))
        assertEquals("8.5 km", DailyText.barValue(8.5))
        assertEquals("42 km", DailyText.barValue(42.0))
        assertEquals("", DailyText.barValue(0.0))
    }
}
