package com.geely.drivemem.core.model.home

/** The two resettable trip meters of Home, like a car's Trip A / Trip B. */
enum class TripMeterId(val key: String, val label: String) { A("a", "A"), B("b", "B") }

/** Where a trip meter was last reset: wall time and the odometer then (null when unknown). */
data class TripMeter(
    val id: TripMeterId,
    /** 0 = never reset (not started). */
    val startMs: Long = 0,
    val startOdoKm: Double? = null,
) {
    val started: Boolean get() = startMs > 0
}

/** What a trip meter counted since its reset. */
data class TripMeterStats(
    val distanceKm: Double = 0.0,
    val drivingMinutes: Double = 0.0,
    /** Net battery energy used for driving (regen taken off), kWh. */
    val energyKwh: Double = 0.0,
    val chargedKwh: Double = 0.0,
    val chargeCost: Double = 0.0,
    val drives: Int = 0,
    val charges: Int = 0,
) {
    /** kWh per 100 km; 0 when too short to say. */
    val efficiencyKwh100km: Double get() = if (distanceKm > 0.5 && energyKwh > 0) energyKwh * 100.0 / distanceKm else 0.0
}
