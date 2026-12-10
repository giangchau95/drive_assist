package com.geely.drivemem.core.model

/**
 * The slice of vehicle state the UI needs before the engine is ported.
 * A null field means "not known yet" (no CarService connection, or engine not running).
 */
data class VehicleState(
    val parked: Boolean?,
    /** True while charging, while a charge session is open, or while its close grace is pending. */
    val chargeActive: Boolean?,
) {
    companion object {
        val Unknown = VehicleState(parked = null, chargeActive = null)
    }
}
