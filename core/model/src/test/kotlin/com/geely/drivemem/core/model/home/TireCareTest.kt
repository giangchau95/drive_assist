package com.geely.drivemem.core.model.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TireCareTest {
    private val day = 86_400_000L

    @Test
    fun `service status by km and time`() {
        val now = 1_765_400_000_000L
        val s = TireCareSettings(serviceIntervalKm = 10_000, serviceIntervalMonths = 12, lastServiceOdoKm = 10_000.0, lastServiceMs = now - 30 * day)
        val ok = ServiceStatus.of(s, 12_000.0, now)
        assertEquals(8_000.0, ok.kmLeft!!, 0.01)
        assertEquals(ServiceStatus.Level.Ok, ok.level)
        assertEquals(ServiceStatus.Level.Soon, ServiceStatus.of(s, 19_600.0, now).level)
        assertEquals(ServiceStatus.Level.Due, ServiceStatus.of(s, 20_100.0, now).level)
        assertEquals(ServiceStatus.Level.Due, ServiceStatus.of(s, 12_000.0, now + 400 * day).level)
    }

    @Test
    fun `not set without a last service`() {
        val st = ServiceStatus.of(TireCareSettings(), 5_000.0, 0L)
        assertNull(st.kmLeft)
        assertEquals(ServiceStatus.Level.NotSet, st.level)
    }

    @Test
    fun `layout moves within its row and parses stored keys`() {
        val l = HomeLayout().move(HomeCard.TripMeter, -2)
        assertEquals(listOf(HomeCard.TripMeter, HomeCard.Today, HomeCard.Month, HomeCard.FullCharge), l.stats)
        assertEquals(HomeLayout.DEFAULT_TOP, l.top)
        assertEquals(l.stats, HomeLayout().move(HomeCard.TripMeter, -9).stats)
        // Stored 1.8.11 stats row: Last trip gives way to the Trip A/B card.
        assertEquals(
            listOf(HomeCard.Today, HomeCard.Month, HomeCard.TripMeter, HomeCard.FullCharge),
            HomeLayout.parseRow("today,month,trip,full", HomeLayout.DEFAULT_STATS),
        )
        assertEquals(
            listOf(HomeCard.Volume, HomeCard.DriveBattery),
            HomeLayout.parseRow("volume,bogus,status,weather,drive", HomeLayout.DEFAULT_TOP),
        )
        // 1.8.11 layout: weather and doors leave the top row, volume stays.
        assertEquals(listOf(HomeCard.DriveBattery, HomeCard.Volume), HomeLayout.parseRow("weather,drive,status,volume", HomeLayout.DEFAULT_TOP))
    }

    @Test
    fun `tyre bar`() {
        assertEquals(2.5, TireReading(Wheel.FrontLeft, 250.0).bar!!, 1e-9)
    }
}
