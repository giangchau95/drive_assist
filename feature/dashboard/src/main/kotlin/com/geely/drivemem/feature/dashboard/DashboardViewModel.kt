package com.geely.drivemem.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.dashboard.DashboardRepository
import com.geely.drivemem.core.data.weather.WeatherRepository
import com.geely.drivemem.core.model.dashboard.LiveCar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Home tab: live car values plus the stored numbers that matter most. */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val weather: WeatherRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    /** Polls the car only while the home tab is on screen. */
    val live: StateFlow<LiveCar> = repository.live()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveCar())

    private var loadJob: Job? = null

    init {
        load()
        viewModelScope.launch { repository.updates.collect { load() } }
        viewModelScope.launch { weather.snapshot.collect { w -> _uiState.update { it.copy(weather = w) } } }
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
            DashboardAction.RefreshWeather -> {
                if (_uiState.value.weatherRefreshing) return
                _uiState.update { it.copy(weatherRefreshing = true) }
                viewModelScope.launch {
                    runCatching { weather.refresh() }
                    _uiState.update { it.copy(weatherRefreshing = false) }
                }
            }
            is DashboardAction.SetTimeZone -> viewModelScope.launch {
                runCatching { weather.setTimeZone(action.mode, action.manualId) }
            }
        }
    }

    private fun load() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            runCatching { repository.summary() }.onSuccess { s ->
                _uiState.update { it.copy(summary = s, today = s.today.date) }
            }
        }
    }

    private fun refreshWeather() {
        viewModelScope.launch { runCatching { weather.refreshIfStale() } }
    }
}
