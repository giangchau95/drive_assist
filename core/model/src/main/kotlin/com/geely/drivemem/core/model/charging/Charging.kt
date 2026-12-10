package com.geely.drivemem.core.model.charging

import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.stats.DayEnergyBalance

/** Charging history for the last [periodDays] days (ChargeStatsView.refresh). */
data class ChargingOverview(
    val periodDays: Int,
    /** Sessions started in the period, newest first. */
    val sessions: List<ChargeSummary>,
    val totalKwh: Double,
    /** Sum of the sessions that have a cost; [costedCount] of them. */
    val totalCost: Double,
    val costedCount: Int,
    val distanceKm: Double,
    /** Always the last 30 days, oldest first. */
    val balance: List<DayEnergyBalance>,
) {
    val count: Int get() = sessions.size
    val costPerKwh: Double? get() = if (costedCount > 0 && totalKwh > 0) totalCost / totalKwh else null
    val costPer100Km: Double? get() = if (costedCount > 0 && distanceKm > 0) totalCost / distanceKm * 100.0 else null
}

/** A point of a session's curve: minutes since the start and a value. */
data class CurvePoint(val minute: Float, val value: Float)

/** Power and temperatures over one session (ChargeCurrentCurveDialog). */
data class ChargeCurve(
    val powerKw: List<CurvePoint>,
    val outsideTempC: List<CurvePoint>,
    val batteryTempC: List<CurvePoint>,
    /** Lowest outside temperature ever recorded, to keep the temperature axis stable between sessions. */
    val globalMinOutsideTempC: Float?,
)

/** The banner shown on top of the tabs while the car charges (ChargingBanner). */
data class ChargingProgress(val soc: Int, val kwh: Double, val ratePctPerHour: Double)
