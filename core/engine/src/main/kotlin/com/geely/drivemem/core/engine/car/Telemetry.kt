package com.geely.drivemem.core.engine.car

import com.geely.drivemem.core.engine.sensors.BatteryPowerSource
import com.geely.drivemem.core.engine.sensors.EnergyIntegrator
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

/**
 * Builds the 30 s "telemetry.tick" map. Keys and value types (Int vs Float) match the smali
 * car/Telemetry because sessions, the sampler and stored rows depend on them.
 */
@Singleton
class Telemetry @Inject constructor(
    private val energy: EnergyIntegrator,
    private val power: BatteryPowerSource,
) {
    data class Field(val prop: Int, val type: Char, val key: String, val round: Int = -1)

    fun snapshot(car: CarPropertySource, isCharging: Boolean?): LinkedHashMap<String, Any> {
        val map = LinkedHashMap<String, Any>()
        for (field in FIELDS) {
            for (area in PropIds.TELEMETRY_AREAS) {
                val value: Any = when (field.type) {
                    'b' -> car.readBoolean(field.prop, area)?.let { if (it) 1 else 0 }
                    'f' -> car.readFloat(field.prop, area)?.let { f ->
                        when {
                            field.round == 0 -> Math.round(f)
                            field.round > 0 -> {
                                val scale = 10.0.pow(field.round)
                                ((f.toDouble() * scale).roundToLong() / scale).toFloat()
                            }
                            else -> f
                        }
                    }
                    else -> car.readInt(field.prop, area)
                } ?: continue
                map[field.key] = value
                break
            }
        }
        dropZeroOdometer(map)
        (map["gear"] as? Int)?.let { map["gear_label"] = gearLabel(it) }
        car.readInt(PropIds.PLUG_CONNECTED, 0)?.let { map["plug_connected"] = if (it != 0) 1 else 0 }
        if (isCharging != null) {
            map["is_charging"] = if (isCharging) 1 else 0
            if (!isCharging) {
                if (map.containsKey("charge_a")) map["charge_a"] = 0f
                if (map.containsKey("charge_v")) map["charge_v"] = 0f
            }
        }
        car.readParkMode()?.let { mode ->
            map["park_mode"] = if (mode != 0) 1 else 0
            map["park_timer"] = if (mode != 0) parkTimerLabel(mode) else "—"
        }
        return map
    }

    /** [snapshot] plus the energy of the window since the previous tick. */
    fun tick(car: CarPropertySource, isCharging: Boolean?): LinkedHashMap<String, Any> {
        val map = snapshot(car, isCharging)
        // 1.7.5 also had a SoC-based power estimate, but it read a key the snapshot never
        // produced (battery_raw_pct), so it never ran. Left out on purpose.
        val window = energy.drainWindow(power.freshPowerKw(POWER_MAX_AGE_MS))
        window.instantPowerKw?.let { map["instant_power_kw_est"] = it.toFloat() }
        window.instantPowerSpentKw?.let { map["power_spent_kw"] = it.toFloat() }
        window.instantPowerRegenKw?.let { map["power_regen_kw"] = it.toFloat() }
        map["energy_spent_kwh"] = window.spentKwh.toFloat()
        map["energy_regen_kwh"] = window.regenKwh.toFloat()
        map["energy_net_kwh"] = window.netKwh.toFloat()
        map["energy_measured"] = if (window.sampleCount > 0) 1 else 0
        map["energy_quality"] = if (window.sampleCount > 0) "measured" else "no_data"
        return map
    }

    companion object {
        const val BATTERY_CAPACITY_KWH = 39.6
        private const val POWER_MAX_AGE_MS = 15_000L

        val FIELDS = listOf(
            Field(PropIds.BATTERY_SOC, 'f', "battery", round = 0),
            Field(PropIds.ODOMETER, 'f', "odometer"),
            Field(PropIds.RANGE, 'f', "range"),
            Field(PropIds.PERF_VEHICLE_SPEED, 'f', "speed"),
            Field(PropIds.GEAR, 'i', "gear"),
            Field(PropIds.HVAC_POWER_ON, 'b', "ac_on"),
            Field(PropIds.TRIP_KM, 'f', "trip_km"),
            Field(PropIds.CHARGE_WORK_CURRENT, 'f', "charge_a"),
            Field(PropIds.CHARGE_WORK_VOLTAGE, 'f', "charge_v"),
        )

        fun dropZeroOdometer(map: MutableMap<String, Any>) {
            val odo = map["odometer"]
            if (odo is Number && odo.toDouble() <= 0.0) map.remove("odometer")
        }

        fun gearLabel(gear: Int): String = when (gear) {
            1 -> "N"
            2 -> "R"
            4 -> "P"
            8 -> "D"
            else -> gear.toString()
        }

        fun parkTimerLabel(mode: Int): String = ParkTimer.label(mode)
    }
}

private fun Double.roundToLong(): Long = Math.round(this)
