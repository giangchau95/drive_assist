package com.geely.drivemem.core.data.weather

import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.model.weather.CurrentWeather
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import com.geely.drivemem.core.network.WeatherNetworkDataSource
import com.geely.drivemem.core.network.WeatherParser
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeatherRepositoryTest {
    private class FakeNetwork : WeatherNetworkDataSource {
        val forecasts = mutableListOf<Triple<Double, Double, Int>>()
        var ipCalls = 0
        var fail = false
        var days = listOf(day("2026-12-10", WeatherCondition.Rain), day("2026-12-11", WeatherCondition.Clear))

        override suspend fun ipLocation(): Pair<Double, Double> {
            ipCalls++
            return 21.03 to 105.85
        }

        override suspend fun forecast(lat: Double, lon: Double, pastDays: Int): WeatherParser.Forecast {
            if (fail) throw java.io.IOException("offline")
            forecasts += Triple(lat, lon, pastDays)
            return WeatherParser.Forecast(CurrentWeather(WeatherCondition.Clear, 30.0, 5.0, true, 0), days)
        }
    }

    private class MemoryStore : WeatherStore {
        var text: String? = null
        override fun read() = text
        override fun write(text: String) {
            this.text = text
        }
    }

    private var now = 1_000_000_000L
    private val network = FakeNetwork()
    private val store = MemoryStore()
    private var fix: Pair<Double, Double>? = null
    private val gps = object : GpsReader {
        override fun altitudeM(): Double? = null
        override fun latLon() = fix
    }

    private fun repo(dispatcher: kotlinx.coroutines.CoroutineDispatcher) =
        DefaultWeatherRepository(network, gps, store, Clock { now }, dispatcher)

    @Test
    fun `first fetch takes 92 days from the IP position, later ones a week, at most hourly`() = runTest {
        val repo = repo(StandardTestDispatcher(testScheduler))
        val s = repo.refreshIfStale()
        assertEquals(WeatherCondition.Rain, s.days["2026-12-10"]!!.condition)
        assertEquals("ip", s.source)
        assertEquals(listOf(Triple(21.03, 105.85, 92)), network.forecasts)

        now += 30 * 60 * 1000
        repo.refreshIfStale()
        assertEquals(1, network.forecasts.size)

        now += 31 * 60 * 1000
        fix = 10.8 to 106.7
        val s2 = repo.refreshIfStale()
        assertEquals(Triple(10.8, 106.7, 7), network.forecasts.last())
        assertEquals("gps", s2.source)
        assertEquals(1, network.ipCalls)
    }

    @Test
    fun `cache survives a restart and a failed fetch keeps it`() = runTest {
        repo(StandardTestDispatcher(testScheduler)).refreshIfStale()
        network.fail = true
        now += 2 * 60 * 60 * 1000
        val restarted = repo(StandardTestDispatcher(testScheduler))
        val s = restarted.refreshIfStale()
        assertEquals(2, s.days.size)
        assertNotNull(s.current)
        assertEquals("ip", s.source)
    }

    @Test
    fun `new days are merged into the old ones`() = runTest {
        val repo = repo(StandardTestDispatcher(testScheduler))
        repo.refreshIfStale()
        network.days = listOf(day("2026-12-11", WeatherCondition.Thunderstorm), day("2026-12-12", WeatherCondition.Fog))
        now += 2 * 60 * 60 * 1000
        val s = repo.refreshIfStale()
        assertEquals(listOf("2026-12-10", "2026-12-11", "2026-12-12"), s.days.keys.sorted())
        assertEquals(WeatherCondition.Thunderstorm, s.days["2026-12-11"]!!.condition)
    }

    private companion object {
        fun day(date: String, c: WeatherCondition) = DayWeather(date, c, 31.0, 24.0, 3.0, 10.0)
    }
}
