package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.ota.UpdateRepository
import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.UpdateCheck
import com.geely.drivemem.core.model.UpdateInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Test double: scripted results, records what was asked. No mocking library (skill rule). */
class TestUpdateRepository(
    var installed: InstalledVersions = InstalledVersions(100, "1.8.0-100", 29_911_176),
) : UpdateRepository {

    private val _latest = MutableStateFlow<UpdateCheck?>(null)
    override val latest: StateFlow<UpdateCheck?> = _latest

    /** Next result of [check]. Set [checkGate] to hold the check open (to observe the loading state). */
    var nextCheck: Result<UpdateCheck> = Result.failure(IllegalStateException("no check scripted"))
    var checkGate: CompletableDeferred<Unit>? = null
    var checkCalls = 0

    var installResult: OtaActionResult = OtaActionResult.Started
    var helperResult: OtaActionResult = OtaActionResult.Started
    var uninstallResult: OtaActionResult = OtaActionResult.Started
    val installRequests = mutableListOf<UpdateInfo>()
    val helperRequests = mutableListOf<UpdateInfo>()
    var uninstallCalls = 0

    var helperDue = false
    var snoozeCalls = 0
    var autoCheckResult: UpdateCheck? = null

    fun emitLatest(check: UpdateCheck?) {
        _latest.value = check
    }

    override fun installedVersions(): InstalledVersions = installed

    override suspend fun check(): Result<UpdateCheck> {
        checkCalls++
        checkGate?.await()
        return nextCheck.onSuccess { _latest.value = it }
    }

    override suspend fun autoCheckIfDue(): UpdateCheck? = autoCheckResult?.also { _latest.value = it }

    override fun installUpdate(info: UpdateInfo): OtaActionResult {
        installRequests += info
        return installResult
    }

    override fun updateHelper(info: UpdateInfo): OtaActionResult {
        helperRequests += info
        return helperResult
    }

    override fun uninstallAll(): OtaActionResult {
        uninstallCalls++
        return uninstallResult
    }

    override fun helperPromptDue(check: UpdateCheck): Boolean = helperDue

    override fun snoozeHelperPrompt() {
        snoozeCalls++
    }
}

fun testUpdateInfo(
    versionCode: Int = 200,
    helperVersionCode: Int = 29_911_176,
) = UpdateInfo(
    versionCode = versionCode,
    versionName = "1.8.0-$versionCode",
    apkUrl = "https://example.com/drive_assist.apk",
    changelog = "Changes in $versionCode",
    helperVersionCode = helperVersionCode,
    helperUrl = "https://example.com/modehelper_lite.apk",
)
