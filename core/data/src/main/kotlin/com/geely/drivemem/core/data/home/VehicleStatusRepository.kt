package com.geely.drivemem.core.data.home

import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.model.home.CarOpening
import com.geely.drivemem.core.model.home.CarWindow
import com.geely.drivemem.core.model.home.VehicleStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/** Battery power and body state (doors, windows, lock), polled while the Home tab is on screen. Read only. */
interface VehicleStatusRepository {
    fun observe(intervalMs: Long = 1_000): Flow<VehicleStatus>
}

@Singleton
internal class VhalVehicleStatusRepository @Inject constructor(
    private val car: CarPropertySource,
) : VehicleStatusRepository {

    override fun observe(intervalMs: Long): Flow<VehicleStatus> = flow {
        while (true) {
            emit(read())
            delay(intervalMs)
        }
    }.distinctUntilChanged { a, b -> a.copy(readAtMs = 0) == b.copy(readAtMs = 0) }.flowOn(Dispatchers.IO)

    private fun read(): VehicleStatus {
        if (!car.isReady && !car.connect()) return VehicleStatus(readAtMs = System.currentTimeMillis())
        return VehicleStatusMapping.read(car, System.currentTimeMillis(), doorsToo = com.geely.drivemem.core.common.DemoMode.enabled || VehicleStatusMapping.readDoors)
    }
}

/** Reads the status props (pure over [CarPropertySource], unit-tested with a fake). */
object VehicleStatusMapping {
    private val DOORS = listOf(
        CarOpening.FrontLeft to PropIds.AREA_DOOR_ROW1_LEFT,
        CarOpening.FrontRight to PropIds.AREA_DOOR_ROW1_RIGHT,
        CarOpening.RearLeft to PropIds.AREA_DOOR_ROW2_LEFT,
        CarOpening.RearRight to PropIds.AREA_DOOR_ROW2_RIGHT,
        CarOpening.Hood to PropIds.AREA_DOOR_HOOD,
        CarOpening.Trunk to PropIds.AREA_DOOR_REAR,
    )
    private val WINDOWS = listOf(
        CarWindow.FrontLeft to PropIds.AREA_WINDOW_ROW1_LEFT,
        CarWindow.FrontRight to PropIds.AREA_WINDOW_ROW1_RIGHT,
        CarWindow.RearLeft to PropIds.AREA_WINDOW_ROW2_LEFT,
        CarWindow.RearRight to PropIds.AREA_WINDOW_ROW2_RIGHT,
        CarWindow.Sunroof to PropIds.AREA_WINDOW_ROOF_TOP_1,
    )

    /**
     * The EX2 answers the AOSP DOOR_POS / DOOR_LOCK ids with values that do not match its doors
     * (car test 2026-12-11: four doors "open" and unlocked while parked and closed), so they stay
     * off until the car's own ids are known from the HAL Inspector. The demo car still uses them.
     */
    @Volatile var readDoors: Boolean = false

    /** Side doors in the ECARX vendor id, area order as assumed (person checks it on the car). */
    private val VENDOR_DOORS = DOORS.take(4)

    /** The four side doors from the ECARX vendor id ([PropIds.DOOR_OPEN_VENDOR]); empty when the car has no such id. */
    fun vendorDoors(car: CarPropertySource): Map<CarOpening, Boolean> =
        VENDOR_DOORS.mapNotNull { (d, area) -> car.readInt(PropIds.DOOR_OPEN_VENDOR, area)?.let { d to (it != 0) } }.toMap()

    fun read(car: CarPropertySource, nowMs: Long, doorsToo: Boolean = readDoors): VehicleStatus {
        val vendor = vendorDoors(car)
        // On the AOSP stub VHAL the standard ids are fixed samples, not the car: only vendor ids count.
        if (car.readString(PropIds.INFO_VIN, 0) == PropIds.STUB_VIN) {
            return VehicleStatus(powerKw = chargerKw(car), doors = vendor, readAtMs = nowMs)
        }
        val aosp = if (!doorsToo) emptyMap() else DOORS.mapNotNull { (d, area) -> car.readInt(PropIds.DOOR_POS, area)?.let { d to (it > 0) } }.toMap()
        // Vendor side doors win over AOSP; hood / trunk only come from AOSP (no vendor id known).
        val doors = aosp + vendor
        val windows = WINDOWS.mapNotNull { (w, area) -> car.readInt(PropIds.WINDOW_POS, area)?.let { w to it.coerceIn(0, 100) } }.toMap()
        val lockAreas = listOf(PropIds.AREA_DOOR_ROW1_LEFT, PropIds.AREA_DOOR_ROW1_RIGHT, PropIds.AREA_DOOR_ROW2_LEFT, PropIds.AREA_DOOR_ROW2_RIGHT)
        val locks = if (!doorsToo) emptyList() else lockAreas.mapNotNull { car.readBoolean(PropIds.DOOR_LOCK, it) }
        return VehicleStatus(
            powerKw = powerKw(car),
            doors = doors,
            windows = windows,
            locked = if (locks.isEmpty()) null else locks.all { it },
            parkingBrake = car.readBoolean(PropIds.PARKING_BRAKE_ON, 0),
            headlights = car.readInt(PropIds.HEADLIGHTS_STATE, 0),
            readAtMs = nowMs,
        )
    }

    /**
     * kW, positive = using energy. EV_BATTERY_INSTANTANEOUS_CHARGE_RATE first (mW, positive =
     * charging, so the sign flips); while plugged in, the charger's current × voltage.
     */
    fun powerKw(car: CarPropertySource): Double? {
        car.readFloat(PropIds.EV_INSTANT_CHARGE_RATE, 0)?.takeIf { !it.isNaN() }?.let { return -it / 1_000_000.0 }
        return chargerKw(car)
    }

    /** While plugged in: the charger's current × voltage (ECARX vendor ids), negative = into the battery. */
    fun chargerKw(car: CarPropertySource): Double? {
        val plugged = (car.readInt(PropIds.PLUG_CONNECTED, 0) ?: 0) != 0
        if (plugged) {
            val a = car.readFloat(PropIds.CHARGE_WORK_CURRENT, 0)
            val v = car.readFloat(PropIds.CHARGE_WORK_VOLTAGE, 0)
            if (a != null && v != null && a > 0 && v > 0) return -(a * v / 1000.0)
        }
        return null
    }
}
