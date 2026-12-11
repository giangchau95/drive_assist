package com.geely.drivemem.core.data.stats

import android.content.ContentValues
import com.geely.drivemem.core.data.trends.PricingRepository
import com.geely.drivemem.core.engine.EngineHarness
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.engine.state.TripSession
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class StatsRepositoryTest {
    private lateinit var h: EngineHarness
    private lateinit var stats: StatsRepository
    private lateinit var pricing: PricingRepository

    @Before
    fun setUp() {
        h = EngineHarness()
        h.start()
        stats = StatsRepository(h.db, h.actor, h.trip, h.charge, h.clock, h.bus)
        pricing = PricingRepository(RuntimeEnvironment.getApplication(), h.db, h.charge)
    }

    @After
    fun tearDown() {
        RuntimeEnvironment.getApplication().getSharedPreferences("pricing_prefs", 0).edit().clear().commit()
        h.close()
    }

    private fun drive(minutes: Int, kmPerMinute: Float = 1f) {
        repeat(minutes) {
            h.car.set(PropIds.ODOMETER, h.car.readFloat(PropIds.ODOMETER, 0)!! + kmPerMinute, area = -1)
            h.thread.advanceBy(60_000)
        }
    }

    private fun today(): DayOverview = stats.dayOverview(stats.today())

    @Test
    fun `a drive in progress and then finished shows in today`() {
        h.shift(8)
        drive(minutes = 10)
        val live = stats.activeDrive()
        assertNotNull(live)
        assertTrue(live!!.inProgress)
        assertEquals(10.0, live.distanceKm, 1.5)
        assertTrue(today().sessions.single() is DaySession.Drive)

        h.shift(PropIds.GEAR_PARK)
        h.thread.advanceBy(TripSession.PARK_GRACE_PERIOD_MS)
        assertNull(stats.activeDrive())
        val day = today()
        assertEquals(10.0, day.distanceKm, 1.5)
        assertTrue(day.drivingMinutes >= 10.0)
        val drive = day.sessions.single() as DaySession.Drive
        assertFalse(drive.inProgress)
        assertEquals(10.0, drive.distanceKm, 1.5)
        assertEquals(50, drive.socStart)
    }

    @Test
    fun `a live AC charge counts today and is costed once it ends`() {
        h.plugIn(amps = 16f, volts = 220f)
        h.thread.advanceBy(30 * 60_000L)
        val live = today()
        assertEquals(1, live.chargeCount)
        val charge = live.sessions.single() as DaySession.Charge
        assertTrue(charge.inProgress)
        assertFalse(charge.isDcfc)
        assertTrue(charge.kwh > 1.0)
        assertEquals(0, pricing.runAutoCost(force = false)) // the open session is never costed

        h.unplug()
        h.thread.advanceBy(ChargeSession.CHARGE_GRACE_PERIOD_MS + 10_000)
        assertEquals(1, pricing.runAutoCost(force = false))
        assertEquals(0, pricing.runAutoCost(force = false))
        val done = today()
        val row = done.sessions.single() as DaySession.Charge
        assertEquals(Math.round(row.kwh * 5500).toDouble(), row.cost!!, 0.5)
        assertEquals(row.cost!!, done.chargeCost, 0.5)
    }

    @Test
    fun `DC sessions are never costed automatically`() {
        h.plugIn(amps = 100f, volts = 400f)
        h.thread.advanceBy(10 * 60_000L)
        assertTrue((today().sessions.single() as DaySession.Charge).isDcfc)
        h.unplug()
        h.thread.advanceBy(ChargeSession.CHARGE_GRACE_PERIOD_MS + 10_000)
        assertEquals(0, pricing.runAutoCost(force = true))
        assertNull((today().sessions.single() as DaySession.Charge).cost)
    }

    @Test
    fun `a finished day comes from daily_stat`() {
        h.db.db().insert(
            "daily_stat",
            null,
            ContentValues().apply {
                put("date", "2025-01-02")
                put("first_odo_km", 1000.0)
                put("last_odo_km", 1042.5)
                put("min_battery_pct", 30)
                put("max_battery_pct", 100)
                put("driving_minutes", 60.0)
                put("charge_count", 2)
                put("charge_kwh", 20.0)
                put("charge_cost", 110_000.0)
                put("energy_source", "ESTIMATED")
            },
        )
        val day = stats.dayOverview("2025-01-02")
        assertEquals(42.5, day.distanceKm, 0.001)
        assertEquals(100, day.maxBatteryPct)
        assertEquals(2, day.chargeCount)
        assertEquals(110_000.0, day.chargeCost, 0.001)
        assertEquals("Thursday, January 2", day.displayDate)
    }

    @Test
    fun `a day without data is empty`() {
        val day = stats.dayOverview("2020-05-05")
        assertEquals(0.0, day.distanceKm, 0.0)
        assertTrue(day.sessions.isEmpty())
    }

    @Test
    fun `weeks and months cover the requested count, today last`() {
        h.shift(8)
        drive(minutes = 5)
        val weeks = stats.recentWeeks(stats.today(), 8)
        assertEquals(8, weeks.size)
        assertTrue(weeks.last().days.any { it.date == stats.today() })
        assertEquals(5.0, weeks.last().totals.distanceKm, 1.5)
        val months = stats.recentMonths(stats.today(), 6)
        assertEquals(6, months.size)
        assertEquals(5.0, months.last().totals.distanceKm, 1.5)
    }

    @Test
    fun `helpers`() {
        assertEquals(0.5, StatsRepository.overlapFraction(0, 50, 0, 100), 1e-9)
        assertEquals(0.0, StatsRepository.overlapFraction(200, 300, 0, 100), 1e-9)
        assertEquals(0, StatsRepository.speedBand(10.0))
        assertEquals(3, StatsRepository.speedBand(130.0))
        val total = StatsRepository.aggregate(
            listOf(
                DayOverview("a", "a", distanceKm = 10.0, minBatteryPct = 40, chargeCost = 1.0, avgTempC = 20.0),
                DayOverview("b", "b", distanceKm = 5.0, minBatteryPct = 30, chargeCost = 2.0),
            ),
            "w",
        )
        assertEquals(15.0, total.distanceKm, 1e-9)
        assertEquals(30, total.minBatteryPct)
        assertEquals(3.0, total.chargeCost, 1e-9)
        assertEquals(20.0, total.avgTempC, 1e-9) // days with no temperature are skipped
    }
}
