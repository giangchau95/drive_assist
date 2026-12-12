package com.geely.drivemem.feature.inspector

import com.geely.drivemem.core.testing.MainDispatcherRule
import com.geely.drivemem.core.testing.TestPackageInspectorRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PackagesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = TestPackageInspectorRepository()

    @Test
    fun `shows projection candidates open, filters, searches and opens`() = runTest(main.testDispatcher) {
        val vm = PackagesViewModel(repo)
        runCurrent()
        assertEquals(1, repo.scans)
        assertEquals(listOf("com.ecarx.carplay"), vm.uiState.value.visible.map { it.packageName })
        assertEquals(setOf("com.ecarx.carplay"), vm.uiState.value.expanded)
        vm.onAction(PackagesAction.Filter(PackageFilter.All))
        assertEquals(2, vm.uiState.value.visible.size)
        vm.onAction(PackagesAction.Query("MainActivity"))
        assertEquals(listOf("com.flyme.auto.music"), vm.uiState.value.visible.map { it.packageName })
        vm.onAction(PackagesAction.Toggle("com.flyme.auto.music"))
        assertTrue("com.flyme.auto.music" in vm.uiState.value.expanded)
        val carplay = repo.packages.first().activities.first()
        vm.onAction(PackagesAction.Open("com.ecarx.carplay", carplay))
        assertEquals(listOf("com.ecarx.carplay/com.ecarx.carplay.ui.CarPlayActivity"), repo.opened)
        assertEquals("Opened CarPlayActivity", vm.uiState.value.notice)
        assertTrue(vm.uiState.value.summary.contains("2 packages, 1 projection"))
    }

    @Test
    fun `searches code of all packages and opens in a window`() = runTest(main.testDispatcher) {
        val vm = PackagesViewModel(repo)
        runCurrent()
        vm.onAction(PackagesAction.OpenCodeSearch)
        vm.onAction(PackagesAction.CodePattern("njda"))
        vm.onAction(PackagesAction.RunCodeSearch)
        runCurrent()
        assertEquals(listOf("com.flyme.auto.music" to "com.njda.carplay.action.SHOW"), vm.uiState.value.code!!.results)
        // The default package filter only leaves com.njda.carplay out; the fake has neither.
        assertEquals(2, repo.searches.single().first.size)
        vm.onAction(PackagesAction.SendBroadcast)
        assertEquals(listOf("com.njda.carplay.foreground"), repo.broadcasts)
        val carplay = repo.packages.first().activities.first()
        vm.onAction(PackagesAction.Open("com.ecarx.carplay", carplay, intArrayOf(0, 80, 1920, 970)))
        assertEquals("com.ecarx.carplay/com.ecarx.carplay.ui.CarPlayActivity 0,80,1920,970", repo.opened.single())
    }
}
