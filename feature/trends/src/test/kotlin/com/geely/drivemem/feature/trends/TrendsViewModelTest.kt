package com.geely.drivemem.feature.trends

import com.geely.drivemem.core.model.trends.MonthSummary
import com.geely.drivemem.core.model.trends.TrendPeriod
import com.geely.drivemem.core.model.trends.TrendSeries
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestTrendsRepository
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class TrendsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestTrendsRepository()

    @Test
    fun `opens on months and loads bars, full charge and price`() = runTest(main.testDispatcher) {
        val vm = TrendsViewModel(repo)
        runCurrent()
        val s = vm.uiState.value
        assertEquals(TrendPeriod.MONTH, s.period)
        assertEquals(listOf(10.0, 20.0), s.series!!.distanceKm)
        assertEquals(30, s.fullCharge!!.intervalDays)
        assertEquals(5500L, s.acPrice)
        assertEquals("20 km", s.chart!!.distanceHead)
        assertEquals("▲ 100% vs last month", s.chart!!.distanceSub)
    }

    @Test
    fun `switching period reloads`() = runTest(main.testDispatcher) {
        repo.seriesByPeriod = repo.seriesByPeriod + (TrendPeriod.DAY to TrendSeries(listOf("1/1"), listOf(7.0), listOf(0.0)))
        val vm = TrendsViewModel(repo)
        runCurrent()
        vm.onAction(TrendsAction.SelectPeriod(TrendPeriod.DAY))
        assertNull(vm.uiState.value.series)
        runCurrent()
        assertEquals(listOf(7.0), vm.uiState.value.series!!.distanceKm)
        assertEquals(listOf(TrendPeriod.MONTH, TrendPeriod.DAY), repo.seriesCalls)
    }

    @Test
    fun `goal toggles between 30 and 15 days`() = runTest(main.testDispatcher) {
        val vm = TrendsViewModel(repo)
        runCurrent()
        vm.onAction(TrendsAction.ToggleInterval)
        runCurrent()
        assertEquals(15, vm.uiState.value.fullCharge!!.intervalDays)
        vm.onAction(TrendsAction.ToggleInterval)
        runCurrent()
        assertEquals(30, vm.uiState.value.fullCharge!!.intervalDays)
    }

    @Test
    fun `AC price accepts only positive numbers`() = runTest(main.testDispatcher) {
        val vm = TrendsViewModel(repo)
        runCurrent()
        vm.onAction(TrendsAction.EditAcPrice)
        assertEquals(TrendsDialog.AcPrice, vm.uiState.value.dialog)
        vm.onAction(TrendsAction.AcPriceEntered("abc"))
        runCurrent()
        assertEquals(5500L, vm.uiState.value.acPrice)
        assertNull(vm.uiState.value.dialog)
        vm.onAction(TrendsAction.AcPriceEntered("3858"))
        runCurrent()
        assertEquals(3858L, vm.uiState.value.acPrice)
    }

    @Test
    fun `recalculate and last month summary`() = runTest(main.testDispatcher) {
        val vm = TrendsViewModel(repo)
        runCurrent()
        vm.onAction(TrendsAction.AskRecalc)
        vm.onAction(TrendsAction.ConfirmRecalc)
        runCurrent()
        assertEquals(1, repo.recalculated)
        assertEquals("Recalculated 4 AC sessions", vm.uiState.value.notice)

        vm.onAction(TrendsAction.ShowLastMonth)
        runCurrent()
        assertEquals("No data for last month yet", vm.uiState.value.notice)
        val summary = MonthSummary("2026-11", "November 2026", 800.0, 120.0, 400_000.0, 6, 1, 700.0, 0.0, true)
        repo.summary = summary
        vm.onAction(TrendsAction.ShowLastMonth)
        runCurrent()
        assertEquals(TrendsDialog.Summary(summary), vm.uiState.value.dialog)
    }
}
