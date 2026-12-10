package com.geely.drivemem.core.engine.car

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the car connection and the engine's key/value state, on one [CarThread].
 *
 * Every 30 s it reads the telemetry snapshot and publishes "telemetry.tick" (plus one
 * "telemetry.<field>" key per field). Faster polls keep charging and outside temperature
 * fresh, "car.is_charging" is derived from them, and the gear is watched by callback.
 * Port of the smali car/CarActor without the control/ambient/CarPlay parts.
 */
@Singleton
class CarActor @Inject constructor(
    private val car: CarPropertySource,
    private val thread: CarThread,
    private val bus: EntityBus,
    private val clock: EngineClock,
    private val telemetry: Telemetry,
) {
    fun interface Poller {
        fun poll(car: CarPropertySource): Reading
    }

    private class PollEntry(val key: String, val intervalMs: Long, val poller: Poller) {
        @Volatile var lastRunMs = -1L
    }

    private class DeriveEntry(val key: String, val deps: List<String>, val fn: (List<Reading>) -> Reading)

    private val state = ConcurrentHashMap<String, Reading>()
    private val polls = CopyOnWriteArrayList<PollEntry>()
    private val derivations = CopyOnWriteArrayList<DeriveEntry>()
    @Volatile private var lastTelemetryMs = -1L
    @Volatile private var masterTickMs = TICK_INTERVAL_MS
    @Volatile private var started = false
    private val tickTask = Runnable { tick() }

    /** Starts the tick loop and the standard polls. Safe to call more than once. */
    fun start() {
        if (started) return
        started = true
        thread.post(tickTask)
        registerPoll(CHARGE_A, 2_000) { c ->
            c.readFloat(PropIds.CHARGE_WORK_CURRENT, 0)?.let { Reading.ok(it) } ?: Reading.error("no reading")
        }
        registerPoll(PLUG_CONNECTED, 2_000) { c ->
            c.readInt(PropIds.PLUG_CONNECTED, 0)?.let { Reading.ok(if (it != 0) 1 else 0) } ?: Reading.error("no reading")
        }
        deriveFrom(IS_CHARGING, listOf(CHARGE_A, PLUG_CONNECTED)) { (a, plug) -> deriveIsCharging(a, plug) }
        registerPoll(OUTSIDE_TEMP, 15_000) { c ->
            c.readOutsideTempC()?.let { Reading.ok(it) } ?: Reading.error("read failed")
        }
    }

    fun get(key: String): Reading = state[key] ?: Reading.NOT_AVAILABLE

    fun runOnCarThread(task: Runnable) = thread.post(task)
    fun runOnCarThreadDelayed(task: Runnable, delayMs: Long) = thread.postDelayed(task, delayMs)
    fun cancelOnCarThread(task: Runnable) = thread.cancel(task)

    fun registerPoll(key: String, intervalMs: Long, poller: Poller) {
        thread.post {
            polls.removeAll { it.key == key }
            val entry = PollEntry(key, intervalMs, poller)
            polls.add(entry)
            recomputeMasterTick()
            ensureConnected()
            entry.lastRunMs = clock.elapsedMs()
            ingest(key, runPoll(poller))
        }
    }

    fun deriveFrom(key: String, deps: List<String>, fn: (List<Reading>) -> Reading) {
        thread.post {
            derivations.removeAll { it.key == key }
            val entry = DeriveEntry(key, deps, fn)
            derivations.add(entry)
            recompute(entry)
        }
    }

    private fun runPoll(poller: Poller): Reading = try {
        poller.poll(car)
    } catch (t: Throwable) {
        Reading.error(t.toString())
    }

    private fun recomputeMasterTick() {
        masterTickMs = polls.minOfOrNull { it.intervalMs }?.coerceAtMost(TICK_INTERVAL_MS) ?: TICK_INTERVAL_MS
    }

    private fun tick() {
        try {
            ensureConnected()
            val now = clock.elapsedMs()
            if (lastTelemetryMs < 0 || now - lastTelemetryMs >= TICK_INTERVAL_MS) {
                lastTelemetryMs = now
                val map = telemetry.tick(car, get(IS_CHARGING).asCharging())
                if (map.isNotEmpty()) {
                    for ((k, v) in map) ingest("telemetry.$k", Reading.ok(v))
                    val reading = Reading.ok(map)
                    state[TICK] = reading
                    bus.publish(TICK, reading)
                }
            }
            for (entry in polls) {
                if (entry.lastRunMs < 0 || now - entry.lastRunMs >= entry.intervalMs) {
                    entry.lastRunMs = now
                    ingest(entry.key, runPoll(entry.poller))
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "car actor tick: $t")
        }
        thread.postDelayed(tickTask, masterTickMs)
    }

    private fun ingest(key: String, reading: Reading) {
        val previous = state[key] ?: Reading.LOADING
        state[key] = reading
        if (!sameReading(previous, reading)) bus.publish(key, reading)
        for (entry in derivations) {
            if (key in entry.deps) recompute(entry)
        }
    }

    private fun recompute(entry: DeriveEntry) {
        val reading = try {
            entry.fn(entry.deps.map(::get))
        } catch (t: Throwable) {
            Reading.error(t.toString())
        }
        ingest(entry.key, reading)
    }

    private fun ensureConnected() {
        if (car.isReady || !car.connect()) return
        watchRaw(GEAR, PropIds.GEAR, 0)
    }

    /** Publishes [key] whenever [prop] changes on [area]; seeds it with a direct read. */
    private fun watchRaw(key: String, prop: Int, area: Int) {
        val ok = car.watch(
            prop,
            object : CarPropertySource.PropertyListener {
                override fun onChange(areaId: Int, value: Any?) {
                    if (areaId != area) return
                    thread.post { ingest(key, Reading.ok(value)) }
                }

                override fun onError(propId: Int, areaId: Int) {
                    if (areaId != area) return
                    thread.post { ingest(key, Reading.error("prop $propId area $areaId")) }
                }
            },
        )
        if (!ok) {
            ingest(key, Reading.error("watch failed"))
            return
        }
        car.readInt(prop, area)?.let { ingest(key, Reading.ok(it)) }
    }

    companion object {
        const val TAG = "DriveMem"
        const val TICK_INTERVAL_MS = 30_000L

        const val TICK = "telemetry.tick"
        const val CHARGE_A = "car.charge_a"
        const val PLUG_CONNECTED = "car.plug_connected"
        const val IS_CHARGING = "car.is_charging"
        const val OUTSIDE_TEMP = "telemetry.outside_temp"
        const val GEAR = "car.gear"
        const val ODOMETER = "telemetry.odometer"
        const val BATTERY = "telemetry.battery"

        /** Charging = current above 0.5 A with the plug in. */
        fun deriveIsCharging(chargeA: Reading, plug: Reading): Reading {
            val a = chargeA.value
            if (chargeA.isOk && a is Number) {
                val plugged = plug.isOk && plug.value is Number && (plug.value as Number).toInt() != 0
                return Reading.ok(if (a.toFloat() > 0.5f && plugged) 1 else 0)
            }
            return if (chargeA.status == Reading.Status.ERROR) chargeA else Reading.error("no charge_a reading")
        }

        /** Equality used to suppress duplicate publishes (epsilon was always 0 in 1.7.5). */
        internal fun sameReading(a: Reading, b: Reading): Boolean {
            if (a.status != b.status) return false
            return when (a.status) {
                Reading.Status.ERROR -> a.error == b.error
                Reading.Status.OK -> a.value == b.value
                else -> true
            }
        }
    }
}
