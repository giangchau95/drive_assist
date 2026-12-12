package com.geely.drivemem.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.dashboard.DashboardRepository
import com.geely.drivemem.core.data.weather.WeatherRepository
import com.geely.drivemem.core.data.home.ShortcutsRepository
import com.geely.drivemem.core.data.home.VolumeRepository
import com.geely.drivemem.core.data.home.SupplyVoltageRepository
import com.geely.drivemem.core.data.home.HomeSettingsRepository
import com.geely.drivemem.core.model.home.HomeLayout
import com.geely.drivemem.core.model.home.VolumeState
import com.geely.drivemem.core.model.dashboard.LiveCar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Home tab: live car values plus the stored numbers that matter most. */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val weather: WeatherRepository,
    private val volumeRepository: VolumeRepository,
    private val shortcuts: ShortcutsRepository,
    supplyVoltage: SupplyVoltageRepository,
    private val homeSettings: HomeSettingsRepository,
    private val tripMeters: com.geely.drivemem.core.data.home.TripMeterRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    /** Polls the car only while the home tab is on screen. */
    val live: StateFlow<LiveCar> = repository.live()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveCar())

    /**
     * Level just asked for, shown at once until the system reports it (or 1.5 s pass): the car
     * applies a volume change with a delay, and without this the slider and the -/+ keys jump
     * back to the old level for a moment.
     */
    private val requested = MutableStateFlow<Int?>(null)
    private var requestedTimeout: Job? = null

    /** Media volume, kept in sync while the Home tab is on screen. */
    val volume: StateFlow<VolumeState> = combine(volumeRepository.observe(), requested) { v, r ->
        if (r == null) v else {
            if (v.level == r) requested.compareAndSet(r, null)
            v.copy(level = r)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VolumeState())

    /** 12 V supply voltage for the header chip; null hides the chip. */
    val supplyVolts: StateFlow<Double?> = supplyVoltage.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)


    private var loadJob: Job? = null
    private var volumeJob: Job? = null

    init {
        load()
        viewModelScope.launch { repository.updates.collect { load() } }
        viewModelScope.launch { weather.snapshot.collect { w -> _uiState.update { it.copy(weather = w) } } }
        viewModelScope.launch { shortcuts.pinned.collect { p -> _uiState.update { it.copy(pinnedApps = p) } } }
        viewModelScope.launch { homeSettings.layout.collect { l -> _uiState.update { it.copy(layout = l) } } }
        viewModelScope.launch {
            tripMeters.meters.collect { m ->
                _uiState.update { it.copy(tripMeters = m) }
                refreshTrips()
            }
        }
        refreshWeather()
    }

    fun onAction(action: DashboardAction) {
        when (action) {
            DashboardAction.Resume -> {
                load()
                refreshWeather()
            }
            DashboardAction.OpenInspector, DashboardAction.OpenSystemDateSettings -> Unit // handled by the route
            DashboardAction.OpenTimeZone -> _uiState.update { it.copy(timeZoneDialog = true) }
            DashboardAction.CloseTimeZone -> _uiState.update { it.copy(timeZoneDialog = false) }
            DashboardAction.OpenWeather -> {
                _uiState.update { it.copy(weatherPanel = true) }
                refreshWeather()
            }
            DashboardAction.CloseWeather -> _uiState.update { it.copy(weatherPanel = false) }
            is DashboardAction.SetVolume -> setVolume(action.level)
            is DashboardAction.StepVolume -> setVolume(volume.value.level + action.delta)
            is DashboardAction.LaunchApp -> shortcuts.launch(action.packageName)
            DashboardAction.OpenAppPicker -> openPicker(launches = false)
            DashboardAction.OpenAllApps -> openPicker(launches = true)
            DashboardAction.CloseAppPicker -> _uiState.update { it.copy(appPicker = null) }
            is DashboardAction.TogglePin -> {
                val now = shortcuts.pinned.value.filter { !it.fixed }.map { it.packageName }
                shortcuts.setPinned(if (action.packageName in now) now - action.packageName else now + action.packageName)
            }
            DashboardAction.RefreshWeather -> {
                if (_uiState.value.weatherRefreshing) return
                _uiState.update { it.copy(weatherRefreshing = true) }
                viewModelScope.launch {
                    runCatching { weather.refresh() }
                    _uiState.update { it.copy(weatherRefreshing = false) }
                }
            }
            DashboardAction.ToggleArrange -> _uiState.update { it.copy(arranging = !it.arranging) }
            is DashboardAction.MoveCard -> homeSettings.setLayout(homeSettings.layout.value.move(action.card, action.delta))
            DashboardAction.ResetLayout -> homeSettings.setLayout(HomeLayout())
            is DashboardAction.SelectTrip -> _uiState.update { it.copy(tripSelected = action.id) }
            is DashboardAction.ResetTrip -> tripMeters.reset(action.id, System.currentTimeMillis(), live.value.odometerKm)
            is DashboardAction.SetTimeZone -> viewModelScope.launch {
                runCatching { weather.setTimeZone(action.mode, action.manualId) }
            }
        }
    }

    private fun openPicker(launches: Boolean) {
        viewModelScope.launch {
            val apps = runCatching { shortcuts.launchable() }.getOrDefault(emptyList())
            _uiState.update { it.copy(appPicker = apps, appPickerLaunches = launches) }
        }
    }

    private fun load() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            runCatching { repository.summary() }.onSuccess { s ->
                _uiState.update { it.copy(summary = s, today = s.today.date) }
            }
            refreshTrips()
        }
    }

    /**
     * Latest value wins: a slider drag sends many, only the last one needs to land. Writes are
     * spaced at least [VOLUME_WRITE_MS] apart so the car's audio service is not flooded.
     */
    private fun setVolume(level: Int) {
        val max = volume.value.max
        val target = if (max > 0) level.coerceIn(0, max) else level.coerceAtLeast(0)
        if (target == volume.value.level) return
        requested.value = target
        requestedTimeout?.cancel()
        requestedTimeout = viewModelScope.launch {
            kotlinx.coroutines.delay(1_500)
            requested.value = null
        }
        volumeJob?.cancel()
        volumeJob = viewModelScope.launch {
            val wait = VOLUME_WRITE_MS - (System.currentTimeMillis() - lastVolumeWrite)
            if (wait > 0) kotlinx.coroutines.delay(wait)
            lastVolumeWrite = System.currentTimeMillis()
            runCatching { volumeRepository.set(target) }
        }
    }

    private var lastVolumeWrite = 0L

    private var tripJob: Job? = null

    /** Trip A / B numbers since their reset points (counted from the recorded statistics). */
    private fun refreshTrips() {
        tripJob?.cancel()
        tripJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val odo = live.value.odometerKm
            val out = tripMeters.meters.value.mapValues { (_, m) ->
                runCatching { tripMeters.stats(m, odo, now) }.getOrDefault(com.geely.drivemem.core.model.home.TripMeterStats())
            }
            _uiState.update { it.copy(tripStats = out) }
        }
    }

    private fun refreshWeather() {
        viewModelScope.launch { runCatching { weather.refreshIfStale() } }
    }

    private companion object {
        const val VOLUME_WRITE_MS = 80L
    }
}
