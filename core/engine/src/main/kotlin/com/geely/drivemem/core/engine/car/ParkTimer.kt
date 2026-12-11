package com.geely.drivemem.core.engine.car

import java.util.Locale

/** Labels of the park-mode timer codes (CarDataHub.parkLabel in the smali build). */
object ParkTimer {
    private val LABELS = mapOf(
        2 to "30 min",
        4 to "1 h",
        6 to "2 h",
        8 to "3 h",
        10 to "4 h",
        12 to "5 h",
        19 to "Ilimitado",
    )

    fun label(mode: Int): String {
        val code = mode and 0xFF
        return LABELS[code] ?: String.format(Locale.US, "cod 0x%02X", code)
    }
}
