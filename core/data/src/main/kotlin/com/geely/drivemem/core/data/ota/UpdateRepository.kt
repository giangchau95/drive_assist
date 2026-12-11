package com.geely.drivemem.core.data.ota

import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.UpdateCheck
import com.geely.drivemem.core.model.UpdateInfo
import com.geely.drivemem.core.network.OtaNetworkDataSource
import com.geely.drivemem.core.prefs.UserPrefs
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Single source of truth for OTA: the last check result plus every action that goes through ModeHelper. */
interface UpdateRepository {
    /** Latest successful check (shared by the sidebar badge, the Update tab and the auto check). */
    val latest: StateFlow<UpdateCheck?>

    fun installedVersions(): InstalledVersions

    /** Fetches version.json now. */
    suspend fun check(): Result<UpdateCheck>

    /** Runs [check] if parked and the last auto check is older than 6 h; null when skipped or failed. */
    suspend fun autoCheckIfDue(): UpdateCheck?

    fun installUpdate(info: UpdateInfo): OtaActionResult
    fun updateHelper(info: UpdateInfo): OtaActionResult
    fun uninstallAll(): OtaActionResult

    fun helperPromptDue(check: UpdateCheck): Boolean
    fun snoozeHelperPrompt()
}

@Singleton
internal class OtaUpdateRepository @Inject constructor(
    private val network: OtaNetworkDataSource,
    private val versions: InstalledVersionSource,
    private val modeHelper: ModeHelperClient,
    private val vehicle: VehicleStateRepository,
    private val prefs: UserPrefs,
    private val clock: Clock,
) : UpdateRepository {

    private val _latest = MutableStateFlow<UpdateCheck?>(null)
    override val latest: StateFlow<UpdateCheck?> = _latest.asStateFlow()

    /** In memory like the smali build: a fresh process checks again on its first resume in Park. */
    private var lastAutoCheckMs = Long.MIN_VALUE / 2

    override fun installedVersions(): InstalledVersions = versions.read()

    override suspend fun check(): Result<UpdateCheck> = runCatching {
        val info = network.fetchVersionInfo()
        val installed = versions.read()
        UpdateCheck(
            info = info,
            newer = UpdatePolicy.isNewer(info, installed),
            helperOutdated = UpdatePolicy.helperOutdated(info, installed),
            checkedAtMs = clock.nowMs(),
        )
    }.onSuccess { _latest.value = it }

    override suspend fun autoCheckIfDue(): UpdateCheck? {
        val now = clock.nowMs()
        if (!UpdatePolicy.autoCheckDue(now, lastAutoCheckMs, vehicle.state.value.parked)) return null
        lastAutoCheckMs = now
        return check().getOrNull()
    }

    override fun installUpdate(info: UpdateInfo): OtaActionResult {
        UpdatePolicy.installBlock(vehicle.state.value)?.let { return OtaActionResult.Failed(it) }
        if (!info.apkUrl.startsWith("https://")) return OtaActionResult.Failed(OtaFailure.InvalidUrl)
        if (!versions.read().helperInstalled) return OtaActionResult.Failed(OtaFailure.HelperMissing)
        return send { modeHelper.requestInstall(UpdatePolicy.cacheBustedUrl(info.apkUrl, info.versionCode)) }
    }

    override fun updateHelper(info: UpdateInfo): OtaActionResult {
        UpdatePolicy.installBlock(vehicle.state.value)?.let { return OtaActionResult.Failed(it) }
        if (!info.helperUrl.startsWith("https://")) return OtaActionResult.Failed(OtaFailure.NoHelperUpdate)
        if (!versions.read().helperInstalled) return OtaActionResult.Failed(OtaFailure.HelperMissing)
        return send { modeHelper.requestInstall(UpdatePolicy.cacheBustedUrl(info.helperUrl, info.helperVersionCode)) }
    }

    override fun uninstallAll(): OtaActionResult {
        UpdatePolicy.uninstallBlock(vehicle.state.value, versions.read())?.let { return OtaActionResult.Failed(it) }
        return send { modeHelper.requestUninstallAll() }
    }

    override fun helperPromptDue(check: UpdateCheck): Boolean = UpdatePolicy.helperPromptDue(
        nowMs = clock.nowMs(),
        snoozeUntilMs = prefs.helperSnoozeUntilMs(),
        parked = vehicle.state.value.parked,
        helperOutdated = check.helperOutdated,
    )

    override fun snoozeHelperPrompt() {
        prefs.setHelperSnoozeUntilMs(clock.nowMs() + UpdatePolicy.HELPER_SNOOZE_MS)
    }

    private inline fun send(block: () -> Unit): OtaActionResult = try {
        block()
        OtaActionResult.Started
    } catch (t: Throwable) {
        OtaActionResult.Failed(OtaFailure.BroadcastFailed, t.toString())
    }
}
