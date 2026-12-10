package com.geely.drivemem.core.model

/**
 * One release as described by update/version.json on the repo.
 * Field names and defaults match the smali OtaUpdater.Info, so the same file serves both builds.
 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String,
    /** ModeHelper build that ships with this release; 0 = not specified. */
    val helperVersionCode: Int,
    val helperUrl: String,
)

/** What this device has installed right now. helperVersionCode is -1 when ModeHelper is missing. */
data class InstalledVersions(
    val appVersionCode: Long,
    val appVersionName: String,
    val helperVersionCode: Long,
) {
    val helperInstalled: Boolean get() = helperVersionCode >= 0
}

/** Result of one version.json check. */
data class UpdateCheck(
    val info: UpdateInfo,
    val newer: Boolean,
    val helperOutdated: Boolean,
    val checkedAtMs: Long,
)
