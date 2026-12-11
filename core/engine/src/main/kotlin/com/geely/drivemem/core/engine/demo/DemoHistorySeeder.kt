package com.geely.drivemem.core.engine.demo

import android.content.Context
import android.util.Log
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.ImmediateCarDbWriter
import com.geely.drivemem.core.engine.DriveEngine
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.CarThread
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.car.Telemetry
import com.geely.drivemem.core.engine.sensors.EnergyIntegrator
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.engine.sensors.NoBatteryPowerSource
import com.geely.drivemem.core.engine.sensors.TelemetryRollup
import com.geely.drivemem.core.engine.sensors.TelemetrySampler
import com.geely.drivemem.core.engine.state.CarState
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.engine.state.ParkSession
import com.geely.drivemem.core.engine.state.ParkingState
import com.geely.drivemem.core.engine.state.TripSession
import java.util.Calendar
import kotlin.random.Random

/**
 * Preview builds only: fills car.db with about a month of drives and charges by running the
 * real engine over a simulated car on a fast virtual clock, so Daily, Charging, Trends and Home
 * show realistic data on an emulator. Runs once (a flag in its own prefs file).
 */
class DemoHistorySeeder(
    private val context: Context,
    private val db: CarDb,
    private val days: Int = 30,
    private val nowMs: Long = System.currentTimeMillis(),
) {
    /** The simulated car at the end of the history (odometer, battery), to continue from. */
    lateinit var car: DemoCarPropertySource
        private set

    fun alreadySeeded(): Boolean = flags().getBoolean(KEY_DONE, false)

    fun seed() {
        val started = System.currentTimeMillis()
        val rnd = Random(2026)
        val start = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -days)
            set(Calendar.HOUR_OF_DAY, 6)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val clock = VirtualClock(start)
        val thread = VirtualCarThread(clock)
        val sim = DemoCarPropertySource().apply {
            setSoc(80f)
            setAc(true)
        }
        car = sim
        val prefs = context.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
        val gps = object : GpsReader {
            override fun altitudeM(): Double? = null
        }
        val carState = CarState()
        val energy = EnergyIntegrator(clock, carState)
        val bus = EntityBus()
        val actor = CarActor(sim, thread, bus, clock, Telemetry(energy, NoBatteryPowerSource))
        val writer = ImmediateCarDbWriter
        val rollup = TelemetryRollup(db, writer, prefs, clock)
        val engine = DriveEngine(
            thread,
            actor,
            rollup,
            ChargeSession(actor, bus, db, writer, prefs, clock, carState),
            TelemetrySampler(actor, bus, db, writer, clock, gps, NoBatteryPowerSource),
            TripSession(actor, bus, db, writer, prefs, clock, carState, energy, gps),
            ParkSession(db, writer, clock, carState),
            ParkingState(actor, bus, prefs, clock, carState),
            energy,
        )
        engine.start()
        thread.advanceBy(30_000)

        fun runFor(ms: Long, stepMs: Long = 20_000) {
            var left = ms
            while (left > 0) {
                val s = minOf(stepMs, left)
                sim.step(s / 1000.0)
                thread.advanceBy(s)
                left -= s
            }
        }

        fun idleUntil(hour: Int, minute: Int) {
            val target = Calendar.getInstance().apply {
                timeInMillis = clock.wallMs()
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                if (timeInMillis <= clock.wallMs()) add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            // Like a sleeping head unit: jump, then let overdue work run once.
            thread.jumpTo(target)
            thread.advanceBy(10_000)
        }

        fun drive(minutes: Int, kmh: Float) {
            sim.setGear(DemoCarPropertySource.GEAR_D)
            thread.advanceBy(4_000)
            sim.setSpeed(kmh)
            runFor(minutes * 60_000L)
            sim.setSpeed(0f)
            thread.advanceBy(4_000)
            sim.setGear(PropIds.GEAR_PARK)
            runFor(TripSession.PARK_GRACE_PERIOD_MS + 20_000)
        }

        fun charge(mode: DemoCarPropertySource.ChargeMode, maxMinutes: Int, untilSoc: Float) {
            sim.setCharging(mode)
            var minutes = 0
            while (sim.soc < untilSoc && minutes < maxMinutes) {
                runFor(60_000, stepMs = 20_000)
                minutes++
            }
            sim.setCharging(DemoCarPropertySource.ChargeMode.Off)
            runFor(ChargeSession.CHARGE_GRACE_PERIOD_MS + 20_000)
        }

        for (day in 0 until days) {
            idleUntil(7, 20 + rnd.nextInt(25))
            val weekend = Calendar.getInstance().apply { timeInMillis = clock.wallMs() }.get(Calendar.DAY_OF_WEEK).let { it == Calendar.SATURDAY || it == Calendar.SUNDAY }
            if (!weekend || rnd.nextBoolean()) drive(18 + rnd.nextInt(22), 32f + rnd.nextInt(25))
            if (rnd.nextInt(3) == 0) {
                idleUntil(12, rnd.nextInt(40))
                drive(8 + rnd.nextInt(12), 28f + rnd.nextInt(15))
            }
            idleUntil(17, 15 + rnd.nextInt(40))
            drive(20 + rnd.nextInt(25), 30f + rnd.nextInt(25))
            if (weekend && sim.soc < 55f) {
                // A fast charge on the way somewhere.
                charge(DemoCarPropertySource.ChargeMode.Dc, 40, 85f)
            } else if (sim.soc < 50f) {
                idleUntil(21, rnd.nextInt(50))
                charge(DemoCarPropertySource.ChargeMode.Ac, 8 * 60, if (rnd.nextInt(4) == 0) 100f else 90f)
            }
        }
        // Today's morning drive, then hand over at the real "now".
        if (clock.wallMs() < nowMs) thread.jumpTo(nowMs - 60_000)
        thread.advanceBy(10_000)
        // Day totals for every finished day (the live engine also does this when it starts).
        runCatching { rollup.runIfDue() }.onFailure { Log.w(TAG, "rollup failed", it) }

        // Prices for the AC sessions, like a person who entered them (5,500 đ/kWh).
        runCatching { db.db().execSQL("UPDATE charge_session SET cost = ROUND(kwh * 5500) WHERE cost IS NULL AND max_charge_v < 300") }
        flags().edit().putBoolean(KEY_DONE, true).apply()
        Log.i(TAG, "seeded $days days in ${System.currentTimeMillis() - started} ms")
    }

    private fun flags() = context.getSharedPreferences(FLAGS, Context.MODE_PRIVATE)

    private companion object {
        const val TAG = "DA-Demo"
        const val FLAGS = "demo_prefs"
        const val ENGINE_PREFS = "demo_seed_engine"
        const val KEY_DONE = "history_seeded"
    }
}

