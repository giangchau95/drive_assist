package com.geely.drivemem.core.model.vhal

/** One readable (property, area) for the HAL Inspector. */
data class VhalProperty(
    val id: Int,
    val areaId: Int,
    /** AOSP or Drive Assist name when known, else null. */
    val name: String?,
    val type: String?,
    val value: String?,
    val error: String?,
) {
    val hexId: String get() = "0x%08X".format(id)

    /** VehiclePropertyGroup bits: SYSTEM (AOSP) or VENDOR (ECARX/Geely). */
    val group: String get() = when (id and 0xF0000000.toInt()) {
        0x10000000 -> "System"
        0x20000000 -> "Vendor"
        else -> "Other"
    }

    /** VehicleArea bits. */
    val areaType: String get() = when (id and 0x0F000000) {
        0x01000000 -> "Global"
        0x03000000 -> "Window"
        0x04000000 -> "Mirror"
        0x05000000 -> "Seat"
        0x06000000 -> "Door"
        0x07000000 -> "Wheel"
        else -> "Other"
    }
}

data class VhalReport(
    val properties: List<VhalProperty>,
    val scannedAtMs: Long,
    /** False when the car service could not be reached at all. */
    val connected: Boolean,
)
