package com.geely.drivemem.core.data.weather

import android.content.Context
import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.model.weather.CurrentWeather
import com.geely.drivemem.core.model.weather.DayWeather
import com.geely.drivemem.core.model.weather.WeatherCondition
import com.geely.drivemem.core.model.weather.WeatherSnapshot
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
            if (!loaded) {
                cache = store.read()?.let { runCatching { Cache.decode(it) }.getOrNull() } ?: Cache.EMPTY
                loaded = true
                publish()
            }
            val now = clock.nowMs()
            if (now - cache.fetchedAtMs >= WeatherPolicy.REFRESH_MS) {
                runCatching { fetch(now) }
            }
            _snapshot.value
        }
    }

    private suspend fun fetch(now: Long) {
        val (position, source) = position(now)
        val pastDays = if (cache.days.isEmpty()) WeatherPolicy.FIRST_PAST_DAYS else WeatherPolicy.PAST_DAYS
        val forecast = network.forecast(position.first, position.second, pastDays)
        val days = (cache.days + forecast.days.associateBy { it.date })
            .toSortedMap()
            .let { m -> m.entries.toList().takeLast(WeatherPolicy.KEEP_DAYS).associate { it.key to it.value } }
        cache = cache.copy(
            fetchedAtMs = now,
            current = forecast.current ?: cache.current,
            days = days,
            source = source,
        )
        store.write(cache.encode())
        publish()
    }

    private suspend fun position(now: Long): Pair<Pair<Double, Double>, String> {
        gps.latLon()?.let { return it to "gps" }
        val ip = cache.ipLocation
        if (ip != null && now - cache.ipAtMs < WeatherPolicy.IP_LOCATION_MAX_AGE_MS) return ip to "ip"
        val fresh = network.ipLocation()
        cache = cache.copy(ipLocation = fresh, ipAtMs = now)
        return fresh to "ip"
    }

    private fun publish() {
        _snapshot.value = WeatherSnapshot(cache.current, cache.days, cache.source)
    }

    internal data class Cache(
        val fetchedAtMs: Long,
        val current: CurrentWeather?,
        val days: Map<String, DayWeather>,
        val source: String?,
        val ipLocation: Pair<Double, Double>?,
        val ipAtMs: Long,
    ) {
        fun encode(): String = buildJsonObject {
            put("v", 1)
            put("fetchedAtMs", fetchedAtMs)
            put("source", source)
            put("ipAtMs", ipAtMs)
            ipLocation?.let { put("ipLat", it.first); put("ipLon", it.second) }
            current?.let { c ->
                put(
                    "current",
                    buildJsonObject {
                        put("condition", c.condition.name)
                        put("tempC", c.tempC)
                        put("windKmh", c.windKmh)
                        put("isDay", c.isDay)
                        put("at", c.fetchedAtMs)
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
                    )
                }
                val days = (o["days"] as? JsonArray).orEmpty().mapNotNull { e ->
                    val d = e as? JsonObject ?: return@mapNotNull null
                    val date = d.string("date") ?: return@mapNotNull null
                    DayWeather(date, d.condition(), d.double("max"), d.double("min"), d.double("rain"), d.double("wind"))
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
