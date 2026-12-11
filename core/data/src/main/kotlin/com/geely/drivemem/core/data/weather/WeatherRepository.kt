package com.geely.drivemem.core.data.weather

import android.content.Context
import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.model.weather.CurrentWeather
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.HourWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import com.geely.drivemem.core.model.weather.WeatherSnapshot
import com.geely.drivemem.core.model.weather.WeatherTimeZone
import com.geely.drivemem.core.model.weather.WeatherTimeZoneMode
import com.geely.drivemem.core.network.WeatherNetworkDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Weather at the car's approximate position, kept per day so the Daily tab can show what the
 * weather was on a given date (rain and heat change consumption). Read-only, nothing about the
 * car is sent: only a position rounded to about 1 km.
 */
interface WeatherRepository {
    val snapshot: StateFlow<WeatherSnapshot>

    /** Fetches when the last fetch is older than [WeatherPolicy.REFRESH_MS]; failures keep the cache. */
    suspend fun refreshIfStale(): WeatherSnapshot

    /** Fetches now (the weather panel's refresh button); failures keep the cache. */
    suspend fun refresh(): WeatherSnapshot

    /** Changes the zone weather days are counted in and fetches again when it changed. */
    suspend fun setTimeZone(mode: WeatherTimeZoneMode, manualId: String? = null): WeatherSnapshot
}

/** The head unit's current zone (an interface so tests can move the car across zones). */
fun interface DeviceTimeZone {
    fun id(): String
}

internal class SystemDeviceTimeZone @Inject constructor() : DeviceTimeZone {
    override fun id(): String = TimeZone.getDefault().id
}

/** Zones to pick from in Manual mode: the region the car is sold in first, then UTC. */
object WeatherTimeZones {
    val choices = listOf(
        "Asia/Ho_Chi_Minh", "Asia/Bangkok", "Asia/Jakarta", "Asia/Kuala_Lumpur", "Asia/Singapore",
        "Asia/Manila", "Asia/Shanghai", "Asia/Hong_Kong", "Asia/Tokyo", "Asia/Seoul",
        "Asia/Kolkata", "Asia/Dubai", "Europe/Moscow", "Europe/London", "UTC",
    )

    /** "UTC+7" style offset of [id] at [atMs]. */
    fun offsetLabel(id: String, atMs: Long): String {
        val minutes = TimeZone.getTimeZone(id).getOffset(atMs) / 60_000
        val sign = if (minutes < 0) "-" else "+"
        val abs = kotlin.math.abs(minutes)
        return if (abs % 60 == 0) "UTC$sign${abs / 60}" else "UTC$sign${abs / 60}:%02d".format(abs % 60)
    }

    fun sameOffset(a: String, b: String, atMs: Long): Boolean =
        TimeZone.getTimeZone(a).getOffset(atMs) == TimeZone.getTimeZone(b).getOffset(atMs)
}

object WeatherPolicy {
    const val REFRESH_MS = 60L * 60 * 1000
    const val IP_LOCATION_MAX_AGE_MS = 24L * 60 * 60 * 1000

    /** First fetch fills the last 92 days (open-meteo's limit), later ones only the last week. */
    const val FIRST_PAST_DAYS = 92
    const val PAST_DAYS = 7
    const val KEEP_DAYS = 400
}

/** Where the cache lives; a file in production, in memory in tests. */
interface WeatherStore {
    fun read(): String?
    fun write(text: String)
}

internal class FileWeatherStore @Inject constructor(@ApplicationContext context: Context) : WeatherStore {
    private val file = File(context.filesDir, "weather_cache.json")
    override fun read(): String? = runCatching { if (file.exists()) file.readText() else null }.getOrNull()
    override fun write(text: String) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            tmp.renameTo(file)
        }
    }
}

