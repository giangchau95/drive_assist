package com.geely.drivemem.core.model.energy

/**
 * Accumulates driving energy from telemetry rows, overall and per speed band
 * (<40, <80, <120, >=120 km/h). Port of sensors/DrivingConsumption from the smali build.
 */
class DrivingConsumption {
    var measuredSamples: Long = 0
        private set
    var estimatedSamples: Long = 0
        private set
    var totalSpent: Double = 0.0
        private set
    var totalRegen: Double = 0.0
        private set
    val spent = DoubleArray(BANDS)
    val regen = DoubleArray(BANDS)
    val distance = DoubleArray(BANDS)

    private var previousOdo = Double.NaN
    private var previousLegacyTs = -1L

    fun energySource(): EnergySource = EnergySource.resolve(measuredSamples, estimatedSamples)

    /**
     * One telemetry row. NaN means NULL in the database. [energyMeasured] is the
     * energy_measured column (null when NULL).
     */
    fun add(
        tsMs: Long,
        odoKm: Double,
        speedKmh: Double,
        gear: Int?,
        isCharging: Boolean,
        spentKwh: Double,
        regenKwh: Double,
        instantPowerKw: Double,
        energyMeasured: Int? = null,
    ) {
        val driving = isDriving(gear, speedKmh, isCharging)
        var hasEnergy = spentKwh.isFinite() && regenKwh.isFinite()
        val legacyPower = !hasEnergy && instantPowerKw.isFinite()
        var rowSpent = spentKwh
        var rowRegen = regenKwh
        if (driving && legacyPower && previousLegacyTs >= 0) {
            val dt = tsMs - previousLegacyTs
            if (dt > 0 && dt <= LEGACY_MAX_GAP_MS) {
                val kwh = dt * instantPowerKw / 3_600_000.0
                rowSpent = maxOf(0.0, kwh)
                rowRegen = maxOf(0.0, -kwh)
                hasEnergy = true
            }
        }
        previousLegacyTs = if (driving && legacyPower) tsMs else -1L

        if (driving && hasEnergy) {
            totalSpent += rowSpent
            totalRegen += rowRegen
            val nonZero = rowSpent != 0.0 || rowRegen != 0.0
            if (energyMeasured != null && (energyMeasured != 0 || nonZero)) {
                if (energyMeasured != 0) measuredSamples++ else estimatedSamples++
            }
            if (speedKmh.isFinite() && speedKmh >= 0.0) {
                val band = when {
                    speedKmh < 40.0 -> 0
                    speedKmh < 80.0 -> 1
                    speedKmh < 120.0 -> 2
                    else -> 3
                }
                val delta = odoKm - previousOdo
                if (odoKm.isFinite() && odoKm > 0.0 && delta >= 0.0 && delta < 50.0) {
                    distance[band] += delta
                }
                spent[band] += rowSpent
                regen[band] += rowRegen
            }
        }
        if (odoKm.isFinite() && odoKm > 0.0) previousOdo = odoKm
    }

    companion object {
        const val BANDS = 4
        /** ChargeSession.MIN_CHARGE_DURATION_MS in the smali build (reused there as a gap limit). */
        private const val LEGACY_MAX_GAP_MS = 60_000L

        fun efficiencyKwh100km(distanceKm: Double, spentKwh: Double, regenKwh: Double): Double {
            if (distanceKm <= 0.2) return 0.0
            val net = spentKwh - regenKwh
            return when {
                net > 0.0 -> net / distanceKm * 100.0
                spentKwh > 0.0 -> spentKwh / distanceKm * 100.0
                else -> 0.0
            }
        }

        fun per100km(spentKwh: Double, regenKwh: Double, distanceKm: Double): Double =
            if (distanceKm > 0.2) maxOf(0.0, spentKwh - regenKwh) / distanceKm * 100.0 else 0.0

        internal fun isDriving(gear: Int?, speedKmh: Double, isCharging: Boolean): Boolean = when {
            gear == null -> !isCharging && speedKmh > 0.0
            gear == GEAR_PARK -> false
            else -> gear == 1 || gear == 2 || gear == 8 || speedKmh > 0.0
        }

        /** Gear wins when known; otherwise "not charging" counts as driving (CarDb.DRIVING_ROW_SQL). */
        fun isDriving(gear: Int?, isCharging: Boolean?): Boolean =
            if (gear != null) gear != GEAR_PARK else isCharging != true

        const val GEAR_PARK = 4
    }
}
