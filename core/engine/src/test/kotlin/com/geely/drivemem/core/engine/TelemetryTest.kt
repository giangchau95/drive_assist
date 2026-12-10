package com.geely.drivemem.core.engine

import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.car.Telemetry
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
class TelemetryTest {
    private lateinit var h: EngineHarness

    @Before
    fun setUp() {
        h = EngineHarness()
    }

    @After
    fun tearDown() = h.close()

    @Test
    fun `snapshot keeps the smali key names and value types`() {
        h.car.set(PropIds.BATTERY_SOC, 57.6f, area = -1)
        h.car.set(PropIds.PARK_MODE, 0x21_00_00_04)
        val map = h.telemetry.snapshot(h.car, isCharging = false)
        assertEquals(58, map["battery"]) // Int, rounded
        assertEquals(12_345f, map["odometer"])
        assertEquals(4, map["gear"])
        assertEquals("P", map["gear_label"])
        assertEquals(0, map["plug_connected"])
        assertEquals(0, map["is_charging"])
        assertEquals(1, map["park_mode"])
        assertEquals("1 h", map["park_timer"])
    }

    @Test
    fun `zero odometer is dropped and charge values zeroed when not charging`() {
        h.car.set(PropIds.ODOMETER, 0f, area = -1)
        h.car.set(PropIds.CHARGE_WORK_CURRENT, 3f, area = -1)
        val map = h.telemetry.snapshot(h.car, isCharging = false)
        assertFalse(map.containsKey("odometer"))
        assertEquals(0f, map["charge_a"])
    }

    @Test
    fun `tick reports no energy data without a power source`() {
        val map = h.telemetry.tick(h.car, isCharging = null)
        assertEquals(0, map["energy_measured"])
        assertEquals("no_data", map["energy_quality"])
        assertEquals(0f, map["energy_net_kwh"])
        assertFalse(map.containsKey("is_charging"))
    }

    @Test
    fun `every tick becomes one telemetry_sample row`() {
        h.start()
        h.thread.advanceBy(5 * 60_000L)
        assertEquals(12, h.count("telemetry_sample")) // t=0, then every 30 s for 5.5 min
        h.db.db().rawQuery("SELECT battery_pct, odo_km, gear, outside_temp_c FROM telemetry_sample LIMIT 1 OFFSET 1", null).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(50, c.getInt(0))
            assertEquals(12_345.0, c.getDouble(1), 1e-6)
            assertEquals(4, c.getInt(2))
            assertEquals(30.0, c.getDouble(3), 1e-6)
        }
        assertTrue(h.actor.get(CarActor.TICK).isOk)
        assertEquals(Telemetry.gearLabel(8), "D")
    }
}
