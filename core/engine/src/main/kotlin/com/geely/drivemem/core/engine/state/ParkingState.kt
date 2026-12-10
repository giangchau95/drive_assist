package com.geely.drivemem.core.engine.state

import android.content.SharedPreferences
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.car.Reading
import com.geely.drivemem.core.engine.car.number
import com.geely.drivemem.core.engine.di.MainPrefs
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Baseline of the current stay in P (start time, SoC and outside temperature) for the
 * "while parked" card. Stored in the "drivemem" prefs under parking_start_* like the smali build.
 */
@Singleton
class ParkingState @Inject constructor(
    private val actor: CarActor,
    private val bus: EntityBus,
    @MainPrefs private val prefs: SharedPreferences,
    private val clock: EngineClock,
    private val carState: CarState,
) {
    data class Snapshot(
        val startMs: Long,
        val startSoc: Int?,
        val currentSoc: Int?,
        val startTemp: Float?,
        val currentTemp: Float?,
    )

    private var subscribed = false

    fun start() {
        if (subscribed) return
        subscribed = true
        carState.addListener { parked -> if (parked) ensureBaseline(null) else clear() }
        bus.subscribe(CarActor.TICK) { _, reading ->
            @Suppress("UNCHECKED_CAST")
            if (reading.isOk && carState.isParked) ensureBaseline(reading.value as Map<String, Any>)
        }
    }

    private fun ensureBaseline(map: Map<String, Any>?) {
        val fresh = prefs.getLong(K_START, 0L) <= 0
        val editor = prefs.edit()
        if (fresh) editor.putLong(K_START, clock.wallMs())
        val soc = number(map, "battery", actor.get(CarActor.BATTERY))
        val temp = number(map, "outside_temp", actor.get(CarActor.OUTSIDE_TEMP))
        val hadSoc = prefs.contains(K_SOC)
        val hadTemp = prefs.contains(K_TEMP)
        if (!hadSoc && soc != null) editor.putInt(K_SOC, soc.toInt())
        if (!hadTemp && temp != null) editor.putFloat(K_TEMP, temp.toFloat())
        editor.apply()
        if (fresh || (!hadSoc && soc != null) || (!hadTemp && temp != null)) {
            bus.publish(CHANGED, Reading.ok(true))
        }
    }

    private fun clear() {
        prefs.edit().remove(K_START).remove(K_SOC).remove(K_TEMP).apply()
        bus.publish(CHANGED, Reading.ok(false))
    }

    fun snapshot(): Snapshot = Snapshot(
        startMs = prefs.getLong(K_START, 0L),
        startSoc = if (prefs.contains(K_SOC)) prefs.getInt(K_SOC, 0) else null,
        currentSoc = actor.get(CarActor.BATTERY).number()?.toInt(),
        startTemp = if (prefs.contains(K_TEMP)) prefs.getFloat(K_TEMP, 0f) else null,
        currentTemp = actor.get(CarActor.OUTSIDE_TEMP).number()?.toFloat(),
    )

    companion object {
        const val CHANGED = "parking.changed"
        private const val K_START = "parking_start_ms"
        private const val K_SOC = "parking_start_soc"
        private const val K_TEMP = "parking_start_temp"

        private fun number(map: Map<String, Any>?, key: String, fallback: Reading): Number? =
            map?.get(key) as? Number ?: fallback.number()
    }
}
