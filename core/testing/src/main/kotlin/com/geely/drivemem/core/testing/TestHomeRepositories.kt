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

class TestTpmsRepository(initial: List<com.geely.drivemem.core.model.home.TireReading>? = null) : com.geely.drivemem.core.data.home.TpmsRepository {
    val state = MutableStateFlow(initial)
    override fun observe(intervalMs: Long): Flow<List<com.geely.drivemem.core.model.home.TireReading>?> = state
}

class TestHomeSettingsRepository : com.geely.drivemem.core.data.home.HomeSettingsRepository {
    private val _tireCare = MutableStateFlow(com.geely.drivemem.core.model.home.TireCareSettings())
    override val tireCare: StateFlow<com.geely.drivemem.core.model.home.TireCareSettings> = _tireCare
    override fun setTireCare(value: com.geely.drivemem.core.model.home.TireCareSettings) {
        _tireCare.value = value
    }

    private val _layout = MutableStateFlow(com.geely.drivemem.core.model.home.HomeLayout())
    override val layout: StateFlow<com.geely.drivemem.core.model.home.HomeLayout> = _layout
    override fun setLayout(value: com.geely.drivemem.core.model.home.HomeLayout) {
        _layout.value = value
    }
}

class TestVehicleStatusRepository(
    initial: com.geely.drivemem.core.model.home.VehicleStatus = com.geely.drivemem.core.model.home.VehicleStatus(),
) : com.geely.drivemem.core.data.home.VehicleStatusRepository {
    val state = MutableStateFlow(initial)
    override fun observe(intervalMs: Long): Flow<com.geely.drivemem.core.model.home.VehicleStatus> = state
}

class TestTripMeterRepository : com.geely.drivemem.core.data.home.TripMeterRepository {
    private val _meters = MutableStateFlow(com.geely.drivemem.core.model.home.TripMeterId.entries.associateWith { com.geely.drivemem.core.model.home.TripMeter(it) })
    override val meters: StateFlow<Map<com.geely.drivemem.core.model.home.TripMeterId, com.geely.drivemem.core.model.home.TripMeter>> = _meters
    override fun reset(id: com.geely.drivemem.core.model.home.TripMeterId, nowMs: Long, odoKm: Double?) {
        _meters.value = _meters.value + (id to com.geely.drivemem.core.model.home.TripMeter(id, nowMs, odoKm))
    }
    override suspend fun stats(meter: com.geely.drivemem.core.model.home.TripMeter, liveOdoKm: Double?, nowMs: Long) =
        if (meter.started) com.geely.drivemem.core.model.home.TripMeterStats(distanceKm = 12.0, energyKwh = 1.8) else com.geely.drivemem.core.model.home.TripMeterStats()
}
