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

    // ---- Home "Power" and "Vehicle status" cards: AOSP ids, read only. The car may not
    // report some of them (or need a system permission): the cards then hide those items.

    /** EV_BATTERY_INSTANTANEOUS_CHARGE_RATE: float mW, positive = into the battery. */
    const val EV_INSTANT_CHARGE_RATE = 291504908

    /** DOOR_POS: int per door area, 0 = closed. */
    const val DOOR_POS = 373295872
    const val INFO_VIN = 286261505

    /**
     * INFO_VIN of AOSP's reference (stub) VHAL. The EX2 reports it: its standard AOSP ids then
     * hold the stub's fixed sample values (EV level 150000, charge rate 0, tyres 0...), and the
     * real data lives in ECARX vendor ids. Seen in the HAL Inspector, 2026-12-11.
     */
    const val STUB_VIN = "Toy Vehicle"

    /** DOOR_LOCK: boolean per door area, true = locked. */
    const val DOOR_LOCK = 371198722

    /** WINDOW_POS: int per window area, 0 = closed. */
    const val WINDOW_POS = 322964416

    /** PARKING_BRAKE_ON: boolean, global. */
    const val PARKING_BRAKE_ON = 287310850

    /** HEADLIGHTS_STATE: int, 0 off, 1 on, 2 daytime running. */
    const val HEADLIGHTS_STATE = 289410560

    /**
     * ECARX vendor id: 12 V battery voltage in volts (float, global). Read 12.661 V on the EX2 in
     * the HAL Inspector, 2026-12-12.
     */
    const val BATTERY_12V_VOLTAGE = 0x2160A6EC

    /**
     * ECARX vendor id: door open state (int, one area per side door, VehicleAreaDoor bits).
     * 0 = closed, anything else = open (assumed; area to door order still to be checked on the car).
     */
    const val DOOR_OPEN_VENDOR = 0x264020AA

    /** VehicleAreaDoor. */
    const val AREA_DOOR_ROW1_LEFT = 0x1
    const val AREA_DOOR_ROW1_RIGHT = 0x4
    const val AREA_DOOR_ROW2_LEFT = 0x10
    const val AREA_DOOR_ROW2_RIGHT = 0x40
    const val AREA_DOOR_HOOD = 0x10000000
    const val AREA_DOOR_REAR = 0x20000000

    /** VehicleAreaWindow. */
    const val AREA_WINDOW_ROW1_LEFT = 0x10
    const val AREA_WINDOW_ROW1_RIGHT = 0x40
    const val AREA_WINDOW_ROW2_LEFT = 0x100
    const val AREA_WINDOW_ROW2_RIGHT = 0x400
    const val AREA_WINDOW_ROOF_TOP_1 = 0x10000

    /** Gear value for P. */
    const val GEAR_PARK = 4

    /** Areas tried in order for telemetry fields. */
    val TELEMETRY_AREAS = intArrayOf(0, 1, 16777216)
}
