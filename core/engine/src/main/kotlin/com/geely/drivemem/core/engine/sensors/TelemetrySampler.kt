package com.geely.drivemem.core.engine.sensors

import android.content.ContentValues
import android.util.Log
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.CarDbWriter
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.EntityBus
import javax.inject.Inject
import javax.inject.Singleton

/** Stores every "telemetry.tick" as one telemetry_sample row. Port of sensors/TelemetrySampler. */
@Singleton
class TelemetrySampler @Inject constructor(
    private val actor: CarActor,
    private val bus: EntityBus,
    private val db: CarDb,
    private val writer: CarDbWriter,
    private val clock: EngineClock,
    private val gps: GpsReader,
    private val power: BatteryPowerSource,
) {
    private var subscribed = false

    fun start() {
        if (subscribed) return
        subscribed = true
        bus.subscribe(CarActor.TICK) { _, reading ->
            @Suppress("UNCHECKED_CAST")
            if (reading.isOk) observe(reading.value as Map<String, Any>)
        }
    }

    internal fun observe(map: Map<String, Any>) {
        val values = ContentValues()
        values.put("ts_ms", clock.wallMs())
        for ((column, key) in COLUMNS) values.putIfPresent(column, map[key])
        val outside = actor.get(CarActor.OUTSIDE_TEMP)
        if (outside.isOk) values.putIfPresent("outside_temp_c", outside.value)
        gps.altitudeM()?.let { values.put("altitude_m", it) }
        for (key in ENERGY_KEYS) values.putIfPresent(key, map[key])
        power.freshBattTempC(30_000L)?.let { values.put("battery_temp_c", it) }
        writer.write {
            try {
                db.db().insert("telemetry_sample", null, values)
            } catch (t: Throwable) {
                Log.w("DriveMem", "telemetrysampler: $t")
            }
        }
    }

    companion object {
        private val COLUMNS = listOf(
            "odo_km" to "odometer",
            "battery_pct" to "battery",
            "speed_kmh" to "speed",
            "gear" to "gear",
            "is_charging" to "is_charging",
            "charge_a" to "charge_a",
            "charge_v" to "charge_v",
            "park_mode" to "park_mode",
        )
        private val ENERGY_KEYS = listOf(
            "instant_power_kw_est", "power_spent_kw", "power_regen_kw", "energy_spent_kwh", "energy_regen_kwh",
            "energy_net_kwh", "energy_measured", "energy_spent_est_kwh", "energy_regen_est_kwh",
        )

        private fun ContentValues.putIfPresent(column: String, value: Any?) {
            when (value) {
                is Int -> put(column, value)
                is Float -> put(column, value)
                is Double -> put(column, value)
            }
        }
    }
}
