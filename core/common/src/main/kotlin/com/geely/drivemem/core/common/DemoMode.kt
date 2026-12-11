package com.geely.drivemem.core.common

/**
 * Preview builds (-Ppreview) run on an emulator without the car service or network: they
 * simulate the car, the history and the weather. Set once by the Application before Hilt
 * creates anything; release builds never turn it on.
 */
object DemoMode {
    @Volatile
    @JvmStatic
    var enabled: Boolean = false

    /** True while the preview history is being written; the live engine waits for it. */
    @Volatile
    @JvmStatic
    var seeding: Boolean = false

    /** 12 V battery voltage set from adb (preview only); null = the built-in drifting value. */
    @Volatile
    @JvmStatic
    var supplyVolts: Double? = null
}
