package com.geely.drivemem.core.data.charging

import com.geely.drivemem.core.data.stats.StatsRepository
import com.geely.drivemem.core.data.trends.PricingRepository
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.charging.ChargeCurve
import com.geely.drivemem.core.model.charging.ChargingOverview
import com.geely.drivemem.core.model.charging.ChargingProgress
import com.geely.drivemem.core.model.charging.CurvePoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface ChargingRepository {
    /** Emits whenever a charge ends or a cost changes. */
    val changes: Flow<Unit>
    /** Live progress while charging (polled every 8 s), null otherwise. */
    val progress: Flow<ChargingProgress?>
    suspend fun overview(periodDays: Int): ChargingOverview
    suspend fun curve(session: ChargeSummary): ChargeCurve
    suspend fun lastDcPrice(): Long
    suspend fun setLastDcPrice(vnd: Long)
    fun updateCost(id: Long, cost: Double)
}

@Singleton
internal class DefaultChargingRepository @Inject constructor(
    private val carDb: CarDb,
    private val charge: ChargeSession,
    private val stats: StatsRepository,
    private val pricing: PricingRepository,
    private val clock: EngineClock,
    private val bus: EntityBus,
) : ChargingRepository {

    override val changes: Flow<Unit> = callbackFlow {
        val listener = EntityBus.Listener { _, _ -> trySend(Unit) }
        val keys = listOf(ChargeSession.COMPLETED, ChargeSession.COST_UPDATED)
        keys.forEach { bus.subscribe(it, listener) }
        awaitClose { keys.forEach { bus.unsubscribe(it, listener) } }
    }.conflate()

    override val progress: Flow<ChargingProgress?> = flow {
        while (true) {
            val live = charge.live.value
            emit(
                if (charge.isCharging && charge.isSessionActive && live != null) {
                    ChargingProgress(live.socEnd, live.kwh, ratePctPerHour(live.socEnd, live.kwh, live.startWallMs))
                } else {
                    null
                },
            )
            delay(8_000)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    override suspend fun overview(periodDays: Int): ChargingOverview = withContext(Dispatchers.IO) {
        val log = readLog()
        val since = clock.wallMs() - periodDays * StatsRepository.DAY_MS
        val inPeriod = log.filter { it.startWallMs >= since }
        val costed = inPeriod.filter { (it.cost ?: -1.0) >= 0.0 }
        ChargingOverview(
            periodDays = periodDays,
            sessions = inPeriod.reversed(),
            totalKwh = inPeriod.sumOf { it.kwh },
            totalCost = costed.sumOf { it.cost!! },
            costedCount = costed.size,
            distanceKm = stats.kmSince(periodDays),
            balance = stats.energyBalance(log, 30),
        )
    }

    override suspend fun curve(session: ChargeSummary): ChargeCurve = withContext(Dispatchers.IO) {
        val db = carDb.db()
        val power = mutableListOf<CurvePoint>()
        val outside = mutableListOf<CurvePoint>()
        val battery = mutableListOf<CurvePoint>()
        db.rawQuery(
            "SELECT ts_ms, charge_a, charge_v, outside_temp_c, battery_temp_c FROM telemetry_sample WHERE ts_ms BETWEEN ? AND ? ORDER BY ts_ms ASC",
            arrayOf(session.startWallMs.toString(), session.endWallMs.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val minute = (c.getLong(0) - session.startWallMs) / 60_000f
                if (!c.isNull(1) && !c.isNull(2) && c.getFloat(1) >= 0f) power += CurvePoint(minute, c.getFloat(1) * c.getFloat(2) / 1000f)
                if (!c.isNull(3)) outside += CurvePoint(minute, c.getFloat(3))
                if (!c.isNull(4)) battery += CurvePoint(minute, c.getFloat(4))
            }
        }
        val globalMin = db.rawQuery("SELECT MIN(outside_temp_c) FROM telemetry_sample WHERE outside_temp_c IS NOT NULL", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getFloat(0) else null
        }
        ChargeCurve(power, outside, battery, globalMin)
    }

    override suspend fun lastDcPrice(): Long = withContext(Dispatchers.IO) { pricing.lastDcPrice() }

    override suspend fun setLastDcPrice(vnd: Long) = withContext(Dispatchers.IO) { pricing.setLastDcPrice(vnd) }

    override fun updateCost(id: Long, cost: Double) {
        charge.updateCost(id, cost)
        stats.invalidate()
    }

    private fun readLog(): List<ChargeSummary> = carDb.db().rawQuery(
        "SELECT id, start_ms, end_ms, soc_start, soc_end, kwh, avg_power_w, max_charge_v, samples, odo_start_km, cost, dismissed " +
            "FROM charge_session ORDER BY start_ms ASC",
        null,
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    ChargeSummary(
                        id = c.getLong(0), startWallMs = c.getLong(1), endWallMs = c.getLong(2), socStart = c.getInt(3),
                        socEnd = c.getInt(4), kwh = c.getDouble(5), avgPowerW = c.getDouble(6),
                        maxChargeV = if (c.isNull(7)) Double.NaN else c.getDouble(7), samples = c.getInt(8),
                        odoStartKm = c.getDouble(9), cost = if (c.isNull(10)) null else c.getDouble(10),
                        dismissed = c.getInt(11) != 0,
                    ),
                )
            }
        }
    }

    /** % per hour from the battery level over the last 20 min, else from the average power (ChargingBanner). */
    private fun ratePctPerHour(soc: Int, kwh: Double, startMs: Long): Double {
        val now = clock.wallMs()
        return runCatching {
            carDb.db().rawQuery(
                "SELECT ts_ms, battery_pct FROM telemetry_sample WHERE ts_ms > ? AND battery_pct IS NOT NULL ORDER BY ts_ms",
                arrayOf(maxOf(startMs, now - 20 * 60_000L).toString()),
            ).use { c ->
                var firstTs = 0L
                var firstPct = 0.0
                var lastTs = 0L
                var lastPct = 0.0
                var none = true
                while (c.moveToNext()) {
                    if (none) {
                        firstTs = c.getLong(0)
                        firstPct = c.getDouble(1)
                        none = false
                    }
                    lastTs = c.getLong(0)
                    lastPct = c.getDouble(1)
                }
                val hours = (lastTs - firstTs) / 3_600_000.0
                if (none || hours < 0.05 || lastPct - firstPct < 1.0) {
                    val total = (now - startMs) / 3_600_000.0
                    if (total <= 0.05 || kwh <= 0.3) 0.0 else kwh / total / PACK_KWH * 100.0
                } else {
                    (lastPct - firstPct) / hours
                }
            }
        }.getOrDefault(0.0).also { if (soc < 0) return 0.0 }
    }

    companion object {
        const val PACK_KWH = 39.6
    }
}
