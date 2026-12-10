package com.geely.drivemem.core.model.apps

/** One entry of apps/catalog.json (AppsView.App). */
data class CatalogApp(
    val pkg: String,
    val name: String,
    val description: String,
    val versionName: String,
    val icon: String,
    val versionCode: Long,
    val size: Long,
    /** apk is https, sha256 has 64 chars and versionCode > 0: ModeHelper can install it. */
    val hasApk: Boolean,
)

/** What PackageManager says about a catalog package; null fields when it is not installed. */
data class InstalledApp(val versionCode: Long, val versionName: String)

/** Last STORE_STATUS broadcast from ModeHelper for one package. */
data class StoreStatus(
    /** start, catalog, download, verify, install, done, error (or "" from an old helper). */
    val state: String,
    val message: String? = null,
    val percent: Int? = null,
    /** Wall time the request was sent; only set for the local "start" state. */
    val startedAtMs: Long? = null,
) {
    val working: Boolean get() = state.isNotEmpty() && state != DONE && state != ERROR

    companion object {
        const val START = "start"
        const val DOWNLOAD = "download"
        const val DONE = "done"
        const val ERROR = "error"
    }
}

/** Why a store action could not be sent to ModeHelper. */
sealed interface StoreBlock {
    data object NotParked : StoreBlock
    data object Charging : StoreBlock
    data object VehicleStateUnknown : StoreBlock
    data object HelperMissing : StoreBlock

    /** ModeHelper is older than MIN_HELPER_VC_STORE: offer to update it first. */
    data object HelperOutdated : StoreBlock
    data class Failed(val detail: String) : StoreBlock
}
