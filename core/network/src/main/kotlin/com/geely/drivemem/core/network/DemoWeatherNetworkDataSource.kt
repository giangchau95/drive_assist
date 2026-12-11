package com.geely.drivemem.core.network

import com.geely.drivemem.core.model.weather.CurrentWeather
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.HourWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import kotlin.math.abs

/**
 * Preview builds: weather without network, Ho Chi Minh City-like and the same for a given date
 * every time, so the Home card, the weather panel and the Daily lines all have data.
 */
class DemoWeatherNetworkDataSource @Inject constructor() : WeatherNetworkDataSource {

    override suspend fun ipLocation(): WeatherParser.IpGeo =
        WeatherParser.IpGeo(10.82, 106.63, TimeZone.getDefault().id, "Ho Chi Minh City, Ho Chi Minh")

    override suspend fun forecast(lat: Double, lon: Double, pastDays: Int, timeZone: String): WeatherParser.Forecast {
        val zone = TimeZone.getTimeZone(if (timeZone == "auto") TimeZone.getDefault().id else timeZone)
        val now = System.currentTimeMillis()
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { setTimeZone(zone) }
        val hourFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).apply { setTimeZone(zone) }
        val cal = Calendar.getInstance(zone).apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -pastDays) }
        val days = (0 until pastDays + 7).map {
            val date = dayFmt.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            day(date)
        }
        val hourCal = Calendar.getInstance(zone).apply { timeInMillis = now }
        val hours = (0 until WeatherEndpoints.HOURS).map {
            val t = hourFmt.format(hourCal.time)
            val h = hourCal.get(Calendar.HOUR_OF_DAY)
            hourCal.add(Calendar.HOUR_OF_DAY, 1)
            val wet = h in 15..18 && seed(t) % 3 == 0
            HourWeather(
                time = t,
                condition = if (wet) WeatherCondition.Rain else if (h in 6..17) WeatherCondition.PartlyCloudy else WeatherCondition.Clear,
                tempC = 26.0 + 8.0 * kotlin.math.sin((h - 8) / 24.0 * 2 * Math.PI).coerceAtLeast(-0.3),
                isDay = h in 6..17,
                rainChancePct = if (wet) 60 else 10,
            )
        }
        val first = hours.first()
        return WeatherParser.Forecast(
            current = CurrentWeather(
                condition = first.condition,
                tempC = first.tempC,
                windKmh = 9.0,
                isDay = first.isDay,
                fetchedAtMs = now,
                feelsLikeC = first.tempC?.plus(3.5),
                humidityPct = 68,
                uvIndex = if (first.isDay) 7.0 else 0.0,
            ),
            days = days,
            timeZone = zone.id,
            hours = hours,
        )
    }

    private fun seed(s: String): Int = abs(s.hashCode())

    private fun day(date: String): DayWeather {
        val r = seed(date)
        val condition = listOf(
            WeatherCondition.Clear, WeatherCondition.PartlyCloudy, WeatherCondition.PartlyCloudy,
            WeatherCondition.Cloudy, WeatherCondition.Rain, WeatherCondition.Thunderstorm, WeatherCondition.Drizzle,
        )[r % 7]
        val wet = condition.wet
        return DayWeather(
            date = date,
            condition = condition,
            tempMaxC = 32.0 + r % 5,
            tempMinC = 24.0 + r % 3,
            precipitationMm = if (wet) (2 + r % 18).toDouble() else 0.0,
            windMaxKmh = (8 + r % 14).toDouble(),
            rainChancePct = if (wet) 55 + r % 45 else r % 30,
        )
    }
}
