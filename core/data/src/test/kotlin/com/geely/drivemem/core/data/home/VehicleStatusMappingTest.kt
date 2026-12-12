package com.geely.drivemem.core.data.home

import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.demo.DemoCarPropertySource
import com.geely.drivemem.core.model.home.CarOpening
import com.geely.drivemem.core.model.home.CarWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleStatusMappingTest {
    @Test
    fun `reads doors windows lock and power`() {
        val car = DemoCarPropertySource()
        car.setDoorOpen(PropIds.AREA_DOOR_REAR, true)
        car.setWindow(PropIds.AREA_WINDOW_ROW1_LEFT, 40)
        car.setProperty(PropIds.EV_INSTANT_CHARGE_RATE, 12_000_000f) // 12 kW into the battery
        val s = VehicleStatusMapping.read(car, 1L, doorsToo = true)
        assertTrue(s.doors.getValue(CarOpening.Trunk))
        assertFalse(s.doors.getValue(CarOpening.FrontLeft))
        assertEquals(40, s.windows[CarWindow.FrontLeft])
        assertEquals(false, s.locked) // opening a door unlocks the demo car
        assertEquals(-12.0, s.powerKw!!, 1e-6)
        assertTrue(s.anyOpen)
    }

    @Test
    fun `stub VHAL values are ignored`() {
        val car = object : com.geely.drivemem.core.engine.car.CarPropertySource by DemoCarPropertySource() {
            override fun readString(prop: Int, area: Int): String? = if (prop == PropIds.INFO_VIN) PropIds.STUB_VIN else null
        }
        val s = VehicleStatusMapping.read(car, 1L, doorsToo = true)
        // Only the vendor side doors: no AOSP hood / trunk, windows or locks.
        assertEquals(setOf(CarOpening.FrontLeft, CarOpening.FrontRight, CarOpening.RearLeft, CarOpening.RearRight), s.doors.keys)
        assertNull(s.locked)
        assertTrue(s.windows.isEmpty())
        assertNull(s.parkingBrake)
        assertNull(s.headlights)
        assertNull(s.powerKw) // demo car is not plugged in
    }

    @Test
    fun `car without body data reports nothing`() {
        val car = DemoCarPropertySource()
        car.clearBody()
        val s = VehicleStatusMapping.read(car, 1L)
        assertTrue(s.doors.isEmpty())
        assertTrue(s.windows.isEmpty())
        assertNull(s.locked)
        assertFalse(s.hasBodyData)
    }

    @Test
    fun `vendor door id is read per area, non-zero is open`() {
        val car = object : com.geely.drivemem.core.engine.car.CarPropertySource by DemoCarPropertySource() {
            override fun readString(prop: Int, area: Int): String? = if (prop == PropIds.INFO_VIN) PropIds.STUB_VIN else null
            override fun readInt(prop: Int, area: Int): Int? = when {
                prop != PropIds.DOOR_OPEN_VENDOR -> null
                area == PropIds.AREA_DOOR_ROW1_RIGHT -> 2
                area == PropIds.AREA_DOOR_ROW2_LEFT -> 1
                area == PropIds.AREA_DOOR_ROW2_RIGHT -> null
                else -> 0
            }
        }
        val s = VehicleStatusMapping.read(car, 1L)
        assertEquals(false, s.doors[CarOpening.FrontLeft])
        assertEquals(true, s.doors[CarOpening.FrontRight])
        assertEquals(true, s.doors[CarOpening.RearLeft])
        assertFalse(CarOpening.RearRight in s.doors)
    }
}
