package com.geely.drivemem.core.network

import com.geely.drivemem.core.model.weather.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherParserTest {
    @Test
    fun `parses current and daily blocks`() {
        val f = WeatherParser.forecast(
            """
            {"latitude":10.78,"longitude":106.7,"timezone":"Asia/Bangkok","utc_offset_seconds":25200,
             "current":{"time":"2026-12-11T14:00","temperature_2m":31.4,"weather_code":80,"wind_speed_10m":9.2,"is_day":1},
             "daily":{"time":["2026-12-10","2026-12-11"],
                      "weather_code":[3,95],
                      "temperature_2m_max":[32.1,30.0],
                      "temperature_2m_min":[24.0,null],
                      "precipitation_sum":[0.0,18.3],
                      "wind_speed_10m_max":[12.0,25.5]}}
            """.trimIndent(),
            nowMs = 5,
        )
        val c = f.current!!
        assertEquals(WeatherCondition.Rain, c.condition)
        assertEquals(31.4, c.tempC!!, 1e-9)
        assertEquals(5L, c.fetchedAtMs)
        assertEquals("Asia/Bangkok", f.timeZone)
        assertEquals(listOf("2026-12-10", "2026-12-11"), f.days.map { it.date })
        assertEquals(WeatherCondition.Thunderstorm, f.days[1].condition)
        assertNull(f.days[1].tempMinC)
        assertEquals("Cloudy · 24–32°C", f.days[0].summary)
        assertEquals("Thunderstorm · 18 mm", f.days[1].summary)
    }

    @Test
    fun `night flag and missing blocks`() {
        val f = WeatherParser.forecast("""{"current":{"weather_code":0,"is_day":0}}""", 0)
        assertFalse(f.current!!.isDay)
        assertEquals(emptyList<Any>(), f.days)
    }

    @Test
    fun `geojs sends strings`() {
        val geo = WeatherParser.ipLocation("""{"latitude":"10.8231","longitude":"106.6297","city":"x","timezone":"Asia/Ho_Chi_Minh"}""")
        assertEquals(WeatherParser.IpGeo(10.8231, 106.6297, "Asia/Ho_Chi_Minh", "x"), geo)
    }

    @Test
    fun `position is rounded to about a kilometre`() {
        val url = WeatherEndpoints.forecastUrl(10.823456, 106.629789, 200, "Asia/Ho_Chi_Minh")
        assertEquals(true, url.contains("timezone=Asia%2FHo_Chi_Minh"))
        assertEquals(true, url.contains("latitude=10.82&longitude=106.63"))
        assertEquals(true, url.contains("past_days=92"))
    }

    @Test
    fun `panel fields hourly and rain chance`() {
        val f = WeatherParser.forecast(
            """
            {"timezone":"Asia/Ho_Chi_Minh",
             "current":{"temperature_2m":31.2,"weather_code":2,"wind_speed_10m":5,"is_day":0,
                        "apparent_temperature":35.4,"relative_humidity_2m":63,"uv_index":0},
             "hourly":{"time":["2026-12-11T06:00","2026-12-11T07:00"],"temperature_2m":[27.1,28.4],
                       "weather_code":[0,61],"is_day":[0,1],"precipitation_probability":[5,40]},
             "daily":{"time":["2026-12-11"],"weather_code":[2],"temperature_2m_max":[36],"temperature_2m_min":[27],
                      "precipitation_sum":[0],"wind_speed_10m_max":[10],"precipitation_probability_max":[84]}}
            """.trimIndent(),
            5,
        )
        val c = f.current!!
        assertEquals(35.4, c.feelsLikeC)
        assertEquals(63, c.humidityPct)
        assertEquals(0.0, c.uvIndex)
        assertEquals(2, f.hours.size)
        assertEquals("07:00", f.hours[1].clock)
        assertEquals(com.geely.drivemem.core.model.weather.WeatherCondition.Rain, f.hours[1].condition)
        assertEquals(40, f.hours[1].rainChancePct)
        assertEquals(84, f.days.single().rainChancePct)
    }

    @Test
    fun `geojs place joins city and region`() {
        val geo = WeatherParser.ipLocation("""{"latitude":"10.8","longitude":"106.6","city":"Ho Chi Minh City","region":"Ho Chi Minh"}""")
        assertEquals("Ho Chi Minh City, Ho Chi Minh", geo.place)
    }
}
