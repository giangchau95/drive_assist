package com.geely.drivemem.core.designsystem.format

import java.util.Locale

/** Number formats shared by the tabs (English UI, VND currency). */
object DaFormat {
    /** "123,456 đ" */
    fun vnd(value: Double): String = String.format(Locale.US, "%,.0f đ", value)

    /** "1.2M", "35k", "800": bar labels. */
    fun compactVnd(value: Double): String = when {
        value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000)
        value >= 1_000 -> String.format(Locale.US, "%.0fk", value / 1_000)
        else -> String.format(Locale.US, "%.0f", value)
    }

    fun km(value: Double): String = String.format(Locale.US, "%.0f km", value)

    fun kmGrouped(value: Double): String = String.format(Locale.US, "%,.0f km", value)

    fun whole(value: Double): String = String.format(Locale.US, "%.0f", value)
}
