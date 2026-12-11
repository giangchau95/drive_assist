package com.geely.drivemem.core.model

/** One charge_session row (ChargeSession.Summary in the smali build). NaN = unknown. */
data class ChargeSummary(
    val id: Long,
    val startWallMs: Long,
    val endWallMs: Long,
    val socStart: Int,
    val socEnd: Int,
    val kwh: Double,
    val avgPowerW: Double,
    val maxChargeV: Double,
    val samples: Int,
    val odoStartKm: Double,
    val cost: Double?,
    val dismissed: Boolean,
) {
    /** DC fast charge: the pack saw 250 V or more. */
    val isDcfc: Boolean get() = isDcfc(maxChargeV)
    val hasChargeVoltage: Boolean get() = !maxChargeV.isNaN() && maxChargeV > 0.0
    val durationS: Long get() = maxOf(0L, (endWallMs - startWallMs) / 1000)

    companion object {
        fun isDcfc(maxChargeV: Double): Boolean = !maxChargeV.isNaN() && maxChargeV >= 250.0
    }
}

/** A charge in progress, for the live banner. */
data class ChargeLive(
    /** charge_session row once the first stop was committed, else -1. */
    val rowId: Long,
    val socStart: Int,
    val socEnd: Int,
    val startWallMs: Long,
    val kwh: Double,
    /** Current is flowing (false while in the 180 s pause grace). */
    val flowing: Boolean,
)
