package com.geely.drivemem.feature.update

import com.geely.drivemem.core.data.ota.UpdatePolicy
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.UpdateCheck
import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestUpdateRepository
import com.geely.drivemem.core.testing.testUpdateInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class UpdateViewModelTest {

    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestUpdateRepository()
    private val newer = testUpdateInfo(versionCode = 200)

    private fun check(info: com.geely.drivemem.core.model.UpdateInfo, newer: Boolean) =
        UpdateCheck(info, newer = newer, helperOutdated = false, checkedAtMs = 0)

    @Test
    fun `opening the tab checks and shows a newer release`() = runTest(main.testDispatcher) {
        repo.checkGate = CompletableDeferred()
        repo.nextCheck = Result.success(check(newer, newer = true))
        val vm = UpdateViewModel(repo)
        assertEquals(UpdateStatus.Checking, vm.uiState.value.status)

        repo.checkGate!!.complete(Unit)
        runCurrent()
        assertEquals(UpdateStatus.Available(newer), vm.uiState.value.status)
        assertTrue(vm.uiState.value.canInstall)
        assertEquals(1, repo.checkCalls)
    }

    @Test
    fun `a newer release already known is shown without checking again`() = runTest(main.testDispatcher) {
        repo.emitLatest(check(newer, newer = true))
        val vm = UpdateViewModel(repo)
        runCurrent()
        assertEquals(UpdateStatus.Available(newer), vm.uiState.value.status)
        assertEquals(0, repo.checkCalls)
    }

    @Test
    fun `check failure shows the error`() = runTest(main.testDispatcher) {
        repo.nextCheck = Result.failure(IOException("HTTP 503"))
        val vm = UpdateViewModel(repo)
        runCurrent()
        assertEquals(UpdateStatus.CheckFailed("HTTP 503"), vm.uiState.value.status)
        assertFalse(vm.uiState.value.canInstall)
    }

    @Test
    fun `install starts and warns after 90 seconds`() = runTest(main.testDispatcher) {
        repo.nextCheck = Result.success(check(newer, newer = true))
        val vm = UpdateViewModel(repo)
        runCurrent()

        vm.onAction(UpdateAction.InstallNow)
        assertEquals(listOf(newer), repo.installRequests)
        assertEquals(UpdateStatus.Installing(newer), vm.uiState.value.status)
        assertFalse(vm.uiState.value.canCheck)

        advanceTimeBy(UpdatePolicy.INSTALL_TIMEOUT_MS + 1)
        assertEquals(UpdateStatus.InstallTimedOut(newer), vm.uiState.value.status)
        assertTrue(vm.uiState.value.canCheck)
    }

    @Test
    fun `blocked install shows the reason and keeps the button`() = runTest(main.testDispatcher) {
        repo.nextCheck = Result.success(check(newer, newer = true))
        val blocked = OtaActionResult.Failed(OtaFailure.NotParked)
        repo.installResult = blocked
        val vm = UpdateViewModel(repo)
        runCurrent()

        vm.onAction(UpdateAction.InstallNow)
        assertEquals(UpdateStatus.ActionFailed(blocked, retryInstall = true), vm.uiState.value.status)
        assertTrue(vm.uiState.value.canInstall)
    }

    @Test
    fun `uninstall asks for confirmation first`() = runTest(main.testDispatcher) {
        repo.nextCheck = Result.success(check(newer, newer = false))
        val vm = UpdateViewModel(repo)
        runCurrent()

        vm.onAction(UpdateAction.RequestUninstall)
        assertTrue(vm.uiState.value.confirmingUninstall)
        assertEquals(0, repo.uninstallCalls)

        vm.onAction(UpdateAction.ConfirmUninstall)
        assertFalse(vm.uiState.value.confirmingUninstall)
        assertEquals(1, repo.uninstallCalls)
        assertEquals(UpdateStatus.Uninstalling, vm.uiState.value.status)
    }
}
