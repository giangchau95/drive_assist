package com.geely.drivemem.core.model.weather

/** WMO weather interpretation codes as open-meteo reports them, grouped for display. */
enum class WeatherCondition(val label: String, val labelVi: String) {
    Clear("Clear", "Trời quang"),
    PartlyCloudy("Partly cloudy", "Ít mây"),
    Cloudy("Cloudy", "Nhiều mây"),
    Fog("Fog", "Sương mù"),
    Drizzle("Drizzle", "Mưa phùn"),
    Rain("Rain", "Mưa"),
    HeavyRain("Heavy rain", "Mưa to"),
    Thunderstorm("Thunderstorm", "Dông"),
    Snow("Snow", "Tuyết"),
    Unknown("—", "—"),
    ;

    fun label(lang: com.geely.drivemem.core.model.AppLanguage): String =
        if (lang == com.geely.drivemem.core.model.AppLanguage.Vietnamese) labelVi else label

    /** Wet roads and heavy rain cost range; used to flag days where efficiency may be worse. */
    val wet: Boolean get() = this == Drizzle || this == Rain || this == HeavyRain || this == Thunderstorm

    companion object {
        fun fromWmo(code: Int?): WeatherCondition = when (code) {
            null -> Unknown
            0 -> Clear
            1, 2 -> PartlyCloudy
            3 -> Cloudy
            45, 48 -> Fog
            51, 53, 55, 56, 57 -> Drizzle
            61, 63, 66, 80, 81 -> Rain
            65, 67, 82 -> HeavyRain
            95, 96, 99 -> Thunderstorm
            in 71..77, 85, 86 -> Snow
            else -> Unknown
        }
    }
}

/** One day of weather at the car's approximate location (local date yyyy-MM-dd). */
data class DayWeather(
    val date: String,
    val condition: WeatherCondition,
    val tempMaxC: Double?,
    val tempMinC: Double?,
    val precipitationMm: Double?,
    val windMaxKmh: Double?,
    /** Highest chance of rain that day, 0–100 (forecast days only). */
    val rainChancePct: Int? = null,
) {
    val tempRange: String?
        get() = if (tempMinC != null && tempMaxC != null) "%.0f–%.0f°C".format(java.util.Locale.US, tempMinC, tempMaxC) else null

    /** "Rain · 24–29°C · 12 mm". */
    val summary: String
        get() = summary(com.geely.drivemem.core.model.AppLanguage.English)

    fun summary(lang: com.geely.drivemem.core.model.AppLanguage): String =
        buildList {
            add(condition.label(lang))
            tempRange?.let(::add)
            precipitationMm?.takeIf { it >= 0.5 }?.let { add("%.0f mm".format(java.util.Locale.US, it)) }
        }.joinToString(" · ")
}

data class CurrentWeather(
    val condition: WeatherCondition,
    val tempC: Double?,
    val windKmh: Double?,
    val isDay: Boolean,
    val fetchedAtMs: Long,
    val feelsLikeC: Double? = null,
    val humidityPct: Int? = null,
    val uvIndex: Double? = null,
)

/** One hour of forecast; [time] is local "yyyy-MM-ddTHH:mm" in the weather's time zone. */
data class HourWeather(
    val time: String,
    val condition: WeatherCondition,
    val tempC: Double?,
    val isDay: Boolean,
    val rainChancePct: Int?,
) {
    /** "07:00". */
    val clock: String get() = time.substringAfter('T', time).take(5)
}

/** Which time zone the weather days are counted in. */
enum class WeatherTimeZoneMode(val label: String, val labelVi: String) {
    /** The head unit's own zone: weather days line up with the statistics days (default). */
    HeadUnit("Head unit", "Đầu xe"),

    /** The zone at the car's position, as open-meteo resolves it. */
    Location("Car location", "Vị trí xe"),

    /** A zone the person picked. */
    Manual("Manual", "Tự chọn"),
    ;

    fun label(lang: com.geely.drivemem.core.model.AppLanguage): String =
        if (lang == com.geely.drivemem.core.model.AppLanguage.Vietnamese) labelVi else label
}

data class WeatherTimeZone(
    val mode: WeatherTimeZoneMode,
    /** The zone picked in Manual mode. */
    val manualId: String?,
    /** The head unit's zone right now. */
    val headUnitId: String,
    /** The zone at the car's position when known (geojs or open-meteo). */
    val locationId: String?,
    /** The zone the weather days are actually in. */
    val effectiveId: String,
    /** The head unit and the car's position are in zones with different offsets right now. */
    val headUnitMismatch: Boolean,
    /** Weather days are in another zone than the statistics (which follow the head unit). */
    val daysDifferFromStats: Boolean,
)

/** Everything the weather repository knows: current conditions and past/next days by date. */
data class WeatherSnapshot(
    val current: CurrentWeather?,
    val days: Map<String, DayWeather>,
    /** Where the location came from: "gps", "ip" or null when unknown. */
    val source: String?,
    val timeZone: WeatherTimeZone? = null,
    /** The next hours, starting with the current one. */
    val hours: List<HourWeather> = emptyList(),
    /** City-level place name ("Ho Chi Minh City, Ho Chi Minh") when known. */
    val place: String? = null,
    /** When the last successful fetch happened (0 = never). */
    val fetchedAtMs: Long = 0,
)
