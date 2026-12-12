package com.geely.drivemem.core.data.home

import com.geely.drivemem.core.data.stats.StatsDates
import com.geely.drivemem.core.model.energy.EnergySource
import com.geely.drivemem.core.model.home.TripMeter
import com.geely.drivemem.core.model.home.TripMeterId
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import org.junit.Assert.assertEquals
import org.junit.Test

class TripMeterMathTest {
    private fun drive(start: Long, km: Double, kwh: Double) =
        DaySession.Drive(start, start, start + 30 * 60_000L, km, 80, 75, 0.0, 0.0, 0.0, kwh, kwh, 0.0, EnergySource.MEASURED)

    private fun charge(start: Long, kwh: Double, cost: Double?) =
        DaySession.Charge(start, start, start + 3_600_000L, 40, 80, kwh, 7.0, false, cost)

    @Test
    fun `counts only what started after the reset, whole later days, pruned days by totals`() {
        val reset = 1_000_000L
        val day1 = DayOverview("2026-12-10", "", sessions = listOf(drive(reset - 1, 50.0, 7.0), drive(reset + 1, 20.0, 3.0), charge(reset + 2, 10.0, 35_000.0)))
        val day2 = DayOverview("2026-12-11", "", distanceKm = 30.0, netKwh = 4.5, drivingMinutes = 40.0, chargeKwh = 5.0, chargeCost = 17_500.0, chargeCount = 1)
        val day3 = DayOverview("2026-12-12", "", sessions = listOf(drive(reset + 9_000_000, 10.0, 1.5)))
        val s = TripMeterMath.count(TripMeter(TripMeterId.A, reset, null), listOf(day1, day2, day3), liveOdoKm = null)
        assertEquals(60.0, s.distanceKm, 1e-9)
        assertEquals(9.0, s.energyKwh, 1e-9)
        assertEquals(15.0, s.chargedKwh, 1e-9)
        assertEquals(52_500.0, s.chargeCost, 1e-9)
        assertEquals(2, s.drives)
        assertEquals(2, s.charges)
        assertEquals(15.0, s.efficiencyKwh100km, 1e-9)
    }

    @Test
    fun `odometer wins for distance when both readings are known`() {
        val s = TripMeterMath.count(TripMeter(TripMeterId.B, 1L, 12_000.0), emptyList(), liveOdoKm = 12_123.4)
        assertEquals(123.4, s.distanceKm, 1e-9)
    }

    @Test
    fun `days between`() {
        assertEquals(listOf("2026-11-30", "2026-12-01", "2026-12-02"), StatsDates.daysBetween("2026-11-30", "2026-12-02"))
        assertEquals(listOf("2026-12-02"), StatsDates.daysBetween("2026-12-02", "2026-12-02"))
    }
}
