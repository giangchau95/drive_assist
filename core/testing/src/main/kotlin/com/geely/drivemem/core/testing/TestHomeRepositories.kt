package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.home.ShortcutsRepository
import com.geely.drivemem.core.data.home.VolumeRepository
import com.geely.drivemem.core.model.home.LauncherApp
import com.geely.drivemem.core.model.home.VolumeState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TestVolumeRepository(initial: VolumeState = VolumeState(12, 30, true, "system")) : VolumeRepository {
    val state = MutableStateFlow(initial)
    val writes = mutableListOf<Int>()
    override fun observe(): Flow<VolumeState> = state
    override suspend fun set(level: Int): VolumeState {
        writes += level
        state.value = state.value.copy(level = level.coerceIn(0, state.value.max))
        return state.value
    }
}

class TestShortcutsRepository(
    private val apps: List<LauncherApp> = emptyList(),
    pinned: List<LauncherApp> = emptyList(),
) : ShortcutsRepository {
    private val _pinned = MutableStateFlow(pinned)
    override val pinned: StateFlow<List<LauncherApp>> = _pinned
    val launched = mutableListOf<String>()
    override suspend fun launchable(): List<LauncherApp> = apps
    override fun setPinned(packages: List<String>) {
        _pinned.value = packages.map { p -> apps.firstOrNull { it.packageName == p } ?: LauncherApp(p, p) }
    }
    override fun launch(packageName: String): Boolean {
        launched += packageName
        return true
    }
}

class TestSupplyVoltageRepository(initial: Double? = 13.9) : com.geely.drivemem.core.data.home.SupplyVoltageRepository {
    val state = MutableStateFlow(initial)
    override fun observe(): Flow<Double?> = state
}
