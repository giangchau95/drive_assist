package com.geely.drivemem.core.engine.car

/** VHAL property ids the stats engine reads (values from the smali CarAccess / Modes / Telemetry). */
object PropIds {
    const val BATTERY_SOC = 557885165
    const val ODOMETER = 289407492
    const val RANGE = 289407752
    const val PERF_VEHICLE_SPEED = 291504647
    const val GEAR = 289408001
    const val HVAC_POWER_ON = 354419984
    const val TRIP_KM = 658548345
    const val CHARGE_WORK_CURRENT = 605291008
    const val CHARGE_WORK_VOLTAGE = 605290752
    const val PLUG_CONNECTED = 557887621
    const val PARK_MODE = 557885463
    const val AC_AMBIENT_TEMP = 557884279

    /** AOSP TIRE_PRESSURE (0x17600309): float kPa, one area per wheel (VehicleAreaWheel). */
    const val TIRE_PRESSURE = 392168201

    /**
     * Tyre temperature in °C per wheel. AOSP has no such property and the ECARX id is not known
     * yet: this is a placeholder in the vendor range (find the real id in HAL Inspector and put it
     * here). A car without it answers nothing, and the card just leaves temperatures out.
     */
    const val TIRE_TEMPERATURE = 0x27600A01

    /** Gear value for P. */
    const val GEAR_PARK = 4

    /** Areas tried in order for telemetry fields. */
    val TELEMETRY_AREAS = intArrayOf(0, 1, 16777216)
}
