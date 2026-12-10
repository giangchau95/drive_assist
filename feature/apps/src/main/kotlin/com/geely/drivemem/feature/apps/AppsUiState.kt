package com.geely.drivemem.feature.apps

import com.geely.drivemem.core.model.apps.CatalogApp
import com.geely.drivemem.core.model.apps.InstalledApp
import com.geely.drivemem.core.model.apps.StoreBlock
import com.geely.drivemem.core.model.apps.StoreStatus
import java.util.Locale

data class AppsUiState(
    val loading: Boolean = false,
    val loadError: String? = null,
    val cards: List<AppCard> = emptyList(),
    val confirmUninstall: AppCard? = null,
    val helperPrompt: Boolean = false,
    val notice: String? = null,
) {
    val hint: String
        get() = when {
            loading && cards.isEmpty() -> "Loading the app list…"
            loadError != null && cards.isEmpty() -> "Could not load the app list: $loadError"
            else -> "Install and update apps for your car. Only while parked and not charging."
        }
}

/** One catalog app with what the car has installed and the last ModeHelper status (AppsView.card). */
data class AppCard(
    val app: CatalogApp,
    val installed: InstalledApp?,
    val status: StoreStatus?,
) {
    val isInstalled: Boolean get() = installed != null
    val hasUpdate: Boolean get() = installed != null && app.hasApk && installed.versionCode < app.versionCode
    val working: Boolean get() = status?.working == true
    val failed: Boolean get() = status?.state == StoreStatus.ERROR

    val versionLine: String
        get() = buildString {
            if (installed != null) append("v").append(installed.versionName)
            if (hasUpdate) {
                append("  →  v").append(app.versionName)
            } else if (installed == null && app.hasApk) {
                append("v").append(app.versionName)
            }
            if (app.hasApk && app.size > 0) {
                if (isNotEmpty()) append("  ·  ")
                append(String.format(Locale.US, "%.0f MB", app.size / 1_048_576.0))
            }
        }

    val badge: Badge
        get() = when {
            hasUpdate -> Badge.Update
            isInstalled -> Badge.Installed
            app.hasApk -> Badge.NotInstalled
            else -> Badge.NotAvailable
        }

    /** "Downloading 42%  ·  message" while ModeHelper works. */
    val progressLine: String?
        get() {
            val s = status ?: return null
            if (!s.working) return null
            val pct = if (s.state == StoreStatus.DOWNLOAD && s.percent != null) " ${s.percent}%" else ""
            val msg = if (!s.message.isNullOrEmpty()) "  ·  ${s.message}" else ""
            return stateLabel(s.state) + pct + msg
        }

    /** Determinate progress only while downloading. */
    val progress: Float?
        get() = status?.takeIf { it.state == StoreStatus.DOWNLOAD }?.percent?.let { it / 100f }

    val noteLine: String?
        get() = when {
            working -> null
            failed -> status?.message.orEmpty()
            !app.hasApk && !isInstalled -> "The APK has not been added to the catalog yet."
            else -> null
        }

    enum class Badge(val text: String) {
        Update("Update"),
        Installed("Installed"),
        NotInstalled("Not installed"),
        NotAvailable("Not available"),
    }

    companion object {
        fun stateLabel(state: String): String = when (state) {
            "catalog" -> "Checking"
            "download" -> "Downloading"
            "verify" -> "Verifying"
            "install" -> "Installing"
            else -> "Starting"
        }
    }
}

sealed interface AppsAction {
    data object Refresh : AppsAction
    data object Resume : AppsAction
    data class Install(val pkg: String) : AppsAction
    data class Open(val pkg: String) : AppsAction
    data class RequestUninstall(val pkg: String) : AppsAction
    data object ConfirmUninstall : AppsAction
    data object DismissUninstall : AppsAction
    data object HelperUpdate : AppsAction
    data object HelperLater : AppsAction
    data object NoticeShown : AppsAction
}

internal object AppsText {
    const val NO_RESPONSE = "No response from ModeHelper. Run the Drive Assist installer once to update it."
    const val HELPER_UPDATING = "Updating ModeHelper… try again in about a minute."
    const val NO_LAUNCHER = "This app has no launcher screen"

    fun block(block: StoreBlock): String = when (block) {
        StoreBlock.NotParked -> "Blocked: vehicle is not in Park."
        StoreBlock.Charging -> "Blocked: the vehicle is charging. Try again after the charge finishes."
        StoreBlock.VehicleStateUnknown -> "Blocked: Park and charging state are not known yet."
        StoreBlock.HelperMissing -> "ModeHelper is not installed. Run the Drive Assist installer once."
        StoreBlock.HelperOutdated -> "ModeHelper needs an update first."
        is StoreBlock.Failed -> block.detail
    }
}
