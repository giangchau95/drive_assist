package com.geely.drivemem.feature.charging

import com.geely.drivemem.core.model.VehicleState
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestChargingRepository
import com.geely.drivemem.core.testing.testCharge
import com.geely.drivemem.core.vehicle.FakeVehicleStateRepository
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ChargingViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestChargingRepository()
    private val vehicle = FakeVehicleStateRepository(VehicleState(parked = true, chargeActive = false))

    @Test
    fun `loads 30 days and selects the newest session`() = runTest(main.testDispatcher) {
        val vm = ChargingViewModel(repo, vehicle)
        runCurrent()
        assertEquals(listOf(30), repo.overviewCalls)
        assertEquals(2L, vm.uiState.value.selectedId)
        vm.onAction(ChargingAction.SelectPeriod(365))
        runCurrent()
        assertEquals(365, vm.uiState.value.overview!!.periodDays)
    }

    @Test
    fun `cost entry only while parked`() = runTest(main.testDispatcher) {
        val vm = ChargingViewModel(repo, vehicle)
        runCurrent()
        vehicle.set(VehicleState(parked = false, chargeActive = false))
        vm.onAction(ChargingAction.EditCost(repo.sessions[1]))
        runCurrent()
        assertNull(vm.uiState.value.dialog)
        assertEquals(ChargingViewModel.PARKED_ONLY, vm.uiState.value.notice)

        vehicle.set(VehicleState(parked = true, chargeActive = false))
        repo.lastDc = 3_858
        vm.onAction(ChargingAction.EditCost(repo.sessions[1]))
        runCurrent()
        assertEquals(ChargingDialog.Cost(repo.sessions[1], 3_858), vm.uiState.value.dialog)
    }

    @Test
    fun `saving a cost closes the dialog and reloads`() = runTest(main.testDispatcher) {
        val vm = ChargingViewModel(repo, vehicle)
        runCurrent()
        vm.onAction(ChargingAction.EditCost(repo.sessions[1]))
        runCurrent()
        vm.onAction(ChargingAction.RememberDcPrice(4_000))
        vm.onAction(ChargingAction.SaveCost(2, 80_000))
        runCurrent()
        assertNull(vm.uiState.value.dialog)
        assertEquals(4_000L, repo.lastDc)
        assertEquals(80_000.0, repo.costs[2]!!, 0.0)
        assertEquals(80_000.0, vm.uiState.value.overview!!.totalCost, 0.0)
        assertTrue(repo.overviewCalls.size >= 2)
    }

    @Test
    fun `curve dialog loads its data`() = runTest(main.testDispatcher) {
        val vm = ChargingViewModel(repo, vehicle)
        runCurrent()
        vm.onAction(ChargingAction.ShowCurve(repo.sessions[0]))
        assertNull((vm.uiState.value.dialog as ChargingDialog.Curve).curve)
        runCurrent()
        assertTrue((vm.uiState.value.dialog as ChargingDialog.Curve).curve != null)
    }

    @Test
    fun `labels`() {
        assertEquals("1:00", ChargeLabels.duration(testCharge(1, ac = true)))
        assertEquals(150_000L, ChargeLabels.valueFromText("150,000 đ"))
        assertEquals("1,234,567", ChargeLabels.groupDigits(1_234_567))
        assertEquals("4,000 ₫/kWh", ChargeLabels.costPerKwh(testCharge(1, ac = true, cost = 80_000.0)))
        val (l1, l2) = ChargingBannerText.of(com.geely.drivemem.core.model.charging.ChargingProgress(60, 12.34, 40.0), 0)
        assertEquals("Charging  60%  ·  +12.3 kWh", l1)
        assertTrue(l2, l2.startsWith("To 80%: ~30 min") && l2.contains("To 100%: ~1 h 0 min"))
    }
}
