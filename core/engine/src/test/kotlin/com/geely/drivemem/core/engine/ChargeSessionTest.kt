package com.geely.drivemem.core.engine

import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.car.Reading
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.model.ChargeSummary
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ChargeSessionTest {
    private lateinit var h: EngineHarness

    @Before
    fun setUp() {
        h = EngineHarness()
        h.start()
    }

    @After
    fun tearDown() = h.close()

    private fun chargeRows(): List<Triple<Double, Int, Int>> =
        h.db.db().rawQuery("SELECT kwh, soc_start, soc_end FROM charge_session ORDER BY id", null).use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getDouble(0), c.getInt(1), c.getInt(2))) }
        }

    @Test
    fun `charge is recorded after the grace period`() {
        val completed = mutableListOf<ChargeSummary>()
        h.bus.subscribe(ChargeSession.COMPLETED) { _, r -> completed += r.value as ChargeSummary }
        h.plugIn(amps = 10f, volts = 400f) // 4 kW
        h.thread.advanceBy(2_000)
        assertTrue(h.charge.isCharging)
        assertNotNull(h.charge.live.value)

        h.thread.advanceBy(30 * 60_000L) // 30 min of 30 s ticks
        h.car.set(PropIds.BATTERY_SOC, 56f, area = -1)
        h.thread.advanceBy(30_000)
        h.unplug()
        h.thread.advanceBy(2_000)
        assertFalse(h.charge.isCharging)
        assertTrue(h.charge.isSessionActive) // in grace, row already written

        h.thread.advanceBy(ChargeSession.CHARGE_GRACE_PERIOD_MS)
        assertFalse(h.charge.isSessionActive)
        assertNull(h.charge.live.value)

        val rows = chargeRows()
        assertEquals(1, rows.size)
        val (kwh, socStart, socEnd) = rows.single()
        assertEquals(2.0, kwh, 0.1) // ~4 kW for ~30 min
        assertEquals(50, socStart)
        assertEquals(56, socEnd)
        assertEquals(1, h.count("charge_stop_event"))
        assertEquals(1, completed.size)
        assertFalse(h.prefs.contains("charge_open_start_ms"))
    }

    @Test
    fun `restart within the grace continues the same session`() {
        h.plugIn(10f, 400f)
        h.thread.advanceBy(10 * 60_000L)
        h.unplug()
        h.thread.advanceBy(60_000)
        h.plugIn(10f, 400f)
        h.thread.advanceBy(10 * 60_000L)
        h.unplug()
        h.thread.advanceBy(ChargeSession.CHARGE_GRACE_PERIOD_MS + 10_000)

        val rows = chargeRows()
        assertEquals(1, rows.size)
        assertEquals(1.33, rows.single().first, 0.1) // two 10 min stretches at 4 kW
    }

    @Test
    fun `a short blip is discarded`() {
        h.plugIn(10f, 400f)
        h.thread.advanceBy(20_000)
        h.unplug()
        h.thread.advanceBy(ChargeSession.CHARGE_GRACE_PERIOD_MS + 10_000)
        assertEquals(0, h.count("charge_session"))
    }

    @Test
    fun `shifting out of P ends the session at once`() {
        h.plugIn(10f, 400f)
        h.thread.advanceBy(5 * 60_000L)
        h.unplug()
        h.thread.advanceBy(2_000)
        h.shift(8)
        assertFalse(h.charge.isSessionActive)
        assertEquals(1, h.count("charge_session"))
    }

    @Test
    fun `an open session survives a process restart`() {
        h.plugIn(10f, 400f)
        h.thread.advanceBy(10 * 60_000L)
        assertTrue(h.prefs.getLong("charge_open_start_ms", -1) > 0)

        // New process: same prefs, database and car; the old car thread's tasks are gone.
        val second = h.restart()
        second.start()
        assertTrue(second.charge.isSessionActive)
        second.thread.advanceBy(5 * 60_000L)
        second.unplug()
        second.thread.advanceBy(ChargeSession.CHARGE_GRACE_PERIOD_MS + 10_000)
        assertFalse(second.charge.isSessionActive)
        assertEquals(1, h.count("charge_session"))
        // 10 min before the restart (replayed from samples) + 5 min after, at 4 kW.
        assertEquals(1.0, chargeRows().single().first, 0.1)
    }

    @Test
    fun `is_charging needs current and plug`() {
        assertEquals(Reading.ok(0), CarActor.deriveIsCharging(Reading.ok(10f), Reading.ok(0)))
        assertEquals(Reading.ok(0), CarActor.deriveIsCharging(Reading.ok(0.4f), Reading.ok(1)))
        assertEquals(Reading.ok(1), CarActor.deriveIsCharging(Reading.ok(0.6f), Reading.ok(1)))
        assertEquals(Reading.Status.ERROR, CarActor.deriveIsCharging(Reading.LOADING, Reading.ok(1)).status)
    }
}
