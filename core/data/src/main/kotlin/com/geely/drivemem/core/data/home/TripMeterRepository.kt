package com.geely.drivemem.core.data.home

import android.content.Context
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.data.stats.StatsDates
import com.geely.drivemem.core.data.stats.StatsRepository
import com.geely.drivemem.core.model.home.TripMeter
import com.geely.drivemem.core.model.home.TripMeterId
import com.geely.drivemem.core.model.home.TripMeterStats
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Trip A / Trip B: the reset points are kept in prefs (trip_meters); the numbers come from the
 * statistics the engine already records (car.db), counted from the reset onwards.
 */
interface TripMeterRepository {
    val meters: StateFlow<Map<TripMeterId, TripMeter>>
    fun reset(id: TripMeterId, nowMs: Long, odoKm: Double?)
    suspend fun stats(meter: TripMeter, liveOdoKm: Double?, nowMs: Long): TripMeterStats
}

@Singleton
internal class PrefsTripMeterRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val stats: StatsRepository,
) : TripMeterRepository {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _meters = MutableStateFlow(TripMeterId.entries.associateWith { load(it) })
    override val meters: StateFlow<Map<TripMeterId, TripMeter>> = _meters.asStateFlow()

    private fun load(id: TripMeterId): TripMeter {
        val start = prefs.getLong("${id.key}_start_ms", 0L)
        if (start <= 0 && DemoMode.enabled) {
            // Preview: start with A over the last week and B over the last month of seeded history.
            val days = if (id == TripMeterId.A) 7 else 30
            return TripMeter(id, System.currentTimeMillis() - days * 86_400_000L, null)
        }
        val odo = prefs.getFloat("${id.key}_start_odo", -1f).takeIf { it >= 0f }?.toDouble()
        return TripMeter(id, start, odo)
    }

    override fun reset(id: TripMeterId, nowMs: Long, odoKm: Double?) {
        prefs.edit()
            .putLong("${id.key}_start_ms", nowMs)
            .putFloat("${id.key}_start_odo", odoKm?.toFloat() ?: -1f)
            .apply()
        _meters.value = _meters.value + (id to TripMeter(id, nowMs, odoKm))
    }

    override suspend fun stats(meter: TripMeter, liveOdoKm: Double?, nowMs: Long): TripMeterStats {
        if (!meter.started) return TripMeterStats()
        return withContext(Dispatchers.IO) {
            val days = StatsDates.daysBetween(StatsDates.format(meter.startMs), StatsDates.format(nowMs))
                .map { runCatching { stats.dayOverview(it) }.getOrNull() }
                .filterNotNull()
            TripMeterMath.count(meter, days, liveOdoKm)
        }
    }

    private companion object {
        const val FILE = "trip_meters"
    }
}

/** Adds up days since a reset (pure, unit-tested). */
object TripMeterMath {
    /**
     * [days] oldest first, the first one being the reset day: from it only the sessions that
     * started after the reset count; the later days count whole. Distance comes from the
     * odometer when both readings are known, else from the drives.
     */
    fun count(meter: TripMeter, days: List<DayOverview>, liveOdoKm: Double?): TripMeterStats {
        var dist = 0.0
        var minutes = 0.0
        var energy = 0.0
        var chargedKwh = 0.0
        var cost = 0.0
        var drives = 0
        var charges = 0
        days.forEachIndexed { i, day ->
            val partial = i == 0
            if (partial || day.sessions.isNotEmpty()) {
                day.sessions.filter { !partial || it.startMs >= meter.startMs }.forEach { s ->
                    when (s) {
                        is DaySession.Drive -> {
                            dist += s.distanceKm
                            energy += s.energyKwh
                            val end = if (s.endMs > 0) s.endMs else s.startMs
                            minutes += (end - s.startMs).coerceAtLeast(0) / 60_000.0
                            drives++
                        }
                        is DaySession.Charge -> {
                            chargedKwh += s.kwh
                            cost += s.cost ?: 0.0
                            charges++
                        }
                        else -> Unit
                    }
                }
            } else {
                // An old day kept only as totals (its sessions were pruned).
                dist += day.distanceKm
                energy += day.netKwh
                minutes += day.drivingMinutes
                chargedKwh += day.chargeKwh
                cost += day.chargeCost
                charges += day.chargeCount
            }
        }
        val startOdo = meter.startOdoKm
        val odoDist = if (startOdo != null && liveOdoKm != null && liveOdoKm >= startOdo) liveOdoKm - startOdo else null
        return TripMeterStats(
            distanceKm = odoDist ?: dist,
            drivingMinutes = minutes,
            energyKwh = energy.coerceAtLeast(0.0),
            chargedKwh = chargedKwh,
            chargeCost = cost,
            drives = drives,
            charges = charges,
        )
    }
}
