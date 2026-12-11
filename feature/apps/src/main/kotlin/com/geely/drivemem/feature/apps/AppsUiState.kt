package com.geely.drivemem.feature.apps

import com.geely.drivemem.core.model.apps.CatalogApp
import com.geely.drivemem.core.model.apps.InstalledApp
import com.geely.drivemem.core.model.apps.StoreBlock
import com.geely.drivemem.core.model.apps.StoreStatus
import java.util.Locale
import com.geely.drivemem.core.model.tx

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
            loading && cards.isEmpty() -> tx("Loading the app list…", "Đang tải danh sách ứng dụng…")
            loadError != null && cards.isEmpty() -> tx("Could not load the app list: ", "Không tải được danh sách ứng dụng: ") + loadError
            else -> tx(
                "Install and update apps for your car. Only while parked and not charging.",
                "Cài và cập nhật ứng dụng cho xe. Chỉ khi xe đỗ (P) và không sạc.",
            )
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
            !app.hasApk && !isInstalled -> tx("The APK has not been added to the catalog yet.", "APK chưa được thêm vào danh mục.")
            else -> null
        }

    enum class Badge(private val en: String, private val vi: String) {
        Update("Update", "Có bản mới"),
        Installed("Installed", "Đã cài"),
        NotInstalled("Not installed", "Chưa cài"),
        NotAvailable("Not available", "Chưa có"),
        ;

        val text: String get() = tx(en, vi)
    }

    companion object {
        fun stateLabel(state: String): String = when (state) {
            "catalog" -> tx("Checking", "Đang kiểm tra")
            "download" -> tx("Downloading", "Đang tải")
            "verify" -> tx("Verifying", "Đang xác minh")
            "install" -> tx("Installing", "Đang cài")
            else -> tx("Starting", "Đang bắt đầu")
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
    val NO_RESPONSE get() = tx(
        "No response from ModeHelper. Run the Drive Assist installer once to update it.",
        "ModeHelper không phản hồi. Hãy chạy bộ cài Drive Assist một lần để cập nhật nó.",
    )
    val HELPER_UPDATING get() = tx("Updating ModeHelper… try again in about a minute.", "Đang cập nhật ModeHelper… thử lại sau khoảng một phút.")
    val NO_LAUNCHER get() = tx("This app has no launcher screen", "Ứng dụng này không có màn hình mở")

    fun block(block: StoreBlock): String = when (block) {
        StoreBlock.NotParked -> tx("Blocked: vehicle is not in Park.", "Bị chặn: xe không ở số P.")
        StoreBlock.Charging -> tx("Blocked: the vehicle is charging. Try again after the charge finishes.", "Bị chặn: xe đang sạc. Thử lại sau khi sạc xong.")
        StoreBlock.VehicleStateUnknown -> tx("Blocked: Park and charging state are not known yet.", "Bị chặn: chưa biết trạng thái số P và sạc.")
        StoreBlock.HelperMissing -> tx("ModeHelper is not installed. Run the Drive Assist installer once.", "Chưa cài ModeHelper. Hãy chạy bộ cài Drive Assist một lần.")
        StoreBlock.HelperOutdated -> tx("ModeHelper needs an update first.", "Cần cập nhật ModeHelper trước.")
        is StoreBlock.Failed -> block.detail
    }
}
