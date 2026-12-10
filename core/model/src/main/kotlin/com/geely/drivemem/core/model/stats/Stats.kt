package com.geely.drivemem.core.model.stats

import com.geely.drivemem.core.model.energy.EnergySource

/** A trip or charge (or a running one: end 0) shown in a day's timeline. */
sealed interface DaySession {
    val startMs: Long
    /** 0 while still in progress. */
    val endMs: Long
    val inProgress: Boolean get() = endMs <= 0

    data class Drive(
        val tripId: Long,
        override val startMs: Long,
        override val endMs: Long,
        val distanceKm: Double,
        val socStart: Int,
        val socEnd: Int,
        val ascentM: Double,
        val descentM: Double,
        val regenKwh: Double,
        val spentKwh: Double,
        val energyKwh: Double,
        val efficiencyKwh100km: Double,
        val energySource: EnergySource,
    ) : DaySession

    data class Charge(
        val chargeId: Long,
        override val startMs: Long,
        override val endMs: Long,
        val socStart: Int,
        val socEnd: Int,
        val kwh: Double,
        val avgPowerKw: Double,
        val isDcfc: Boolean,
        val cost: Double?,
    ) : DaySession
}

/** Everything known about one day, or the sum of a period (DailyStatsProvider.DayOverview). -1 = unknown. */
data class DayOverview(
    val date: String,
    val displayDate: String,
    val distanceKm: Double = 0.0,
    val dischargeKwh: Double = 0.0,
    val regenKwh: Double = 0.0,
    val netKwh: Double = 0.0,
    val efficiencyKwh100km: Double = 0.0,
    val ascentM: Double = 0.0,
    val descentM: Double = 0.0,
    val firstBatteryPct: Int = -1,
    val lastBatteryPct: Int = -1,
    val minBatteryPct: Int = -1,
    val maxBatteryPct: Int = -1,
    val drivingMinutes: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val avgTempC: Double = 0.0,
    val chargeCount: Int = 0,
    val chargeKwh: Double = 0.0,
    val chargeCost: Double = 0.0,
    val maxAltitudeM: Double = 0.0,
    val energySource: EnergySource = EnergySource.NO_DATA,
    val sessions: List<DaySession> = emptyList(),
) {
    val netElevationM: Double get() = ascentM - descentM
}

data class PeriodOverview(val totals: DayOverview, val days: List<DayOverview>, val label: String)

enum class Granularity { DAY, WEEK, MONTH }

/** Km driven per hour of day, split into speed bands <40, <80, <120, ≥120 km/h. */
data class HourlySpeed(val km: List<DoubleArray>, val maxHourlyTotalKm: Double) {
    companion object {
        const val BANDS = 4
    }
}

data class SpeedBucket(val kwh100km: Double, val distanceKm: Double)

data class StatsDetail(val overview: PeriodOverview, val hourly: HourlySpeed, val speedBuckets: List<SpeedBucket>)

data class DayItem(val date: String, val shortLabel: String, val km: Double)

data class DayEnergyBalance(
    val date: String,
    val spentKwh: Double,
    val regenKwh: Double,
    val acKwh: Double,
    val dcKwh: Double,
    val energySource: EnergySource,
)
