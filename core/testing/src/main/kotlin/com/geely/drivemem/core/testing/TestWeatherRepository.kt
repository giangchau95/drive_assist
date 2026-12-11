package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.weather.WeatherRepository
import com.geely.drivemem.core.model.weather.WeatherSnapshot
import com.geely.drivemem.core.model.weather.WeatherTimeZoneMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TestWeatherRepository(initial: WeatherSnapshot = WeatherSnapshot(null, emptyMap(), null)) : WeatherRepository {
    private val state = MutableStateFlow(initial)
    override val snapshot: StateFlow<WeatherSnapshot> = state
    var refreshCalls = 0

    fun set(value: WeatherSnapshot) {
        state.value = value
    }

    val zoneRequests = mutableListOf<Pair<WeatherTimeZoneMode, String?>>()

    override suspend fun setTimeZone(mode: WeatherTimeZoneMode, manualId: String?): WeatherSnapshot {
        zoneRequests += mode to manualId
        return state.value
    }

    var forcedRefreshCalls = 0

    override suspend fun refresh(): WeatherSnapshot {
        forcedRefreshCalls++
        return state.value
    }

    override suspend fun refreshIfStale(): WeatherSnapshot {
        refreshCalls++
        return state.value
    }
}
