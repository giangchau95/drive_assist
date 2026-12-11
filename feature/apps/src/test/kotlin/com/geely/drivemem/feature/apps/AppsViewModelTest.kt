package com.geely.drivemem.feature.apps

import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.UpdateCheck
import com.geely.drivemem.core.model.UpdateInfo
import com.geely.drivemem.core.model.apps.InstalledApp
import com.geely.drivemem.core.model.apps.StoreBlock
import com.geely.drivemem.core.model.apps.StoreStatus
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestAppsRepository
import com.geely.drivemem.core.testing.TestUpdateRepository
import com.geely.drivemem.core.testing.testApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestAppsRepository()
    private val updates = TestUpdateRepository()
    private var now = 1_000_000L
    private val clock = Clock { now }

    private fun vm() = AppsViewModel(repo, updates, clock)

    @Test
    fun `loads the catalog and marks installed and updatable apps`() = runTest(main.testDispatcher) {
        repo.installedApps["com.example.music"] = InstalledApp(10, "1.0")
        val vm = vm()
        runCurrent()
        val cards = vm.uiState.value.cards
        assertEquals(2, cards.size)
        assertEquals(AppCard.Badge.Update, cards[0].badge)
        assertEquals("v1.0  →  v2.0  ·  25 MB", cards[0].versionLine)
        assertEquals(AppCard.Badge.NotInstalled, cards[1].badge)
        assertEquals("v2.0  ·  25 MB", cards[1].versionLine)
        assertFalse(vm.uiState.value.loading)
    }

    @Test
    fun `catalog failure shows the error in the hint`() = runTest(main.testDispatcher) {
        repo.catalogError = java.io.IOException("HTTP 404")
        val vm = vm()
        runCurrent()
        assertEquals("Could not load the app list: HTTP 404", vm.uiState.value.hint)
    }

    @Test
    fun `install sends to ModeHelper and follows its status`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        vm.onAction(AppsAction.Install("com.example.maps"))
        assertEquals(listOf("install:com.example.maps"), repo.sent)
        assertEquals("Starting", vm.uiState.value.cards[1].progressLine)
        repo.emitStatus("com.example.maps", StoreStatus("download", "12 / 25 MB", 48))
        runCurrent()
        val card = vm.uiState.value.cards[1]
        assertEquals("Downloading 48%  ·  12 / 25 MB", card.progressLine)
        assertEquals(0.48f, card.progress)
        repo.installedApps["com.example.maps"] = InstalledApp(20, "2.0")
        repo.emitStatus("com.example.maps", StoreStatus("done", null, 100))
        runCurrent()
        assertEquals(AppCard.Badge.Installed, vm.uiState.value.cards[1].badge)
        assertFalse(vm.uiState.value.cards[1].working)
    }

    @Test
    fun `no answer from ModeHelper within 20 s becomes an error`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        vm.onAction(AppsAction.Install("com.example.maps"))
        now += 21_500
        advanceTimeBy(21_500)
        runCurrent()
        val card = vm.uiState.value.cards[1]
        assertTrue(card.failed)
        assertEquals(AppsText.NO_RESPONSE, card.noteLine)
    }

    @Test
    fun `blocked install shows the reason, old helper asks to update it`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        repo.block = StoreBlock.NotParked
        vm.onAction(AppsAction.Install("com.example.maps"))
        assertEquals("Blocked: vehicle is not in Park.", vm.uiState.value.cards[1].noteLine)
        assertFalse(vm.uiState.value.helperPrompt)

        repo.block = StoreBlock.HelperOutdated
        vm.onAction(AppsAction.Install("com.example.maps"))
        assertTrue(vm.uiState.value.helperPrompt)
        updates.nextCheck = Result.success(
            UpdateCheck(UpdateInfo(1, "x", "https://a", "", 29_999_999, "https://h"), false, true, 0),
        )
        updates.helperResult = OtaActionResult.Started
        vm.onAction(AppsAction.HelperUpdate)
        runCurrent()
        assertFalse(vm.uiState.value.helperPrompt)
        assertEquals(1, updates.helperRequests.size)
        assertEquals(AppsText.HELPER_UPDATING, vm.uiState.value.notice)
        assertTrue(repo.sent.isEmpty())
    }

    @Test
    fun `uninstall asks first and only then sends`() = runTest(main.testDispatcher) {
        repo.installedApps["com.example.maps"] = InstalledApp(20, "2.0")
        val vm = vm()
        runCurrent()
        vm.onAction(AppsAction.RequestUninstall("com.example.maps"))
        assertEquals("com.example.maps", vm.uiState.value.confirmUninstall?.app?.pkg)
        assertTrue(repo.sent.isEmpty())
        vm.onAction(AppsAction.ConfirmUninstall)
        assertNull(vm.uiState.value.confirmUninstall)
        assertEquals(listOf("uninstall:com.example.maps"), repo.sent)
    }

    @Test
    fun `open without launcher shows a notice`() = runTest(main.testDispatcher) {
        val vm = vm()
        runCurrent()
        repo.canOpen = false
        vm.onAction(AppsAction.Open("com.example.music"))
        assertEquals(AppsText.NO_LAUNCHER, vm.uiState.value.notice)
    }

    @Test
    fun `columns follow the screen width like AppsView`() {
        assertEquals(1, columnsFor(400))
        assertEquals(3, columnsFor(1280))
        assertEquals(4, columnsFor(1650))
        assertEquals(4, columnsFor(2560))
    }

    @Test
    fun `apps without an APK say so`() {
        val card = AppCard(testApp("com.example.x", hasApk = false), null, null)
        assertEquals(AppCard.Badge.NotAvailable, card.badge)
        assertEquals("The APK has not been added to the catalog yet.", card.noteLine)
        assertEquals("", card.versionLine)
    }
}
