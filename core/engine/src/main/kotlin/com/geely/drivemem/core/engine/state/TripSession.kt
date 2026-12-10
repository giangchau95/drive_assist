package com.geely.drivemem.core.engine.state

import android.content.ContentValues
import android.content.SharedPreferences
import android.util.Log
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.CarDbWriter
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.car.Reading
import com.geely.drivemem.core.engine.car.Telemetry
import com.geely.drivemem.core.engine.car.number
import com.geely.drivemem.core.engine.di.MainPrefs
import com.geely.drivemem.core.engine.sensors.EnergyIntegrator
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.model.energy.EnergySource
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Trips from the gear: leaving P starts one, P for 75 s ends it (shifting back out within the
 * grace keeps the same trip). Kept if it covered 0.1 km or 45 s of driving. Also the only place
 * that decides [CarState.isParked]. Port of the smali state/TripSession; runs on the car thread.
 */
@Singleton
class TripSession @Inject constructor(
    private val actor: CarActor,
    private val bus: EntityBus,
    private val db: CarDb,
    private val writer: CarDbWriter,
    @MainPrefs private val prefs: SharedPreferences,
    private val clock: EngineClock,
    private val carState: CarState,
    private val energy: EnergyIntegrator,
    private val gps: GpsReader,
) {
    private var subscribed = false
    private var wasParked = true
    private var graceTask: Runnable? = null
    @Volatile private var startMs = 0L
    @Volatile private var startSampleId = -1L
    @Volatile private var startOdoKm = -1.0
    @Volatile private var startSoc = -1
    private var startSocRaw = Double.NaN
    private var currentSocRaw = Double.NaN
    private var currentDriveSegmentStartMs = 0L
    private var drivingDurationMs = 0L
    private var lastAltitude: Double? = null
    @Volatile private var ascentM = 0.0
    @Volatile private var descentM = 0.0

    @Volatile var isTripActive: Boolean = false
        private set

    val isParkGraceScheduled: Boolean get() = graceTask != null

    /** The open trip as the stats screens need it. */
    data class LiveTrip(
        val startMs: Long,
        val startSampleId: Long,
        val startOdoKm: Double,
        val startSoc: Int,
        val ascentM: Double,
        val descentM: Double,
    )

    fun liveTrip(): LiveTrip? =
        if (isTripActive) LiveTrip(startMs, startSampleId, startOdoKm, startSoc, ascentM, descentM) else null

    fun start() {
        if (subscribed) return
        subscribed = true
        recoverOpenTrip()
        bus.subscribe(CarActor.GEAR) { _, reading ->
            val value = reading.value
            if (reading.isOk && value is Int) onGear(value)
        }
        bus.subscribe(CarActor.TICK) { _, reading ->
            @Suppress("UNCHECKED_CAST")
            if (reading.isOk) onTelemetryTick(reading.value as Map<String, Any>)
        }
    }

    fun onGear(gear: Int, now: Long = clock.wallMs()) {
        val parked = gear == PropIds.GEAR_PARK
        if (parked == wasParked) return
        wasParked = parked
        if (!parked) {
            carState.reportParked(false)
            graceTask?.let(actor::cancelOnCarThread)
            graceTask = null
            if (isTripActive) currentDriveSegmentStartMs = now else startNewTrip(now)
            return
        }
        carState.reportParked(true)
        if (isTripActive) {
            drivingDurationMs += maxOf(0L, now - currentDriveSegmentStartMs)
            currentDriveSegmentStartMs = 0
            graceTask?.let(actor::cancelOnCarThread)
            val task = Runnable { finalizeTrip() }
            graceTask = task
            actor.runOnCarThreadDelayed(task, PARK_GRACE_PERIOD_MS)
        }
    }

    private fun startNewTrip(now: Long) {
        isTripActive = true
        startMs = now
        currentDriveSegmentStartMs = now
        drivingDurationMs = 0
        startSampleId = db.latestSampleId()
        lastAltitude = null
        ascentM = 0.0
        descentM = 0.0
        startOdoKm = actor.get(CarActor.ODOMETER).number()?.toDouble() ?: -1.0
        val battery = actor.get(CarActor.BATTERY)
        startSoc = if (battery.isOk) (battery.value as? Int) ?: -1 else -1
        startSocRaw = actor.get("telemetry.battery_raw_pct").number()?.toDouble() ?: Double.NaN
        currentSocRaw = startSocRaw
        energy.startTrip()
        persistOpenTrip()
    }

    internal fun onTelemetryTick(map: Map<String, Any>) {
        if (!isTripActive) return
        var changed = false
        if (startOdoKm < 0.0) {
            (map["odometer"] as? Number)?.let {
                startOdoKm = it.toDouble()
                changed = true
            }
        }
        if (startSoc < 0) {
            (map["battery"] as? Int)?.let {
                startSoc = it
                changed = true
            }
        }
        val raw = map["battery_raw_pct"]
        val charging = (map["is_charging"] as? Int)?.let { it != 0 } ?: false
        if (!wasParked && !charging && raw is Number) {
            currentSocRaw = raw.toDouble()
            if (!startSocRaw.isFinite()) startSocRaw = currentSocRaw
        }
        if (changed) persistOpenTrip()
        if (wasParked) return
        val altitude = gps.altitudeM() ?: return
        val previous = lastAltitude
        if (previous != null) {
            val delta = altitude - previous
            when {
                delta > ALTITUDE_NOISE_M -> ascentM += delta
                delta < -ALTITUDE_NOISE_M -> descentM += -delta
                else -> return // within noise: keep the old reference point
            }
        }
        lastAltitude = altitude
    }

    private fun socEstimatedNetKwh(): Double =
        if (isTripActive && startSocRaw.isFinite() && currentSocRaw.isFinite()) {
            (startSocRaw - currentSocRaw) * Telemetry.BATTERY_CAPACITY_KWH / 100.0
        } else {
            Double.NaN
        }

    fun finalizeTrip(now: Long = clock.wallMs()): Boolean {
        graceTask?.let(actor::cancelOnCarThread)
        graceTask = null
        if (!isTripActive) return false
        if (!wasParked && currentDriveSegmentStartMs > 0) {
            drivingDurationMs += maxOf(0L, now - currentDriveSegmentStartMs)
            currentDriveSegmentStartMs = 0
        }
        val tripEnergy = energy.endTrip()
        val socEstimate = socEstimatedNetKwh()
        val endOdo = actor.get(CarActor.ODOMETER).number()?.toDouble()?.takeIf { it >= 0.0 } ?: lastStoredOdo()
        val distance = if (endOdo >= startOdoKm && startOdoKm >= 0.0) endOdo - startOdoKm else 0.0
        val qualified = isQualified(distance, drivingDurationMs)
        if (!qualified) {
            Log.i(
                TAG,
                String.format(
                    Locale.US,
                    "Trip discarded (below 100m / 45s threshold): dist=%.3f km, driving=%.1fs",
                    distance,
                    drivingDurationMs / 1000.0,
                ),
            )
        } else if (startSampleId >= 0) {
            val source = classifyEnergySource(startMs, now, tripEnergy)
            val values = ContentValues().apply {
                put("start_ms", startMs)
                put("end_ms", now)
                put("start_sample_id", startSampleId)
                put("end_sample_id", db.latestSampleId())
                put("ascent_m", ascentM)
                put("descent_m", descentM)
                put("spent_kwh", tripEnergy.spentKwh)
                put("regen_kwh", tripEnergy.regenKwh)
                put("net_kwh", tripEnergy.netKwh)
                put(
                    "energy_source",
                    when (source) {
                        EnergySource.ESTIMATED -> "SOC_ESTIMATED"
                        EnergySource.MIXED -> "MIXED"
                        else -> "OBD_MEASURED"
                    },
                )
                if (source == EnergySource.ESTIMATED && socEstimate.isFinite()) put("estimated_net_kwh", socEstimate)
            }
            writer.write {
                try {
                    db.db().insert("trip", null, values)
                } catch (t: Throwable) {
                    Log.w(TAG, "triplog: $t")
                }
            }
            bus.publish(COMPLETED, Reading.ok(values))
        }
        clearOpenTrip()
        resetTripState()
        return qualified
    }

    private fun lastStoredOdo(): Double = try {
        db.db().rawQuery("SELECT odo_km FROM telemetry_sample WHERE odo_km > 0 ORDER BY id DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) c.getDouble(0) else -1.0
        }
    } catch (_: Throwable) {
        -1.0
    }

    private fun classifyEnergySource(from: Long, to: Long, trip: EnergyIntegrator.TripSnapshot): EnergySource {
        val fallback = if (trip.sampleCount > 0) EnergySource.MEASURED else EnergySource.ESTIMATED
        return try {
            db.db().rawQuery(
                "SELECT SUM(CASE WHEN ${CarDb.MEASURED_ROW_SQL} THEN 1 ELSE 0 END),        " +
                    "SUM(CASE WHEN ${CarDb.ESTIMATED_ENERGY_ROW_SQL} THEN 1 ELSE 0 END) FROM telemetry_sample " +
                    "WHERE ts_ms BETWEEN ? AND ? AND ${CarDb.DRIVING_ROW_SQL}",
                arrayOf(from.toString(), to.toString()),
            ).use { c ->
                val resolved = if (c.moveToFirst()) EnergySource.resolve(c.getLong(0), c.getLong(1)) else EnergySource.NO_DATA
                if (resolved == EnergySource.NO_DATA) fallback else resolved
            }
        } catch (t: Throwable) {
            Log.w(TAG, "trip energy classification: $t")
            fallback
        }
    }

    private fun resetTripState() {
        isTripActive = false
        graceTask = null
        startMs = 0
        startSampleId = -1
        startOdoKm = -1.0
        startSoc = -1
        currentDriveSegmentStartMs = 0
        drivingDurationMs = 0
        lastAltitude = null
        ascentM = 0.0
        descentM = 0.0
    }

    /** Driving time of the open trip so far. */
    fun drivingDurationMs(now: Long = clock.wallMs()): Long =
        if (wasParked || currentDriveSegmentStartMs <= 0) {
            drivingDurationMs
        } else {
            drivingDurationMs + maxOf(0L, now - currentDriveSegmentStartMs)
        }

    // --- process-restart recovery (prefs keys shared with the smali build) ---

    private fun persistOpenTrip() {
        prefs.edit()
            .putLong(K_START_MS, startMs)
            .putLong(K_START_SAMPLE_ID, startSampleId)
            .putFloat(K_START_ODO_KM, startOdoKm.toFloat())
            .putInt(K_START_SOC, startSoc)
            .apply()
    }

    private fun clearOpenTrip() {
        prefs.edit().remove(K_START_MS).remove(K_START_SAMPLE_ID).remove(K_START_ODO_KM).remove(K_START_SOC).apply()
    }

    private fun recoverOpenTrip() {
        try {
            recoverOpenTripUnsafe()
        } catch (t: Throwable) {
            Log.w(TAG, "trip recovery: failed, continuing without it: $t")
        }
    }

    private fun recoverOpenTripUnsafe() {
        val start = prefs.getLong(K_START_MS, -1L)
        if (start < 0) return
        val sampleId = prefs.getLong(K_START_SAMPLE_ID, -1L)
        isTripActive = true
        wasParked = false
        carState.reportParked(false)
        startMs = start
        startSampleId = sampleId
        startOdoKm = prefs.getFloat(K_START_ODO_KM, -1f).toDouble()
        startSoc = prefs.getInt(K_START_SOC, -1)
        currentDriveSegmentStartMs = clock.wallMs()
        drivingDurationMs = 0
        lastAltitude = null
        ascentM = 0.0
        descentM = 0.0
        val latest = db.latestSampleId()
        if (sampleId >= 0 && latest >= sampleId) {
            val (up, down) = replayAscentDescent(readGearAndAltitude(sampleId, latest))
            ascentM = up
            descentM = down
        }
        energy.startTrip()
        val (spent, regen, net) = sumEnergySince(start, clock.wallMs())
        energy.seedTrip(spent, regen, net)
        Log.i(
            TAG,
            String.format(Locale.US, "trip recovery: restored open trip from %d (ascent=%.1fm descent=%.1fm)", start, ascentM, descentM),
        )
    }

    private fun readGearAndAltitude(from: Long, to: Long): List<Pair<Int?, Double?>> =
        db.db().rawQuery(
            "SELECT gear, altitude_m FROM telemetry_sample WHERE id BETWEEN ? AND ? ORDER BY id",
            arrayOf(from.toString(), to.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add((if (c.isNull(0)) null else c.getInt(0)) to (if (c.isNull(1)) null else c.getDouble(1)))
                }
            }
        }

    private fun sumEnergySince(from: Long, to: Long): Triple<Double, Double, Double> =
        db.db().rawQuery(
            "SELECT COALESCE(SUM(energy_spent_kwh),0), COALESCE(SUM(energy_regen_kwh),0), COALESCE(SUM(energy_net_kwh),0) " +
                "FROM telemetry_sample WHERE ts_ms BETWEEN ? AND ? AND ${CarDb.DRIVING_ROW_SQL}",
            arrayOf(from.toString(), to.toString()),
        ).use { c ->
            if (c.moveToFirst()) Triple(c.getDouble(0), c.getDouble(1), c.getDouble(2)) else Triple(0.0, 0.0, 0.0)
        }

    companion object {
        private const val TAG = "DriveMem"
        const val ALTITUDE_NOISE_M = 3.0
        const val MIN_TRIP_DISTANCE_KM = 0.1
        const val MIN_TRIP_DRIVE_DURATION_MS = 45_000L
        const val PARK_GRACE_PERIOD_MS = 75_000L
        const val COMPLETED = "trip.completed"

        private const val K_START_MS = "trip_open_start_ms"
        private const val K_START_SAMPLE_ID = "trip_open_start_sample_id"
        private const val K_START_ODO_KM = "trip_open_start_odo_km"
        private const val K_START_SOC = "trip_open_start_soc"

        fun isQualified(distanceKm: Double, drivingMs: Long): Boolean =
            distanceKm >= MIN_TRIP_DISTANCE_KM || drivingMs >= MIN_TRIP_DRIVE_DURATION_MS

        /** Climb and descent over (gear, altitude) rows, ignoring P and steps within the noise band. */
        fun replayAscentDescent(rows: List<Pair<Int?, Double?>>): Pair<Double, Double> {
            var ascent = 0.0
            var descent = 0.0
            var previous: Double? = null
            for ((gear, altitude) in rows) {
                if (gear == null || gear == PropIds.GEAR_PARK || altitude == null) continue
                if (previous != null) {
                    val delta = altitude - previous
                    if (delta > ALTITUDE_NOISE_M) ascent += delta else if (delta < -ALTITUDE_NOISE_M) descent += -delta
                }
                previous = altitude
            }
            return ascent to descent
        }
    }
}
