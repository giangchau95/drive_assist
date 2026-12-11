package com.geely.drivemem.core.model

/** Light/dark choice, stored in prefs "drivemem" key "appearance" exactly as the smali build does. */
enum class Appearance(val key: String) {
    Auto("auto"), Light("light"), Dark("dark");

    /** Sidebar button order: auto -> light -> dark -> auto (same as ComfortActivity.cycleAppearance). */
    fun next(): Appearance = when (this) {
        Auto -> Light
        Light -> Dark
        Dark -> Auto
    }

    companion object {
        /** The smali build defaults to "dark" when nothing is stored. */
        val Default = Dark

        fun fromKey(key: String?): Appearance = entries.firstOrNull { it.key == key } ?: Default
    }
}
