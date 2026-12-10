package com.geely.drivemem.feature.update

import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.UpdateInfo

/** Everything the Update tab draws. Immutable; produced only by [UpdateViewModel]. */
data class UpdateUiState(
    val installed: InstalledVersions,
    val status: UpdateStatus = UpdateStatus.Idle,
    /** Release the buttons act on (latest check). */
    val release: UpdateInfo? = null,
    val confirmingUninstall: Boolean = false,
) {
    val canInstall: Boolean
        get() = status is UpdateStatus.Available ||
            (status is UpdateStatus.ActionFailed && status.retryInstall)
    val canCheck: Boolean
        get() = status !is UpdateStatus.Checking && status !is UpdateStatus.Installing &&
            status !is UpdateStatus.Uninstalling
}

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class CheckFailed(val message: String) : UpdateStatus
    data class UpToDate(val info: UpdateInfo) : UpdateStatus
    data class Available(val info: UpdateInfo) : UpdateStatus
    /** ModeHelper is downloading; the app normally gets replaced before [InstallTimedOut]. */
    data class Installing(val info: UpdateInfo) : UpdateStatus
    data class InstallTimedOut(val info: UpdateInfo) : UpdateStatus
    data object Uninstalling : UpdateStatus
    data class ActionFailed(val failure: OtaActionResult.Failed, val retryInstall: Boolean) : UpdateStatus
}

/** User intents (unidirectional data flow: UI -> ViewModel). */
sealed interface UpdateAction {
    data object CheckNow : UpdateAction
    data object InstallNow : UpdateAction
    data object RequestUninstall : UpdateAction
    data object ConfirmUninstall : UpdateAction
    data object DismissUninstall : UpdateAction
}
