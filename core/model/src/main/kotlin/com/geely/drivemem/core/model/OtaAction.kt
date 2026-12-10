package com.geely.drivemem.core.model

/** Outcome of asking ModeHelper to do something (install, update itself, uninstall all). */
sealed interface OtaActionResult {
    /** The broadcast went out; ModeHelper works in the background and may restart this app. */
    data object Started : OtaActionResult
    data class Failed(val reason: OtaFailure, val detail: String? = null) : OtaActionResult
}

enum class OtaFailure {
    NotParked,
    Charging,
    /** No engine / no CarService yet, so Park and charging cannot be confirmed. */
    VehicleStateUnknown,
    InvalidUrl,
    NoHelperUpdate,
    HelperMissing,
    HelperMissingForUninstall,
    HelperOutdatedForUninstall,
    BroadcastFailed,
}
