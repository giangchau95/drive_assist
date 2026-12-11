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

/** An app on the head unit that has a launcher entry. */
data class LauncherApp(val packageName: String, val label: String)
