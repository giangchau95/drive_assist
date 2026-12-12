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
        val l = HomeLayout().move(HomeCard.LastTrip, -2)
        assertEquals(listOf(HomeCard.LastTrip, HomeCard.Today, HomeCard.Month, HomeCard.FullCharge), l.stats)
        assertEquals(HomeLayout.DEFAULT_TOP, l.top)
        assertEquals(l.stats, HomeLayout().move(HomeCard.LastTrip, -9).stats)
        assertEquals(
            listOf(HomeCard.Volume, HomeCard.Weather, HomeCard.DriveBattery, HomeCard.Status),
            HomeLayout.parseRow("volume,bogus,weather,today", HomeLayout.DEFAULT_TOP),
        )
        // 1.8.10 layout: the new doors card lands after Drive & Battery.
        assertEquals(
            listOf(HomeCard.Weather, HomeCard.DriveBattery, HomeCard.Status, HomeCard.Volume),
            HomeLayout.parseRow("weather,drive,volume", HomeLayout.DEFAULT_TOP),
        )
    }

    @Test
    fun `tyre bar`() {
        assertEquals(2.5, TireReading(Wheel.FrontLeft, 250.0).bar!!, 1e-9)
    }
}
