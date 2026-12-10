package com.geely.drivemem.core.model.energy

import org.junit.Assert.assertEquals
import org.junit.Test

class ChargeReplayTest {
    private fun rows(n: Int, fullFrom: Int) = (0 until n).map { i ->
        ChargeSample(tsMs = 1_000_000L + i * 60_000L, chargeA = 10f, chargeV = 400f, batteryPct = if (i < fullFrom) 95 else 100)
    }

    @Test
    fun `integrates amps times volts between samples`() {
        val r = ChargeReplay.replay(rows(31, fullFrom = 99), 0.0, 0, Double.NaN, -1)
        assertEquals(2000.0, r.wh, 1e-6) // 4 kW for 30 min
        assertEquals(30, r.samples)
        assertEquals(400.0, r.maxChargeV, 1e-9)
        assertEquals(95, r.socEnd)
    }

    @Test
    fun `stops counting 10 min after 100 percent`() {
        val samples = rows(31, fullFrom = 5) // full at t=5 min, tail starts after t=15 min
        assertEquals(15 * 4000.0 / 60, ChargeReplay.replay(samples, 0.0, 0, Double.NaN, -1).wh, 1e-6)
        assertEquals(15 * 4000.0 / 60, ChargeReplay.frozenFullTailWh(samples), 1e-6)
    }

    @Test
    fun `keeps the larger of stored and replayed`() {
        val r = ChargeReplay.replay(rows(3, fullFrom = 99), 5_000.0, 50, Double.NaN, 40)
        assertEquals(5_000.0, r.wh, 1e-9)
        assertEquals(50, r.samples)
    }

    @Test
    fun `energy source resolution`() {
        assertEquals(EnergySource.NO_DATA, EnergySource.resolve(0, 0))
        assertEquals(EnergySource.MEASURED, EnergySource.resolve(3, 0))
        assertEquals(EnergySource.ESTIMATED, EnergySource.resolve(0, 3))
        assertEquals(EnergySource.MIXED, EnergySource.resolve(1, 1))
        assertEquals(EnergySource.MIXED, EnergySource.combine(listOf(EnergySource.MEASURED, EnergySource.ESTIMATED)))
    }
}
