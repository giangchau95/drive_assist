package com.geely.drivemem.core.data.ota

import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.UpdateInfo
import com.geely.drivemem.core.model.VehicleState

/** The OTA rules of the smali OtaUpdater / ComfortActivity, as pure functions. */
object UpdatePolicy {

    /** Auto check runs at most every 6 h, and only while parked (ComfortActivity.AUTO_CHECK_GAP_MS). */
    const val AUTO_CHECK_GAP_MS = 6L * 3600 * 1000

    /** "Later" on the ModeHelper prompt hides it for 24 h. */
    const val HELPER_SNOOZE_MS = 24L * 3600 * 1000

    /** After "Update now", warn if the app is still running after 90 s. */
    const val INSTALL_TIMEOUT_MS = 90_000L

    /** null = safe to install now; otherwise why not (OtaUpdater.blockedReason). */
    fun installBlock(vehicle: VehicleState): OtaFailure? {
        val parked = vehicle.parked
        val charging = vehicle.chargeActive
        return when {
            parked == null || charging == null -> OtaFailure.VehicleStateUnknown
            !parked -> OtaFailure.NotParked
            charging -> OtaFailure.Charging
            else -> null
        }
    }

    /** Uninstall only needs Park (OtaUpdater.uninstallAll). */
    fun uninstallBlock(vehicle: VehicleState, installed: InstalledVersions): OtaFailure? = when (vehicle.parked) {
        null -> OtaFailure.VehicleStateUnknown
        false -> OtaFailure.NotParked
        else -> helperUninstallBlock(installed)
    }

    private fun helperUninstallBlock(installed: InstalledVersions): OtaFailure? = when {
        !installed.helperInstalled -> OtaFailure.HelperMissingForUninstall
        installed.helperVersionCode < ModeHelperContract.MIN_VC_UNINSTALL_ALL -> OtaFailure.HelperOutdatedForUninstall
        else -> null
    }

    fun isNewer(info: UpdateInfo, installed: InstalledVersions): Boolean =
        info.versionCode.toLong() > installed.appVersionCode

    /** ModeHelper is installed but older than the build this release ships with. */
    fun helperOutdated(info: UpdateInfo, installed: InstalledVersions): Boolean =
        info.helperVersionCode > 0 &&
            info.helperUrl.startsWith("https://") &&
            installed.helperInstalled &&
            installed.helperVersionCode < info.helperVersionCode

    /** Adds ?v=<versionCode> (or &v=) so ModeHelper's download is never served from a stale cache. */
    fun cacheBustedUrl(url: String, versionCode: Int): String =
        url + (if ('?' in url) "&v=" else "?v=") + versionCode

    fun autoCheckDue(nowMs: Long, lastAutoCheckMs: Long, parked: Boolean?): Boolean =
        parked == true && nowMs - lastAutoCheckMs >= AUTO_CHECK_GAP_MS

    fun helperPromptDue(nowMs: Long, snoozeUntilMs: Long, parked: Boolean?, helperOutdated: Boolean): Boolean =
        helperOutdated && parked == true && nowMs >= snoozeUntilMs
}
