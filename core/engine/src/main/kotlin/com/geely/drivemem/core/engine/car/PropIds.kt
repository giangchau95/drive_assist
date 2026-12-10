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

    /** Gear value for P. */
    const val GEAR_PARK = 4

    /** Areas tried in order for telemetry fields. */
    val TELEMETRY_AREAS = intArrayOf(0, 1, 16777216)
}
