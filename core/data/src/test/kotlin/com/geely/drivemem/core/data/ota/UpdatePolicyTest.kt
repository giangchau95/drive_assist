package com.geely.drivemem.core.data.ota

import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.VehicleState
import com.geely.drivemem.core.testing.testUpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {

    private val parkedIdle = VehicleState(parked = true, chargeActive = false)

    @Test
    fun `install needs park and no charging`() {
        assertNull(UpdatePolicy.installBlock(parkedIdle))
        assertEquals(OtaFailure.NotParked, UpdatePolicy.installBlock(VehicleState(false, false)))
        assertEquals(OtaFailure.Charging, UpdatePolicy.installBlock(VehicleState(true, true)))
        assertEquals(OtaFailure.VehicleStateUnknown, UpdatePolicy.installBlock(VehicleState.Unknown))
        assertEquals(OtaFailure.VehicleStateUnknown, UpdatePolicy.installBlock(VehicleState(true, null)))
    }

    @Test
    fun `uninstall needs park and a ModeHelper that knows UNINSTALL_ALL`() {
        val ok = InstalledVersions(1, "x", ModeHelperContract.MIN_VC_UNINSTALL_ALL)
        assertNull(UpdatePolicy.uninstallBlock(VehicleState(true, true), ok))
        assertEquals(OtaFailure.NotParked, UpdatePolicy.uninstallBlock(VehicleState(false, false), ok))
        assertEquals(
            OtaFailure.HelperMissingForUninstall,
            UpdatePolicy.uninstallBlock(parkedIdle, ok.copy(helperVersionCode = -1)),
        )
        assertEquals(
            OtaFailure.HelperOutdatedForUninstall,
            UpdatePolicy.uninstallBlock(parkedIdle, ok.copy(helperVersionCode = ModeHelperContract.MIN_VC_UNINSTALL_ALL - 1)),
        )
    }

    @Test
    fun `newer compares version codes`() {
        val installed = InstalledVersions(29_948_574, "1.7.5-29948574", 29_911_176)
        assertTrue(UpdatePolicy.isNewer(testUpdateInfo(versionCode = 29_948_575), installed))
        assertFalse(UpdatePolicy.isNewer(testUpdateInfo(versionCode = 29_948_574), installed))
    }

    @Test
    fun `helper outdated only when installed and older`() {
        val info = testUpdateInfo(helperVersionCode = 29_911_176)
        assertTrue(UpdatePolicy.helperOutdated(info, InstalledVersions(1, "x", 29_877_584)))
        assertFalse(UpdatePolicy.helperOutdated(info, InstalledVersions(1, "x", 29_911_176)))
        assertFalse(UpdatePolicy.helperOutdated(info, InstalledVersions(1, "x", -1)))
        assertFalse(UpdatePolicy.helperOutdated(info.copy(helperVersionCode = 0), InstalledVersions(1, "x", 1)))
        assertFalse(UpdatePolicy.helperOutdated(info.copy(helperUrl = "http://x"), InstalledVersions(1, "x", 1)))
    }

    @Test
    fun `cache buster appends v param`() {
        assertEquals("https://a/b.apk?v=7", UpdatePolicy.cacheBustedUrl("https://a/b.apk", 7))
        assertEquals("https://a/b.apk?x=1&v=7", UpdatePolicy.cacheBustedUrl("https://a/b.apk?x=1", 7))
    }

    @Test
    fun `auto check every 6 hours and only in park`() {
        val gap = UpdatePolicy.AUTO_CHECK_GAP_MS
        assertTrue(UpdatePolicy.autoCheckDue(gap, 0, parked = true))
        assertFalse(UpdatePolicy.autoCheckDue(gap - 1, 0, parked = true))
        assertFalse(UpdatePolicy.autoCheckDue(gap, 0, parked = false))
        assertFalse(UpdatePolicy.autoCheckDue(gap, 0, parked = null))
    }

    @Test
    fun `helper prompt respects snooze`() {
        assertTrue(UpdatePolicy.helperPromptDue(100, 100, parked = true, helperOutdated = true))
        assertFalse(UpdatePolicy.helperPromptDue(99, 100, parked = true, helperOutdated = true))
        assertFalse(UpdatePolicy.helperPromptDue(100, 0, parked = false, helperOutdated = true))
        assertFalse(UpdatePolicy.helperPromptDue(100, 0, parked = true, helperOutdated = false))
    }
}
