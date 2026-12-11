package com.geely.drivemem.core.data.dashboard

import com.geely.drivemem.core.data.vhal.VhalNames
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.car.RawProperty
import com.geely.drivemem.core.model.vhal.VhalProperty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardMappingTest {
    @Test
    fun `maps telemetry keys to live values`() {
        val live = DashboardMapping.live(
            mapOf("battery" to 72, "range" to 288.5f, "speed" to 41.2f, "gear_label" to "D", "odometer" to 12345.6f, "plug_connected" to 0, "ac_on" to 1),
            outsideTempC = 29.5,
            charging = false,
            nowMs = 9,
        )
        assertEquals(72, live.socPct)
        assertEquals(288.5, live.rangeKm!!, 1e-3)
        assertEquals(41.2, live.speedKmh!!, 1e-3)
        assertEquals("D", live.gear)
        assertEquals(false, live.plugged)
        assertEquals(true, live.acOn)
        assertTrue(live.connected)
    }

    @Test
    fun `empty snapshot means not connected`() {
        val live = DashboardMapping.live(emptyMap(), null, null, 0)
        assertFalse(live.connected)
        assertNull(live.charging)
    }

    @Test
    fun `inspector names and decodes ids`() {
        val soc = VhalNames.describe(RawProperty(PropIds.BATTERY_SOC, 0, "Float", 72.0f))
        assertEquals("DA: battery SoC", soc.name)
        assertEquals("72", soc.value)
        val gear = VhalNames.describe(RawProperty(0x11400401, 0, "Integer", 4))
        assertEquals("CURRENT_GEAR", gear.name)
        assertEquals("System", gear.group)
        assertEquals("Global", gear.areaType)
        val vendor = VhalProperty(0x21402001, 0, null, null, null, "x")
        assertEquals("Vendor", vendor.group)
        assertEquals("0x21402001", vendor.hexId)
        assertEquals("[1, 2]", VhalNames.format(intArrayOf(1, 2)))
    }
}
