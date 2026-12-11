package com.geely.drivemem.core.network

import com.geely.drivemem.core.model.weather.CurrentWeather
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

/** Parses open-meteo /v1/forecast and geojs /v1/ip/geo.json responses. */
object WeatherParser {

    /** [timeZone]: the zone the dates are in, as open-meteo echoes it (resolved when "auto" was asked). */
    data class Forecast(val current: CurrentWeather?, val days: List<DayWeather>, val timeZone: String? = null)

    /** City-level position from the IP, with the IANA time zone there when geojs knows it. */
    data class IpGeo(val lat: Double, val lon: Double, val timeZone: String?)

    fun forecast(text: String, nowMs: Long): Forecast {
        val root = Json.parseToJsonElement(text).jsonObject
        val current = (root["current"] as? JsonObject)?.let { c ->
            CurrentWeather(
                condition = WeatherCondition.fromWmo(c.number("weather_code")?.toInt()),
                tempC = c.number("temperature_2m"),
                windKmh = c.number("wind_speed_10m"),
                isDay = c.number("is_day")?.toInt() != 0,
                fetchedAtMs = nowMs,
            )
        }
        val daily = root["daily"] as? JsonObject
        val dates = (daily?.get("time") as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }.orEmpty()
        val days = dates.mapIndexedNotNull { i, date ->
            if (date.isEmpty()) return@mapIndexedNotNull null
            DayWeather(
                date = date,
                condition = WeatherCondition.fromWmo(daily.at("weather_code", i)?.toInt()),
                tempMaxC = daily.at("temperature_2m_max", i),
                tempMinC = daily.at("temperature_2m_min", i),
                precipitationMm = daily.at("precipitation_sum", i),
                windMaxKmh = daily.at("wind_speed_10m_max", i),
            )
        }
        return Forecast(current, days, (root["timezone"] as? JsonPrimitive)?.contentOrNull)
    }

    /** geojs sends latitude/longitude as strings. */
    fun ipLocation(text: String): IpGeo {
        val root = Json.parseToJsonElement(text).jsonObject
        val lat = root.number("latitude") ?: throw IllegalArgumentException("no latitude")
        val lon = root.number("longitude") ?: throw IllegalArgumentException("no longitude")
        val tz = (root["timezone"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        return IpGeo(lat, lon, tz)
    }

    private fun JsonObject.number(key: String): Double? {
        val p = this[key] as? JsonPrimitive ?: return null
        return p.doubleOrNull ?: p.contentOrNull?.toDoubleOrNull()
    }

    private fun JsonObject?.at(key: String, i: Int): Double? {
        val arr = this?.get(key) as? JsonArray ?: return null
        val p = arr.getOrNull(i) as? JsonPrimitive ?: return null
        return p.doubleOrNull
    }
}
