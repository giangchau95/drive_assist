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
        assertEquals(WeatherParser.IpGeo(10.8231, 106.6297, "Asia/Ho_Chi_Minh"), geo)
    }

    @Test
    fun `position is rounded to about a kilometre`() {
        val url = WeatherEndpoints.forecastUrl(10.823456, 106.629789, 200, "Asia/Ho_Chi_Minh")
        assertEquals(true, url.contains("timezone=Asia%2FHo_Chi_Minh"))
        assertEquals(true, url.contains("latitude=10.82&longitude=106.63"))
        assertEquals(true, url.contains("past_days=92"))
    }
}
