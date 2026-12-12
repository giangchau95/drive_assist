package com.geely.drivemem.core.data.dashboard

import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.data.charging.ChargingRepository
import com.geely.drivemem.core.data.daily.DailyRepository
import com.geely.drivemem.core.data.stats.StatsRepository
import com.geely.drivemem.core.data.trends.TrendsRepository
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.Telemetry
import com.geely.drivemem.core.engine.car.asCharging
import com.geely.drivemem.core.engine.car.readOutsideTempC
import com.geely.drivemem.core.model.dashboard.DashboardSummary
import com.geely.drivemem.core.model.dashboard.LiveCar
import com.geely.drivemem.core.model.stats.Granularity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Home screen: live car values plus today's, this month's and the last charge's numbers. */
interface DashboardRepository {
    /** Same triggers as the Daily tab: tick, finished charge, edited cost. */
    val updates: Flow<Unit>

    /** Reads the car every [intervalMs] while collected. Read-only. */
    fun live(intervalMs: Long = 2_000): Flow<LiveCar>

    suspend fun summary(): DashboardSummary
}

@Singleton
internal class DefaultDashboardRepository @Inject constructor(
    private val car: CarPropertySource,
    private val actor: CarActor,
    private val telemetry: Telemetry,
    private val stats: StatsRepository,
    private val daily: DailyRepository,
    private val charging: ChargingRepository,
    private val trends: TrendsRepository,
    private val clock: Clock,
) : DashboardRepository {

    override val updates: Flow<Unit> get() = daily.updates

    override fun live(intervalMs: Long): Flow<LiveCar> = flow {
        while (true) {
            emit(readLive())
            delay(intervalMs)
        }
    }.flowOn(Dispatchers.IO)

    private fun readLive(): LiveCar {
        if (!car.isReady && !car.connect()) return LiveCar(readAtMs = clock.nowMs())
        val charging = actor.get(CarActor.IS_CHARGING).asCharging()
        val map = telemetry.snapshot(car, charging)
        val socExact = com.geely.drivemem.core.engine.car.PropIds.TELEMETRY_AREAS.asSequence().mapNotNull { car.readFloat(com.geely.drivemem.core.engine.car.PropIds.BATTERY_SOC, it) }.firstOrNull()
            ?.toDouble()?.takeIf { !it.isNaN() && it in 0.0..100.0 }
        return DashboardMapping.live(map, car.readOutsideTempC()?.toDouble(), charging, clock.nowMs()).copy(socExact = socExact)
    }

    override suspend fun summary(): DashboardSummary {
        val today = withContext(Dispatchers.IO) { stats.today() }
        val day = daily.day(today)
        val month = withContext(Dispatchers.IO) { stats.detail(Granularity.MONTH, today).overview.totals }
        val lastCharge = runCatching { charging.overview(30).sessions.firstOrNull() }.getOrNull()
        val full = runCatching { trends.fullCharge() }.getOrNull()
        val recent = runCatching { daily.recentDays(14) }.getOrDefault(emptyList())
        val lastTrip = lastDrive(day) ?: runCatching {
            recent.asReversed().firstOrNull { it.km > 0.05 && it.date != today }?.let { lastDrive(daily.day(it.date)) }
        }.getOrNull()
        return DashboardSummary(day, month, lastCharge, full, recent, lastTrip)
    }

    private fun lastDrive(day: com.geely.drivemem.core.model.stats.DayOverview) =
        day.sessions.filterIsInstance<com.geely.drivemem.core.model.stats.DaySession.Drive>().maxByOrNull { it.startMs }
}

/** Telemetry snapshot keys to [LiveCar] (pure, unit-tested). */
object DashboardMapping {
    fun live(map: Map<String, Any>, outsideTempC: Double?, charging: Boolean?, nowMs: Long) = LiveCar(
        socPct = (map["battery"] as? Number)?.toInt(),
        rangeKm = (map["range"] as? Number)?.toDouble(),
        // The sampler stores this value as speed_kmh as is (1.7.5 did the same).
        speedKmh = (map["speed"] as? Number)?.toDouble()?.coerceAtLeast(0.0),
        gear = map["gear_label"] as? String,
        odometerKm = (map["odometer"] as? Number)?.toDouble(),
        outsideTempC = outsideTempC,
        charging = charging ?: (map["is_charging"] as? Number)?.let { it.toInt() == 1 },
        plugged = (map["plug_connected"] as? Number)?.let { it.toInt() == 1 },
        acOn = (map["ac_on"] as? Number)?.let { it.toInt() == 1 },
        readAtMs = nowMs,
    )
}
