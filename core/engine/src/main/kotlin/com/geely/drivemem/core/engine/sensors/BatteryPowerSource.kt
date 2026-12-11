package com.geely.drivemem.core.engine.sensors

/**
 * Measured battery power / temperature (the smali build's Bluetooth OBD2 reader, which 1.7.5
 * never started). Nothing implements it yet, so energy stays "no_data" exactly like 1.7.5.
 */
interface BatteryPowerSource {
    /** Power in kW (positive = drawing), if a reading is newer than [maxAgeMs]. */
    fun freshPowerKw(maxAgeMs: Long): Float?

    /** Pack temperature in °C, if a reading is newer than [maxAgeMs]. */
    fun freshBattTempC(maxAgeMs: Long): Float?
}

object NoBatteryPowerSource : BatteryPowerSource {
    override fun freshPowerKw(maxAgeMs: Long): Float? = null
    override fun freshBattTempC(maxAgeMs: Long): Float? = null
}
