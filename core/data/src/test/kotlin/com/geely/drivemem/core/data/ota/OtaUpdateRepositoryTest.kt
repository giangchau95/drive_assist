package com.geely.drivemem.core.data.ota

import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.UpdateInfo
import com.geely.drivemem.core.model.VehicleState
import com.geely.drivemem.core.network.OtaNetworkDataSource
import com.geely.drivemem.core.prefs.UserPrefs
import com.geely.drivemem.core.testing.testUpdateInfo
import com.geely.drivemem.core.vehicle.FakeVehicleStateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class OtaUpdateRepositoryTest {

    private var now = 1_000_000_000L
    private var remote: () -> UpdateInfo = { testUpdateInfo(versionCode = 200) }
    private var installed = InstalledVersions(100, "1.8.0-100", 29_877_584)
    private val sent = mutableListOf<String>()
    private val vehicle = FakeVehicleStateRepository(VehicleState(parked = true, chargeActive = false))
    private val prefs = object : UserPrefs {
        var snooze = 0L
        override val appearance: Flow<Appearance> = flowOf(Appearance.Dark)
        override fun setAppearance(value: Appearance) = Unit
        override val language: Flow<com.geely.drivemem.core.model.AppLanguage> = flowOf(com.geely.drivemem.core.model.AppLanguage.English)
        override fun setLanguage(value: com.geely.drivemem.core.model.AppLanguage) = Unit
        override fun helperSnoozeUntilMs() = snooze
        override fun setHelperSnoozeUntilMs(value: Long) { snooze = value }
    }

    private val repo = OtaUpdateRepository(
        network = object : OtaNetworkDataSource {
            override suspend fun fetchVersionInfo() = remote()
        },
        versions = { installed },
        modeHelper = object : ModeHelperClient {
            override fun requestInstall(url: String) { sent += "install:$url" }
            override fun requestUninstallAll() { sent += "uninstall" }
        },
        vehicle = vehicle,
        prefs = prefs,
        clock = Clock { now },
    )

    @Test
    fun `check publishes the result`() = runTest {
        val check = repo.check().getOrThrow()
        assertTrue(check.newer)
        assertTrue(check.helperOutdated)
        assertEquals(check, repo.latest.value)
    }

    @Test
    fun `failed check keeps the previous result`() = runTest {
        repo.check()
        remote = { throw IOException("HTTP 404") }
        assertTrue(repo.check().isFailure)
        assertEquals(200, repo.latest.value?.info?.versionCode)
    }

    @Test
    fun `install sends a cache busted url to ModeHelper`() {
        val result = repo.installUpdate(testUpdateInfo(versionCode = 200))
        assertEquals(OtaActionResult.Started, result)
        assertEquals(listOf("install:https://example.com/drive_assist.apk?v=200"), sent)
    }

    @Test
    fun `install is blocked while charging and when ModeHelper is missing`() {
        vehicle.set(VehicleState(parked = true, chargeActive = true))
        assertEquals(OtaActionResult.Failed(OtaFailure.Charging), repo.installUpdate(testUpdateInfo()))
        vehicle.set(VehicleState(parked = true, chargeActive = false))
        installed = installed.copy(helperVersionCode = -1)
        assertEquals(OtaActionResult.Failed(OtaFailure.HelperMissing), repo.installUpdate(testUpdateInfo()))
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `auto check runs once per 6 hours`() = runTest {
        assertEquals(200, repo.autoCheckIfDue()?.info?.versionCode)
        now += UpdatePolicy.AUTO_CHECK_GAP_MS - 1
        assertNull(repo.autoCheckIfDue())
        now += 1
        assertEquals(200, repo.autoCheckIfDue()?.info?.versionCode)
    }

    @Test
    fun `snooze hides the helper prompt for 24 hours`() = runTest {
        val check = repo.check().getOrThrow()
        assertTrue(repo.helperPromptDue(check))
        repo.snoozeHelperPrompt()
        assertEquals(now + UpdatePolicy.HELPER_SNOOZE_MS, prefs.snooze)
        now += UpdatePolicy.HELPER_SNOOZE_MS
        assertTrue(repo.helperPromptDue(check))
    }
}
