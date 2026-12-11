package com.geely.drivemem.core.model.home

/** Media volume of the head unit. [via] says which API answered: "car" (CarAudioManager) or "system" (AudioManager). */
data class VolumeState(
    val level: Int = 0,
    val max: Int = 0,
    val available: Boolean = false,
    val via: String = "",
) {
    val percent: Int get() = if (max > 0) Math.round(level * 100f / max) else 0
}

/**
 * An app on the head unit that can be opened. [projection] marks phone projection apps
 * (Android Auto, a CarPlay adapter, the car maker's phone link), listed first in the picker.
 */
data class LauncherApp(val packageName: String, val label: String, val projection: Boolean = false)

/** Recognises phone projection apps by package name or label. */
object ProjectionApps {
    /** Known packages: Android Auto, and common CarPlay / Android Auto adapter apps on Android head units. */
    val KNOWN = setOf(
        "com.google.android.projection.gearhead", // Android Auto
        "com.google.android.apps.automotive.templates.host",
        "com.zjinnova.zlink", // ZLink (CarPlay / Android Auto)
        "com.suding.speedplay",
        "cn.manstep.phonemirrorBox", // Carlinkit / Autokit
        "com.carlinkit.autokit",
        "net.easyconn", // EasyConnection
        "com.ecarx.carplay",
        "com.ecarx.carlink",
        "com.ecarx.phonelink",
    )

    private val WORDS = Regex("(?i)carplay|car play|android ?auto|projection|carlink|car link|phone ?link|zlink|easyconn|autokit|mirror")

    fun matches(packageName: String, label: String): Boolean =
        packageName in KNOWN || KNOWN.any { packageName.startsWith("$it.") } ||
            WORDS.containsMatchIn(packageName) || WORDS.containsMatchIn(label)
}
