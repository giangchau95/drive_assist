package com.geely.drivemem.core.model.dashboard

/** Live values read from the car every few seconds; null when the car service does not answer. */
data class LiveCar(
    val socPct: Int? = null,
    /** Battery level with its decimals as the car reports it (socPct is rounded); null when unknown. */
    val socExact: Double? = null,
    val rangeKm: Double? = null,
    val speedKmh: Double? = null,
    val gear: String? = null,
    val odometerKm: Double? = null,
    val outsideTempC: Double? = null,
    val charging: Boolean? = null,
    val plugged: Boolean? = null,
    val acOn: Boolean? = null,
    val readAtMs: Long = 0,
) {
    val connected: Boolean get() = socPct != null || gear != null || odometerKm != null
}

/** The stored numbers the home screen shows next to the live ones. */
data class DashboardSummary(
    val today: com.geely.drivemem.core.model.stats.DayOverview,
    val month: com.geely.drivemem.core.model.stats.DayOverview,
    val lastCharge: com.geely.drivemem.core.model.ChargeSummary?,
    val fullCharge: com.geely.drivemem.core.model.trends.FullChargeStatus?,
    /** Last 14 days, oldest first. */
    val recentDays: List<com.geely.drivemem.core.model.stats.DayItem> = emptyList(),
    /** Most recent drive in the last 14 days (finished or in progress); null when none. */
    val lastTrip: com.geely.drivemem.core.model.stats.DaySession.Drive? = null,
)
