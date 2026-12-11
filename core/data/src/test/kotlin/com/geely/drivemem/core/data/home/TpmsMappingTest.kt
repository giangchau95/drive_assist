package com.geely.drivemem.core.data.home

import com.geely.drivemem.core.model.home.Wheel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TpmsMappingTest {
    @Test
    fun `no pressure on any wheel means no TPMS`() {
        assertNull(TpmsMapping.readings(Wheel.entries.associateWith { null to 30f }))
        assertNull(TpmsMapping.readings(emptyMap()))
    }

    @Test
    fun `keeps plausible values only`() {
        val r = TpmsMapping.readings(mapOf(Wheel.FrontLeft to (240f to 28f), Wheel.RearRight to (9999f to 500f)))!!
        assertEquals(240.0, r[0].kpa!!, 0.01)
        assertEquals(28.0, r[0].tempC!!, 0.01)
        assertNull(r[3].kpa)
        assertNull(r[3].tempC)
        assertEquals(4, r.size)
    }
}
