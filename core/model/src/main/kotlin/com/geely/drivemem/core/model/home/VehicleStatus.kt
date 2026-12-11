package com.geely.drivemem.core.model.home

/** Openings of the car the status card shows. */
enum class CarOpening { FrontLeft, FrontRight, RearLeft, RearRight, Hood, Trunk }

/** Windows of the car the status card shows. */
enum class CarWindow { FrontLeft, FrontRight, RearLeft, RearRight, Sunroof }

/**
 * Live read-only state for the Power and Vehicle status cards. Every field is null (or the map
 * leaves the item out) when the car does not report it.
 */
data class VehicleStatus(
    /** Battery power in kW: positive = the car uses energy, negative = regen or charging. */
    val powerKw: Double? = null,
    /** true = open. */
    val doors: Map<CarOpening, Boolean> = emptyMap(),
    /** Percent open (0 = closed). */
    val windows: Map<CarWindow, Int> = emptyMap(),
    val locked: Boolean? = null,
    val parkingBrake: Boolean? = null,
    /** 0 off, 1 on, 2 daytime running lights. */
    val headlights: Int? = null,
    val readAtMs: Long = 0,
) {
    val anyOpen: Boolean get() = doors.values.any { it } || windows.values.any { it > 0 }
    val hasBodyData: Boolean get() = doors.isNotEmpty() || windows.isNotEmpty() || locked != null
}
