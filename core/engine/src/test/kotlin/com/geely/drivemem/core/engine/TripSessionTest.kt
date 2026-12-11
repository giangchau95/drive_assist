package com.geely.drivemem.core.engine

import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.state.TripSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TripSessionTest {
    private lateinit var h: EngineHarness

    @Before
    fun setUp() {
        h = EngineHarness()
        h.start()
    }

    @After
    fun tearDown() = h.close()

    private fun drive(minutes: Int, kmPerMinute: Float = 1f, climbPerMinute: Double = 0.0) {
        repeat(minutes) {
            h.car.set(PropIds.ODOMETER, h.car.readFloat(PropIds.ODOMETER, 0)!! + kmPerMinute, area = -1)
            h.altitude = (h.altitude ?: 100.0) + climbPerMinute
            h.thread.advanceBy(60_000)
        }
    }

    @Test
    fun `a drive ends 75 s after P and is stored`() {
        assertTrue(h.carState.isParked)
        h.shift(8)
        assertFalse(h.carState.isParked)
        assertTrue(h.trip.isTripActive)
        drive(minutes = 10, climbPerMinute = 5.0)
        h.shift(PropIds.GEAR_PARK)
        assertTrue(h.carState.isParked)
        assertTrue(h.trip.isParkGraceScheduled)

        h.thread.advanceBy(TripSession.PARK_GRACE_PERIOD_MS)
        assertFalse(h.trip.isTripActive)
        h.db.db().rawQuery("SELECT end_ms - start_ms, ascent_m, energy_source FROM trip", null).use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.getLong(0) >= 600_000L) // 10 min driving + the 75 s grace
            assertTrue(c.getDouble(1) >= 40.0)
            assertEquals("SOC_ESTIMATED", c.getString(2))
        }
        // The stay in P that the app started in has no start, so no park_session row yet (as in 1.7.5).
        assertEquals(0, h.count("park_session"))
        assertFalse(h.prefs.contains("trip_open_start_ms"))
    }

    @Test
    fun `back to D within the grace keeps one trip`() {
        h.shift(8)
        drive(minutes = 3)
        h.shift(PropIds.GEAR_PARK)
        h.thread.advanceBy(30_000)
        h.shift(8)
        drive(minutes = 3)
        h.shift(PropIds.GEAR_PARK)
        h.thread.advanceBy(TripSession.PARK_GRACE_PERIOD_MS)
        assertEquals(1, h.count("trip"))
    }

    @Test
    fun `a few metres in the driveway is discarded`() {
        h.shift(2)
        h.thread.advanceBy(20_000)
        h.shift(PropIds.GEAR_PARK)
        h.thread.advanceBy(TripSession.PARK_GRACE_PERIOD_MS)
        assertEquals(0, h.count("trip"))
    }

    @Test
    fun `an open trip survives a process restart`() {
        h.shift(8)
        drive(minutes = 5)
        val second = h.restart()
        second.start()
        assertTrue(second.trip.isTripActive)
        assertFalse(second.carState.isParked)
        second.car.emit(PropIds.GEAR, PropIds.GEAR_PARK)
        second.thread.advanceBy(TripSession.PARK_GRACE_PERIOD_MS + 1_000)
        assertFalse(second.trip.isTripActive)
        assertEquals(1, h.count("trip"))
    }

    @Test
    fun `ascent ignores steps within 3 m`() {
        // Replay moves its reference on every row (live tracking keeps it within the noise band).
        val rows = listOf(8 to 100.0, 8 to 104.5, 8 to 106.0, 4 to 200.0, 8 to 101.0, 8 to 99.0)
        val (up, down) = TripSession.replayAscentDescent(rows.map { (g, a) -> g to a })
        assertEquals(4.5, up, 1e-9)
        assertEquals(5.0, down, 1e-9)
    }
}
