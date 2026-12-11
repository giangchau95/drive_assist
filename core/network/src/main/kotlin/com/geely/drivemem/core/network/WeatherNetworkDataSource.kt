package com.geely.drivemem.core.network

import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject

/**
 * Weather for the car's approximate position: open-meteo (no key) and, without a GPS fix,
 * geojs for a city-level position from the IP. Only the rounded position is sent.
 */
interface WeatherNetworkDataSource {
    suspend fun ipLocation(): WeatherParser.IpGeo

    /** [timeZone]: an IANA id, or "auto" for the zone at the position. Dates in the answer are in that zone. */
    suspend fun forecast(lat: Double, lon: Double, pastDays: Int, timeZone: String): WeatherParser.Forecast
}

internal class HttpWeatherNetworkDataSource @Inject constructor(
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : WeatherNetworkDataSource {

    override suspend fun ipLocation(): WeatherParser.IpGeo = withContext(io) {
        WeatherParser.ipLocation(get(WeatherEndpoints.IP_GEO))
    }

    override suspend fun forecast(lat: Double, lon: Double, pastDays: Int, timeZone: String): WeatherParser.Forecast = withContext(io) {
        WeatherParser.forecast(get(WeatherEndpoints.forecastUrl(lat, lon, pastDays, timeZone)), System.currentTimeMillis())
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "DriveAssist")
            val code = conn.responseCode
            if (code != 200) throw IOException("HTTP $code")
            return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }
}

object WeatherEndpoints {
    /** Hourly tiles in the weather panel: now plus the next 7 hours. */
    const val HOURS = 8

    const val IP_GEO = "https://get.geojs.io/v1/ip/geo.json"

    /** Position rounded to 0.01° (about 1 km): enough for weather, less precise than the fix. */
    fun forecastUrl(lat: Double, lon: Double, pastDays: Int, timeZone: String = "auto"): String = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
            "&current=temperature_2m,weather_code,wind_speed_10m,is_day,apparent_temperature,relative_humidity_2m,uv_index" +
            "&hourly=temperature_2m,weather_code,is_day,precipitation_probability&forecast_hours=$HOURS" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,wind_speed_10m_max,precipitation_probability_max" +
            "&timezone=%s&past_days=%d&forecast_days=7",
        lat, lon, java.net.URLEncoder.encode(timeZone, "UTF-8"), pastDays.coerceIn(0, 92),
    )
}