@Singleton
internal class DefaultWeatherRepository @Inject constructor(
    private val network: WeatherNetworkDataSource,
    private val gps: GpsReader,
    private val store: WeatherStore,
    private val deviceZone: DeviceTimeZone,
    private val clock: Clock,
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : WeatherRepository {

    private val mutex = Mutex()
    private var cache: Cache = Cache.EMPTY
    private var loaded = false
    private val _snapshot = MutableStateFlow(WeatherSnapshot(null, emptyMap(), null))
    override val snapshot: StateFlow<WeatherSnapshot> = _snapshot.asStateFlow()

    override suspend fun refreshIfStale(): WeatherSnapshot = mutex.withLock {
        withContext(io) {
            ensureLoaded()
            val now = clock.nowMs()
            // A different zone (head unit changed, or the setting) means every stored day is off: refetch.
            val zoneChanged = cache.daysZone != null && cache.daysZone != requestedZone() && cache.mode != WeatherTimeZoneMode.Location
            if (zoneChanged || now - cache.fetchedAtMs >= WeatherPolicy.REFRESH_MS) {
                runCatching { fetch(now) }
            }
            publish()
            _snapshot.value
        }
    }

    override suspend fun refresh(): WeatherSnapshot = mutex.withLock {
        withContext(io) {
            ensureLoaded()
            runCatching { fetch(clock.nowMs()) }
            publish()
            _snapshot.value
        }
    }

    override suspend fun setTimeZone(mode: WeatherTimeZoneMode, manualId: String?): WeatherSnapshot = mutex.withLock {
        withContext(io) {
            ensureLoaded()
            val manual = if (mode == WeatherTimeZoneMode.Manual) manualId ?: cache.manualZone ?: deviceZone.id() else cache.manualZone
            if (mode != cache.mode || manual != cache.manualZone) {
                cache = cache.copy(mode = mode, manualZone = manual)
                store.write(cache.encode())
                runCatching { fetch(clock.nowMs()) }
                publish()
            }
            _snapshot.value
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        cache = store.read()?.let { runCatching { Cache.decode(it) }.getOrNull() } ?: Cache.EMPTY
        loaded = true
        publish()
    }

    /** What to send as open-meteo's timezone parameter. */
    private fun requestedZone(): String = when (cache.mode) {
        WeatherTimeZoneMode.HeadUnit -> deviceZone.id()
        WeatherTimeZoneMode.Location -> "auto"
        WeatherTimeZoneMode.Manual -> cache.manualZone ?: deviceZone.id()
    }

    private suspend fun fetch(now: Long) {
        val (position, source) = position(now)
        val zone = requestedZone()
        val sameZone = cache.daysZone != null && (cache.daysZone == zone || (zone == "auto" && cache.daysZone == cache.locationZone))
        val keep = if (sameZone) cache.days else emptyMap()
        val pastDays = if (keep.isEmpty()) WeatherPolicy.FIRST_PAST_DAYS else WeatherPolicy.PAST_DAYS
        val forecast = network.forecast(position.first, position.second, pastDays, zone)
        val resolved = forecast.timeZone ?: if (zone == "auto") null else zone
        val days = (keep + forecast.days.associateBy { it.date })
            .toSortedMap()
            .let { m -> m.entries.toList().takeLast(WeatherPolicy.KEEP_DAYS).associate { it.key to it.value } }
        cache = cache.copy(
            fetchedAtMs = now,
            current = forecast.current ?: cache.current,
            days = days,
            hours = forecast.hours.ifEmpty { cache.hours },
            source = source,
            daysZone = resolved ?: zone,
            locationZone = if (zone == "auto" && resolved != null) resolved else cache.locationZone,
            locationZoneAtMs = if (zone == "auto" && resolved != null) now else cache.locationZoneAtMs,
        )
        val needPlace = cache.place == null && now - cache.ipAtMs >= WeatherPolicy.IP_LOCATION_MAX_AGE_MS
        if (needPlace || cache.locationZone == null || now - cache.locationZoneAtMs >= WeatherPolicy.IP_LOCATION_MAX_AGE_MS) {
            // To tell whether the head unit's zone matches where the car is, and for a city name.
            runCatching { network.ipLocation() }.getOrNull()?.let { geo ->
                cache = cache.copy(
                    ipLocation = geo.lat to geo.lon,
                    ipAtMs = now,
                    locationZone = geo.timeZone ?: cache.locationZone,
                    locationZoneAtMs = now,
                    place = geo.place ?: cache.place,
                )
            }
        }
        store.write(cache.encode())
    }

    private suspend fun position(now: Long): Pair<Pair<Double, Double>, String> {
        gps.latLon()?.let { return it to "gps" }
        val ip = cache.ipLocation
        if (ip != null && now - cache.ipAtMs < WeatherPolicy.IP_LOCATION_MAX_AGE_MS) return ip to "ip"
        val fresh = network.ipLocation()
        cache = cache.copy(
            ipLocation = fresh.lat to fresh.lon,
            ipAtMs = now,
            locationZone = fresh.timeZone ?: cache.locationZone,
            locationZoneAtMs = if (fresh.timeZone != null) now else cache.locationZoneAtMs,
            place = fresh.place ?: cache.place,
        )
        return (fresh.lat to fresh.lon) to "ip"
    }

    private fun publish() {
        val now = clock.nowMs()
        val device = deviceZone.id()
        val effective = cache.daysZone ?: requestedZone().let { if (it == "auto") cache.locationZone ?: device else it }
        val location = cache.locationZone
        val tz = WeatherTimeZone(
            mode = cache.mode,
            manualId = cache.manualZone,
            headUnitId = device,
            locationId = location,
            effectiveId = effective,
            headUnitMismatch = location != null && !WeatherTimeZones.sameOffset(location, device, now),
            daysDifferFromStats = !WeatherTimeZones.sameOffset(effective, device, now),
        )
        _snapshot.value = WeatherSnapshot(
            current = cache.current,
            days = cache.days,
            source = cache.source,
            timeZone = tz,
            hours = cache.hours,
            place = cache.place,
            fetchedAtMs = cache.fetchedAtMs,
        )
    }

    internal data class Cache(
        val fetchedAtMs: Long,
        val current: CurrentWeather?,
        val days: Map<String, DayWeather>,
        val source: String?,
        val ipLocation: Pair<Double, Double>?,
        val ipAtMs: Long,
        val mode: WeatherTimeZoneMode = WeatherTimeZoneMode.HeadUnit,
        val manualZone: String? = null,
        /** Zone the stored [days] are in. */
        val daysZone: String? = null,
        val locationZone: String? = null,
        val locationZoneAtMs: Long = 0,
        val hours: List<HourWeather> = emptyList(),
        /** City-level name from geojs (IP based). */
        val place: String? = null,
    ) {
        fun encode(): String = buildJsonObject {
            put("v", 1)
            put("fetchedAtMs", fetchedAtMs)
            put("source", source)
            put("ipAtMs", ipAtMs)
            ipLocation?.let { put("ipLat", it.first); put("ipLon", it.second) }
            put("tzMode", mode.name)
            put("tzManual", manualZone)
            put("daysZone", daysZone)
            put("locationZone", locationZone)
            put("locationZoneAtMs", locationZoneAtMs)
            put("place", place)
            put(
                "hours",
                buildJsonArray {
                    hours.forEach { h ->
                        add(
                            buildJsonObject {
                                put("t", h.time)
                                put("condition", h.condition.name)
                                put("tempC", h.tempC)
                                put("isDay", h.isDay)
                                put("rainPct", h.rainChancePct)
                            },
                        )
                    }
                },
            )
            current?.let { c ->
                put(
                    "current",
                    buildJsonObject {
                        put("condition", c.condition.name)
                        put("tempC", c.tempC)
                        put("windKmh", c.windKmh)
                        put("isDay", c.isDay)
                        put("at", c.fetchedAtMs)
                        put("feelsC", c.feelsLikeC)
                        put("humidity", c.humidityPct)
                        put("uv", c.uvIndex)
                    },
                )
            }
            put(
                "days",
                buildJsonArray {
                    days.values.forEach { d ->
                        add(
                            buildJsonObject {
                                put("date", d.date)
                                put("condition", d.condition.name)
                                put("max", d.tempMaxC)
                                put("min", d.tempMinC)
                                put("rain", d.precipitationMm)
                                put("wind", d.windMaxKmh)
                                put("rainPct", d.rainChancePct)
                            },
                        )
                    }
                },
            )
        }.toString()

        companion object {
            val EMPTY = Cache(0, null, emptyMap(), null, null, 0)

            fun decode(text: String): Cache {
                val o = Json.parseToJsonElement(text).jsonObject
                val current = (o["current"] as? JsonObject)?.let { c ->
                    CurrentWeather(
                        condition = c.condition(),
                        tempC = c.double("tempC"),
                        windKmh = c.double("windKmh"),
                        isDay = (c["isDay"] as? JsonPrimitive)?.contentOrNull != "false",
                        fetchedAtMs = c.long("at") ?: 0,
                        feelsLikeC = c.double("feelsC"),
                        humidityPct = c.double("humidity")?.toInt(),
                        uvIndex = c.double("uv"),
                    )
                }
                val days = (o["days"] as? JsonArray).orEmpty().mapNotNull { e ->
                    val d = e as? JsonObject ?: return@mapNotNull null
                    val date = d.string("date") ?: return@mapNotNull null
                    DayWeather(date, d.condition(), d.double("max"), d.double("min"), d.double("rain"), d.double("wind"), d.double("rainPct")?.toInt())
                }.associateBy { it.date }
                val lat = o.double("ipLat")
                val lon = o.double("ipLon")
                return Cache(
                    fetchedAtMs = o.long("fetchedAtMs") ?: 0,
                    current = current,
                    days = days,
                    source = o.string("source"),
                    ipLocation = if (lat != null && lon != null) lat to lon else null,
                    ipAtMs = o.long("ipAtMs") ?: 0,
                    mode = o.string("tzMode")?.let { n -> WeatherTimeZoneMode.entries.firstOrNull { it.name == n } } ?: WeatherTimeZoneMode.HeadUnit,
                    manualZone = o.string("tzManual"),
                    // Caches from before this field were fetched with timezone=auto.
                    daysZone = o.string("daysZone") ?: if (days.isNotEmpty()) "auto" else null,
                    locationZone = o.string("locationZone"),
                    locationZoneAtMs = o.long("locationZoneAtMs") ?: 0,
                    hours = (o["hours"] as? JsonArray).orEmpty().mapNotNull { e ->
                        val h = e as? JsonObject ?: return@mapNotNull null
                        HourWeather(
                            time = h.string("t") ?: return@mapNotNull null,
                            condition = h.condition(),
                            tempC = h.double("tempC"),
                            isDay = (h["isDay"] as? JsonPrimitive)?.contentOrNull != "false",
                            rainChancePct = h.double("rainPct")?.toInt(),
                        )
                    },
                    place = o.string("place"),
                )
            }

            private fun JsonObject.string(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
            private fun JsonObject.double(k: String): Double? = (this[k] as? JsonPrimitive)?.doubleOrNull
            private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
            private fun JsonObject.condition(): WeatherCondition =
                string("condition")?.let { n -> WeatherCondition.entries.firstOrNull { it.name == n } } ?: WeatherCondition.Unknown
        }
    }
}
