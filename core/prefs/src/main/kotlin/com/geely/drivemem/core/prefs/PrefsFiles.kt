package com.geely.drivemem.core.prefs

/**
 * SharedPreferences file and key names used by the smali build. They must never change:
 * installing the Compose build over the old one keeps these files, and rolling back to the
 * smali build must still be able to read them.
 */
object PrefsFiles {
    /** Main file (util/Prefs.file): theme, appearance, open trip/charge state, ... */
    const val MAIN = "drivemem"
    const val PRICING = "pricing_prefs"
    const val TRENDS = "trends_prefs"
    /** HelperUpdateDialog: "Later" snooze. */
    const val HELPER = "helper_prefs"

    object Keys {
        const val APPEARANCE = "appearance"
        const val THEME = "theme"
        /** New in 1.8.2 (the smali build never wrote it). */
        const val LANGUAGE = "language"
        const val HELPER_SNOOZE_UNTIL = "snooze_until"
    }
}
