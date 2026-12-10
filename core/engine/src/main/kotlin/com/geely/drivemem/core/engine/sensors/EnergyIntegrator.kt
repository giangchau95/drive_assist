package com.geely.drivemem.core.engine.sensors

import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.state.CarState
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.max

/**
 * Integrates battery power readings into energy, per 30 s telemetry window and per trip
 * (trapezoids, split at the sign change between spending and regen). Port of the smali
 * sensors/EnergyIntegrator. Readings arrive through [onPowerReading].
 */
@Singleton
class EnergyIntegrator @Inject constructor(
    private val clock: EngineClock,
    private val carState: CarState,
) {
    /** True while a charge is flowing: set by ChargeSession (avoids a dependency cycle). */
    @Volatile var isCharging: () -> Boolean = { false }

    data class WindowSnapshot(
        val instantPowerKw: Double?,
        val instantPowerSpentKw: Double?,
        val instantPowerRegenKw: Double?,
        val spentKwh: Double,
        val regenKwh: Double,
        val netKwh: Double,
        val sampleCount: Int,
        val avgPowerKw: Double,
    )

    data class TripSnapshot(val spentKwh: Double, val regenKwh: Double, val netKwh: Double, val sampleCount: Int)

    private val lock = Any()
    private var lastPowerKw: Double? = null
    private var lastSampleMonoMs = 0L
    private var windowSpent = 0.0
    private var windowRegen = 0.0
    private var windowNet = 0.0
    private var windowSamples = 0
    private var windowStartMonoMs = 0L
    private var tripActive = false
    private var tripSpent = 0.0
    private var tripRegen = 0.0
    private var tripNet = 0.0
    private var tripSamples = 0

    fun start() {
        synchronized(lock) { windowStartMonoMs = clock.elapsedMs() }
    }

    /** The power source lost its connection: do not bridge the gap. */
    fun onPowerSourceDisconnected() {
        synchronized(lock) {
            lastSampleMonoMs = 0
            lastPowerKw = null
        }
    }

    fun onPowerReading(monoMs: Long, powerKw: Double) {
        synchronized(lock) {
            if (carState.isParked && isCharging()) {
                lastSampleMonoMs = 0
                lastPowerKw = null
                return
            }
            val previous = lastPowerKw
            if (lastSampleMonoMs > 0 && previous != null) {
                val dt = monoMs - lastSampleMonoMs
                if (dt in 1..MAX_GAP_MS) {
                    val hours = dt / 3_600_000.0
                    var spent = 0.0
                    var regen = 0.0
                    if (previous >= 0.0 && powerKw >= 0.0) {
                        spent = (previous + powerKw) / 2.0 * hours
                    } else if (previous > 0.0 || powerKw > 0.0) {
                        val span = abs(powerKw - previous)
                        if (span > 0.0) {
                            val share = abs(previous) / span
                            val first = hours * share
                            val second = hours * (1.0 - share)
                            if (previous > 0.0) {
                                spent = previous / 2.0 * first
                                regen = -powerKw / 2.0 * second
                            } else {
                                regen = -previous / 2.0 * first
                                spent = powerKw / 2.0 * second
                            }
                        }
                    } else {
                        regen = (-previous - powerKw) / 2.0 * hours
                    }
                    val net = spent - regen
                    windowSpent += spent
                    windowRegen += regen
                    windowNet += net
                    windowSamples++
                    if (tripActive && !carState.isParked) {
                        tripSpent += spent
                        tripRegen += regen
                        tripNet += net
                        tripSamples++
                    }
                }
            }
            lastSampleMonoMs = monoMs
            lastPowerKw = powerKw
        }
    }

    /** Returns the energy since the last call and starts a new window. */
    fun drainWindow(estimatePowerKw: Float?, nowMono: Long = clock.elapsedMs()): WindowSnapshot = synchronized(lock) {
        val windowMs = (if (windowStartMonoMs > 0) nowMono - windowStartMonoMs else WINDOW_MS)
            .let { if (it > 0) it else WINDOW_MS }
        val instant = lastPowerKw ?: estimatePowerKw?.toDouble()
        var spent = windowSpent
        var regen = windowRegen
        var net = windowNet
        var samples = windowSamples
        val last = lastPowerKw
        val hours = windowMs / 3_600_000.0
        if (samples == 0 && last != null && nowMono >= lastSampleMonoMs && nowMono - lastSampleMonoMs <= MAX_GAP_MS) {
            // One fresh reading but no pair yet: hold it over the window.
            spent = max(0.0, last) * hours
            regen = max(0.0, -last) * hours
            net = spent - regen
            samples = 1
        } else if (samples == 0 && estimatePowerKw != null && windowMs <= 40_000) {
            val p = estimatePowerKw.toDouble()
            spent = max(0.0, p) * hours
            regen = max(0.0, -p) * hours
            net = spent - regen
        }
        val avg = if (hours > 0.0) net / hours else instant ?: 0.0
        val snapshot = WindowSnapshot(
            instantPowerKw = instant,
            instantPowerSpentKw = instant?.let { max(0.0, it) },
            instantPowerRegenKw = instant?.let { max(0.0, -it) },
            spentKwh = spent,
            regenKwh = regen,
            netKwh = net,
            sampleCount = samples,
            avgPowerKw = avg,
        )
        windowSpent = 0.0
        windowRegen = 0.0
        windowNet = 0.0
        windowSamples = 0
        windowStartMonoMs = nowMono
        snapshot
    }

    fun startTrip() = synchronized(lock) {
        tripActive = true
        tripSpent = 0.0
        tripRegen = 0.0
        tripNet = 0.0
        tripSamples = 0
    }

    fun seedTrip(spentKwh: Double, regenKwh: Double, netKwh: Double) = synchronized(lock) {
        tripSpent += spentKwh
        tripRegen += regenKwh
        tripNet += netKwh
    }

    fun endTrip(): TripSnapshot = synchronized(lock) {
        tripActive = false
        TripSnapshot(tripSpent, tripRegen, tripNet, tripSamples)
    }

    fun currentTrip(): TripSnapshot = synchronized(lock) { TripSnapshot(tripSpent, tripRegen, tripNet, tripSamples) }

    companion object {
        const val MAX_GAP_MS = 10_000L
        private const val WINDOW_MS = 30_000L
    }
}