/** Wall and monotonic time that only move when told to. */
internal class VirtualClock(private var wall: Long, private var mono: Long = 1_000_000L) : EngineClock {
    override fun wallMs() = wall
    override fun elapsedMs() = mono
    fun advance(ms: Long) {
        wall += ms
        mono += ms
    }
}

/** Single-threaded task queue on [VirtualClock]; nothing runs unless advanced. */
internal class VirtualCarThread(private val clock: VirtualClock) : CarThread {
    private class Task(val at: Long, val seq: Long, val task: Runnable)

    private val queue = java.util.PriorityQueue<Task>(compareBy<Task>({ it.at }, { it.seq }))
    private var seq = 0L

    override fun post(task: Runnable) = postDelayed(task, 0)

    override fun postDelayed(task: Runnable, delayMs: Long) {
        queue += Task(clock.elapsedMs() + delayMs, seq++, task)
    }

    override fun cancel(task: Runnable) {
        queue.removeAll { it.task === task }
    }

    private fun runDue() {
        while (true) {
            val next = queue.peek() ?: return
            if (next.at > clock.elapsedMs()) return
            queue.poll()
            next.task.run()
        }
    }

    fun advanceBy(ms: Long) {
        val end = clock.elapsedMs() + ms
        runDue()
        while (true) {
            val next = queue.peek() ?: break
            if (next.at > end) break
            clock.advance(next.at - clock.elapsedMs())
            runDue()
        }
        clock.advance(end - clock.elapsedMs())
        runDue()
    }

    /** Skips time without running what would have been due in between (a sleeping device). */
    fun jumpTo(wallMs: Long) {
        val delta = wallMs - clock.wallMs()
        if (delta <= 0) return
        // Re-time the pending tasks to "now + their remaining delay" so the gap is skipped.
        val pending = queue.toList()
        queue.clear()
        val nowMono = clock.elapsedMs()
        clock.advance(delta)
        pending.forEach { queue += Task(clock.elapsedMs() + (it.at - nowMono).coerceAtLeast(0), it.seq, it.task) }
        runDue()
    }
}
