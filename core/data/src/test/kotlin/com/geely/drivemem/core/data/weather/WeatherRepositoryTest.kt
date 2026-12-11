package com.geely.drivemem.core.data.weather

import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.model.weather.CurrentWeather
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import com.geely.drivemem.core.model.weather.WeatherTimeZoneMode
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
        val zones = mutableListOf<String>()
        var ipZone: String? = "Asia/Ho_Chi_Minh"
        var ipCalls = 0
        var place: String? = null
        var hours = emptyList<com.geely.drivemem.core.model.weather.HourWeather>()
        var fail = false
        var days = listOf(day("2026-12-10", WeatherCondition.Rain), day("2026-12-11", WeatherCondition.Clear))

        override suspend fun ipLocation(): WeatherParser.IpGeo {
            ipCalls++
            return WeatherParser.IpGeo(21.03, 105.85, ipZone, place)
        }

        override suspend fun forecast(lat: Double, lon: Double, pastDays: Int, timeZone: String): WeatherParser.Forecast {
            if (fail) throw java.io.IOException("offline")
            forecasts += Triple(lat, lon, pastDays)
            zones += timeZone
            val resolved = if (timeZone == "auto") "Asia/Ho_Chi_Minh" else timeZone
            return WeatherParser.Forecast(CurrentWeather(WeatherCondition.Clear, 30.0, 5.0, true, 0, humidityPct = 60), days, resolved, hours)
        }
    }

    private class MemoryStore : WeatherStore {
        var text: String? = null
        override fun read() = text
        override fun write(text: String) {
            this.text = text
        }
    }

    private var now = 1_796_000_000_000L
    private val network = FakeNetwork()
    private val store = MemoryStore()
    private var fix: Pair<Double, Double>? = null
    private val gps = object : GpsReader {
        override fun altitudeM(): Double? = null
        override fun latLon() = fix
    }

    private var deviceZone = "Asia/Ho_Chi_Minh"

    private fun repo(dispatcher: kotlinx.coroutines.CoroutineDispatcher) =
        DefaultWeatherRepository(network, gps, store, DeviceTimeZone { deviceZone }, Clock { now }, dispatcher)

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
    fun `panel data survives a restart and refresh fetches right away`() = runTest {
        network.place = "Hanoi, Hanoi"
        network.hours = listOf(com.geely.drivemem.core.model.weather.HourWeather("2026-12-11T07:00", WeatherCondition.Rain, 24.0, true, 70))
        val repo = repo(StandardTestDispatcher(testScheduler))
        repo.refreshIfStale()
        repo.refresh()
        assertEquals(2, network.forecasts.size)
        val s = repo(StandardTestDispatcher(testScheduler)).also { network.fail = true }.refreshIfStale()
        assertEquals("Hanoi, Hanoi", s.place)
        assertEquals(70, s.hours.single().rainChancePct)
        assertEquals(60, s.current!!.humidityPct)
        assertEquals(now, s.fetchedAtMs)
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

    @Test
    fun `days follow the head unit zone by default and refetch when it changes`() = runTest {
        val repo = repo(StandardTestDispatcher(testScheduler))
        val s = repo.refreshIfStale()
        assertEquals(listOf("Asia/Ho_Chi_Minh"), network.zones)
        val tz = s.timeZone!!
        assertEquals(WeatherTimeZoneMode.HeadUnit, tz.mode)
        assertEquals("Asia/Ho_Chi_Minh", tz.effectiveId)
        assertEquals(false, tz.headUnitMismatch)
        assertEquals(false, tz.daysDifferFromStats)

        // Head unit set to UTC by mistake: weather follows it (days still match the statistics) and flags it.
        deviceZone = "UTC"
        now += 60_000
        val s2 = repo.refreshIfStale()
        assertEquals("UTC", network.zones.last())
        assertEquals(92, network.forecasts.last().third)
        assertEquals(true, s2.timeZone!!.headUnitMismatch)
        assertEquals(false, s2.timeZone!!.daysDifferFromStats)
    }

    @Test
    fun `manual and location zones`() = runTest {
        deviceZone = "UTC"
        val repo = repo(StandardTestDispatcher(testScheduler))
        repo.refreshIfStale()
        val manual = repo.setTimeZone(WeatherTimeZoneMode.Manual, "Asia/Bangkok")
        assertEquals("Asia/Bangkok", network.zones.last())
        assertEquals("Asia/Bangkok", manual.timeZone!!.effectiveId)
        assertEquals(true, manual.timeZone!!.daysDifferFromStats)

        val location = repo.setTimeZone(WeatherTimeZoneMode.Location)
        assertEquals("auto", network.zones.last())
        assertEquals("Asia/Ho_Chi_Minh", location.timeZone!!.effectiveId)

        // The choice survives a restart.
        now += 60_000
        val restarted = repo(StandardTestDispatcher(testScheduler)).refreshIfStale()
        assertEquals(WeatherTimeZoneMode.Location, restarted.timeZone!!.mode)
        assertEquals("Asia/Bangkok", restarted.timeZone!!.manualId)
    }

    @Test
    fun `offset labels`() {
        val t = 1_796_000_000_000L // 2026
        assertEquals("UTC+7", WeatherTimeZones.offsetLabel("Asia/Ho_Chi_Minh", t))
        assertEquals("UTC+5:30", WeatherTimeZones.offsetLabel("Asia/Kolkata", t))
        assertEquals(true, WeatherTimeZones.sameOffset("Asia/Bangkok", "Asia/Ho_Chi_Minh", t))
    }

    private companion object {
        fun day(date: String, c: WeatherCondition) = DayWeather(date, c, 31.0, 24.0, 3.0, 10.0)
    }
}
