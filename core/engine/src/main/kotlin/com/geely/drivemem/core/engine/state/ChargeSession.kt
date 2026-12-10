package com.geely.drivemem.core.engine.state

import android.content.ContentValues
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.CarDbWriter
import com.geely.drivemem.core.database.readChargeSamples
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.car.Reading
import com.geely.drivemem.core.engine.car.asCharging
import com.geely.drivemem.core.engine.di.MainPrefs
import com.geely.drivemem.core.model.ChargeLive
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.energy.ChargeReplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Detects charge sessions from "car.is_charging" and integrates A × V of each 30 s tick.
 *
 * A stop opens a 180 s grace: a restart inside it continues the same session (same row).
 * Energy after the battery has shown 100 % for 10 min is not counted. A session shorter than
 * 60 s and 0.05 kWh is dropped. The open session is mirrored into the "drivemem" prefs
 * (charge_open_* keys) so a process restart resumes it. Port of the smali state/ChargeSession;
 * all methods run on the car thread.
 */
@Singleton
class ChargeSession @Inject constructor(
    private val actor: CarActor,
    private val bus: EntityBus,
    private val db: CarDb,
    private val writer: CarDbWriter,
    @MainPrefs private val prefs: SharedPreferences,
    private val clock: EngineClock,
    private val carState: CarState,
) {
    private var subscribed = false
    private var startWallMs = 0L
    private var pauseWallMs = 0L
    private var lastSampleMonoMs = 0L
    private var startSampleId = -1L
    private var fullSinceMonoMs = 0L
    private var socStart = -1
    private var socEnd = -1
    private var whAccum = 0.0
    private var maxChargeV = Double.NaN
    private var odoStart = -1.0
    private var sampleCount = 0
    private var currentSessionRowId = -1L
    private var currentCost: Double? = null
    private var graceTask: Runnable? = null

    @Volatile var isCharging: Boolean = false
        private set

    @Volatile var isSessionActive: Boolean = false
        private set

    val isGraceScheduled: Boolean get() = graceTask != null

    private val _live = MutableStateFlow<ChargeLive?>(null)

    /** The open session, or null when idle. */
    val live: StateFlow<ChargeLive?> = _live.asStateFlow()

    fun start() {
        if (subscribed) return
        subscribed = true
        recoverOpenSession()
        bus.subscribe(CarActor.IS_CHARGING) { _, reading ->
            val value = reading.value
            if (reading.isOk && value is Int) onChargingEdge(value == 1)
        }
        bus.subscribe(CarActor.TICK) { _, reading ->
            @Suppress("UNCHECKED_CAST")
            if (reading.isOk) onTelemetryTick(reading.value as Map<String, Any>)
        }
        carState.addListener { parked -> if (!parked) onParkExit() }
    }

    fun onParkExit() {
        if (graceTask != null || (isSessionActive && !isCharging)) {
            Log.i(TAG, "chargesession: car shifted out of Park during pause — finalizing session immediately")
            finalizeGracePeriod()
        } else if (isSessionActive && isCharging) {
            Log.i(TAG, "chargesession: car shifted out of Park while charging — finalizing session immediately")
            isCharging = false
            pauseWallMs = clock.wallMs()
            commitOrUpdateSession(pauseWallMs)
            finalizeGracePeriod()
        }
    }

    fun onChargingEdge(charging: Boolean, nowWall: Long = clock.wallMs(), nowMono: Long = clock.elapsedMs()) {
        if (charging == isCharging) return
        if (charging) {
            val grace = graceTask
            if (grace != null || (isSessionActive && currentSessionRowId > 0)) {
                grace?.let(actor::cancelOnCarThread)
                graceTask = null
                pauseWallMs = 0
                lastSampleMonoMs = nowMono
                isCharging = true
                isSessionActive = true
                persistOpenSession()
                Log.i(TAG, "chargesession: charge resumed within grace period, merging into session id=$currentSessionRowId")
                publishLive()
                return
            }
            startWallMs = nowWall
            pauseWallMs = 0
            startSampleId = db.latestSampleId()
            lastSampleMonoMs = nowMono
            val battery = actor.get(CarActor.BATTERY)
            val soc = if (battery.isOk) (battery.value as? Int) ?: -1 else -1
            socStart = soc
            socEnd = soc
            whAccum = 0.0
            fullSinceMonoMs = 0
            maxChargeV = Double.NaN
            sampleCount = 0
            odoStart = -1.0
            currentSessionRowId = -1
            currentCost = null
            isCharging = true
            isSessionActive = true
            persistOpenSession()
            publishLive()
            return
        }
        isCharging = false
        pauseWallMs = nowWall
        if (isQualified(whAccum / 1000.0, maxOf(0L, nowWall - startWallMs))) {
            commitOrUpdateSession(pauseWallMs)
        }
        graceTask?.let(actor::cancelOnCarThread)
        val task = Runnable { finalizeGracePeriod() }
        graceTask = task
        actor.runOnCarThreadDelayed(task, CHARGE_GRACE_PERIOD_MS)
        persistOpenSession()
        publishLive()
        Log.i(TAG, "chargesession: charge stopped, 180s grace period started")
    }

    fun onTelemetryTick(map: Map<String, Any>, nowMono: Long = clock.elapsedMs()) {
        val charging = actor.get(CarActor.IS_CHARGING).asCharging()
        if (charging != null && charging != isCharging) onChargingEdge(charging)
        if (!isCharging) return
        val battery = asInt(map["battery"])
        val amps = asFloat(map["charge_a"])
        val volts = asFloat(map["charge_v"])
        val odo = asFloat(map["odometer"])
        if (battery != null) socEnd = battery
        if (battery != null && battery >= 100) {
            if (fullSinceMonoMs == 0L) fullSinceMonoMs = nowMono
        } else if (battery != null) {
            fullSinceMonoMs = 0
        }
        val inFullTail = fullSinceMonoMs != 0L && nowMono - fullSinceMonoMs > ChargeReplay.FULL_TAIL_MS
        if (odoStart < 0.0 && odo != null) odoStart = odo.toDouble()
        if (volts != null && volts > 0f && (maxChargeV.isNaN() || volts > maxChargeV)) maxChargeV = volts.toDouble()
        if (amps != null && volts != null && lastSampleMonoMs != 0L && !inFullTail) {
            whAccum += (amps * volts).toDouble() * ((nowMono - lastSampleMonoMs) / 3_600_000.0)
            sampleCount++
        }
        lastSampleMonoMs = nowMono
        persistOpenSession()
        publishLive()
    }

    fun finalizeGracePeriod() {
        graceTask?.let(actor::cancelOnCarThread)
        graceTask = null
        if (!isSessionActive) return
        val endMs = if (pauseWallMs > 0) pauseWallMs else clock.wallMs()
        val durationMs = maxOf(0L, endMs - startWallMs)
        val kwh = whAccum / 1000.0
        if (isQualified(kwh, durationMs)) {
            if (currentSessionRowId <= 0) commitOrUpdateSession(endMs)
            Log.i(TAG, "chargesession: grace period expired, session finalized id=$currentSessionRowId")
        } else {
            Log.i(
                TAG,
                String.format(
                    Locale.US,
                    "Charge discarded (below 0.05 kWh / 60s threshold): kwh=%.3f, duration=%.1fs",
                    kwh,
                    durationMs / 1000.0,
                ),
            )
        }
        clearOpenSession()
        resetSessionState()
        publishLive()
    }

    /**
     * Stores a cost typed by the user (ChargeCostDialog), re-sums the day in daily_stat and
     * publishes [COST_UPDATED]. Safe from any thread; the open session keeps it for its next write.
     */
    fun updateCost(id: Long, cost: Double) {
        actor.runOnCarThread {
            if (id == currentSessionRowId) {
                currentCost = cost
                persistOpenSession()
            }
        }
        writer.write {
            try {
                db.db().update("charge_session", ContentValues().apply { put("cost", cost) }, "id = ?", arrayOf(id.toString()))
                db.db().execSQL(RESUM_DAY_COST_SQL, arrayOf<Any>(id))
                actor.runOnCarThread { bus.publish(COST_UPDATED, Reading.ok(id)) }
            } catch (t: Throwable) {
                Log.w(TAG, "chargesession updateCost: $t")
            }
        }
    }

    /** Hides a session from the "charge completed" prompt (kept for parity with 1.7.5). */
    fun dismissSession(id: Long) {
        writer.write {
            try {
                db.db().update("charge_session", ContentValues().apply { put("dismissed", 1) }, "id = ?", arrayOf(id.toString()))
                actor.runOnCarThread { bus.publish(DISMISSED, Reading.ok(id)) }
            } catch (t: Throwable) {
                Log.w(TAG, "chargesession dismissSession: $t")
            }
        }
    }

    /** Estimated time to 100 % at the average power so far, or null. */
    fun estimateRemainingMs(soc: Int, elapsedMs: Long): Long? {
        if (soc >= 100) return 0
        if (whAccum <= 0.0 || elapsedMs <= 0) return null
        val watts = whAccum / (elapsedMs / 3_600_000.0)
        if (watts <= 0.0) return null
        return ((100 - soc) / 100.0 * CAPACITY_WH / watts * 3_600_000.0).toLong()
    }

    private data class Snapshot(
        val rowId: Long,
        val startWallMs: Long,
        val endWallMs: Long,
        val startSampleId: Long,
        val socStart: Int,
        val socEnd: Int,
        val kwh: Double,
        val avgPowerW: Double,
        val maxChargeV: Double,
        val samples: Int,
        val odoStart: Double,
        val cost: Double?,
    ) {
        fun toSummary(id: Long) = ChargeSummary(
            id, startWallMs, endWallMs, socStart, socEnd, kwh, avgPowerW, maxChargeV, samples, odoStart, cost, false,
        )
    }

    private fun captureSnapshot(endMs: Long): Snapshot {
        val hours = maxOf(0L, endMs - startWallMs) / 3_600_000.0
        return Snapshot(
            currentSessionRowId, startWallMs, endMs, startSampleId, socStart, socEnd, whAccum / 1000.0,
            if (hours > 0.0) whAccum / hours else 0.0, maxChargeV, sampleCount, odoStart, currentCost,
        )
    }

    private fun commitOrUpdateSession(endMs: Long) {
        val snap = captureSnapshot(endMs)
        val endSampleId = db.latestSampleId()
        writer.write {
            try {
                val values = ContentValues().apply {
                    put("start_ms", snap.startWallMs)
                    put("end_ms", snap.endWallMs)
                    put("start_sample_id", snap.startSampleId)
                    put("end_sample_id", endSampleId)
                    put("soc_start", snap.socStart)
                    put("soc_end", snap.socEnd)
                    put("kwh", snap.kwh)
                    put("avg_power_w", snap.avgPowerW)
                    if (!snap.maxChargeV.isNaN()) put("max_charge_v", snap.maxChargeV)
                    put("samples", snap.samples)
                    if (snap.odoStart >= 0.0) put("odo_start_km", snap.odoStart)
                    put("dismissed", 0)
                    snap.cost?.let { put("cost", it) }
                }
                val sqlite = db.db()
                val id = if (snap.rowId <= 0) {
                    sqlite.insert("charge_session", null, values)
                } else {
                    sqlite.update("charge_session", values, "id = ?", arrayOf(snap.rowId.toString()))
                    snap.rowId
                }
                val summary = snap.toSummary(id)
                val stop = ContentValues().apply {
                    put("session_id", id)
                    put("occurred_ms", snap.endWallMs)
                    put("soc", snap.socEnd)
                    put("kwh", snap.kwh)
                }
                sqlite.insertWithOnConflict("charge_stop_event", null, stop, SQLiteDatabase.CONFLICT_IGNORE)
                actor.runOnCarThread {
                    if (currentSessionRowId <= 0 && isSessionActive) {
                        currentSessionRowId = id
                        persistOpenSession()
                        publishLive()
                    }
                    bus.publish(COMPLETED, Reading.ok(summary))
                }
            } catch (t: Throwable) {
                Log.w(TAG, "chargesession commitOrUpdateSession: $t")
            }
        }
    }

    private fun resetSessionState() {
        isSessionActive = false
        isCharging = false
        graceTask = null
        startWallMs = 0
        pauseWallMs = 0
        lastSampleMonoMs = 0
        startSampleId = -1
        socStart = -1
        socEnd = -1
        whAccum = 0.0
        fullSinceMonoMs = 0
        maxChargeV = Double.NaN
        sampleCount = 0
        odoStart = -1.0
        currentSessionRowId = -1
        currentCost = null
    }

    private fun publishLive() {
        _live.value = if (isSessionActive) {
            ChargeLive(currentSessionRowId, socStart, socEnd, startWallMs, whAccum / 1000.0, isCharging)
        } else {
            null
        }
    }

    // --- process-restart recovery (prefs keys shared with the smali build) ---

    private fun recoverOpenSession() {
        try {
            recoverFromPreferences()
        } catch (t: Throwable) {
            Log.w(TAG, "chargesession recovery: failed, continuing without it: $t")
        }
    }

    internal fun recoverFromPreferences(): Boolean {
        val start = prefs.getLong(K_START_MS, -1L)
        if (start <= 0) return false
        val soc0 = prefs.getInt(K_START_SOC, -1)
        socEnd = prefs.getInt(K_SOC_END, soc0)
        socStart = soc0
        startSampleId = prefs.getLong(K_START_SAMPLE_ID, -1L)
        whAccum = Double.fromBits(prefs.getLong(K_WH_ACCUM, 0L))
        currentSessionRowId = prefs.getLong(K_ROW_ID, -1L)
        odoStart = Double.fromBits(prefs.getLong(K_ODO_START, (-1.0).toRawBits()))
        maxChargeV = Double.fromBits(prefs.getLong(K_MAX_V, Double.NaN.toRawBits()))
        sampleCount = prefs.getInt(K_SAMPLE_COUNT, 0)
        val cost = prefs.getFloat(K_COST, -1f)
        currentCost = if (cost >= 0f) cost.toDouble() else null
        isSessionActive = true
        startWallMs = start
        lastSampleMonoMs = clock.elapsedMs()
        if (actor.get(CarActor.IS_CHARGING).asCharging() == true) {
            isCharging = true
            pauseWallMs = 0
            graceTask = null
        } else {
            isCharging = false
            pauseWallMs = clock.wallMs()
            graceTask?.let(actor::cancelOnCarThread)
            val task = Runnable { finalizeGracePeriod() }
            graceTask = task
            actor.runOnCarThreadDelayed(task, CHARGE_GRACE_PERIOD_MS)
        }
        if (startSampleId >= 0) {
            try {
                replaySamplesFromDb(startSampleId)
            } catch (t: Throwable) {
                Log.w(TAG, "charge recovery: replay telemetry failed: $t")
            }
        }
        Log.i(
            TAG,
            String.format(
                Locale.US,
                "charge recovery: restored open session from %d (wh=%.1f, socStart=%d, socEnd=%d, rowId=%d)",
                startWallMs, whAccum, socStart, socEnd, currentSessionRowId,
            ),
        )
        publishLive()
        return true
    }

    private fun replaySamplesFromDb(fromId: Long) {
        val latest = db.latestSampleId()
        if (latest < fromId) return
        val result = ChargeReplay.replay(db.db().readChargeSamples(fromId, latest), whAccum, sampleCount, maxChargeV, socEnd)
        whAccum = result.wh
        sampleCount = result.samples
        maxChargeV = result.maxChargeV
        socEnd = result.socEnd
    }

    private fun persistOpenSession() {
        prefs.edit()
            .putLong(K_START_MS, startWallMs)
            .putInt(K_START_SOC, socStart)
            .putInt(K_SOC_END, socEnd)
            .putLong(K_START_SAMPLE_ID, startSampleId)
            .putLong(K_WH_ACCUM, whAccum.toRawBits())
            .putLong(K_ROW_ID, currentSessionRowId)
            .putLong(K_ODO_START, odoStart.toRawBits())
            .putLong(K_MAX_V, maxChargeV.toRawBits())
            .putInt(K_SAMPLE_COUNT, sampleCount)
            .putFloat(K_COST, currentCost?.toFloat() ?: -1f)
            .apply()
    }

    private fun clearOpenSession() {
        prefs.edit().apply { ALL_KEYS.forEach(::remove) }.apply()
    }

    companion object {
        private const val TAG = "DriveMem"
        const val CHARGE_GRACE_PERIOD_MS = 180_000L
        const val MIN_CHARGE_DURATION_MS = 60_000L
        const val MIN_CHARGE_KWH = 0.05
        private const val CAPACITY_WH = 39_600.0

        const val COMPLETED = "charge.completed"
        const val COST_UPDATED = "charge.cost_updated"
        const val DISMISSED = "charge.dismissed"
        private const val RESUM_DAY_COST_SQL =
            "UPDATE daily_stat SET charge_cost = (  SELECT COALESCE(SUM(cost), 0) FROM charge_session   " +
                "WHERE date(charge_session.start_ms/1000,'unixepoch','localtime') = daily_stat.date) WHERE date IN (  " +
                "SELECT date(start_ms/1000,'unixepoch','localtime') FROM charge_session WHERE id = ?)"

        private const val K_START_MS = "charge_open_start_ms"
        private const val K_START_SOC = "charge_open_start_soc"
        private const val K_SOC_END = "charge_open_soc_end"
        private const val K_START_SAMPLE_ID = "charge_open_start_sample_id"
        private const val K_WH_ACCUM = "charge_open_wh_accum"
        private const val K_ROW_ID = "charge_open_row_id"
        private const val K_ODO_START = "charge_open_odo_start"
        private const val K_MAX_V = "charge_open_max_v"
        private const val K_SAMPLE_COUNT = "charge_open_sample_count"
        private const val K_COST = "charge_open_cost"
        private val ALL_KEYS = listOf(
            K_START_MS, K_START_SOC, K_SOC_END, K_START_SAMPLE_ID, K_WH_ACCUM, K_ROW_ID, K_ODO_START, K_MAX_V,
            K_SAMPLE_COUNT, K_COST,
        )

        fun isQualified(kwh: Double, durationMs: Long): Boolean =
            kwh >= MIN_CHARGE_KWH || durationMs >= MIN_CHARGE_DURATION_MS

        private fun asInt(value: Any?): Int? = when (value) {
            is Int -> value
            is Float -> Math.round(value)
            else -> null
        }

        private fun asFloat(value: Any?): Float? = when (value) {
            is Float -> value
            is Int -> value.toFloat()
            else -> null
        }
    }
}
