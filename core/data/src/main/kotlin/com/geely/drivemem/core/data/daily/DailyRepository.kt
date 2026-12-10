package com.geely.drivemem.core.data.daily

import com.geely.drivemem.core.data.stats.StatsRepository
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.model.stats.DayItem
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.HourlySpeed
import com.geely.drivemem.core.model.stats.PeriodOverview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** What the Daily Statistics tab reads (DailyStatsView over DailyStatsProvider). */
interface DailyRepository {
    /** A telemetry tick (every 30 s), a finished charge or an edited cost: today may have changed. */
    val updates: Flow<Unit>
    fun today(): String
    suspend fun recentDays(count: Int): List<DayItem>
    suspend fun day(date: String): DayOverview
    suspend fun weeks(anchor: String, count: Int): List<PeriodOverview>
    suspend fun months(anchor: String, count: Int): List<PeriodOverview>
    suspend fun hourly(dates: List<String>): HourlySpeed
}

@Singleton
internal class DefaultDailyRepository @Inject constructor(
    private val stats: StatsRepository,
    private val bus: EntityBus,
) : DailyRepository {

    override val updates: Flow<Unit> = callbackFlow {
        val listener = EntityBus.Listener { _, _ -> trySend(Unit) }
        val keys = listOf(CarActor.TICK, ChargeSession.COST_UPDATED, ChargeSession.COMPLETED)
        keys.forEach { bus.subscribe(it, listener) }
        awaitClose { keys.forEach { bus.unsubscribe(it, listener) } }
    }.conflate()

    override fun today(): String = stats.today()

    override suspend fun recentDays(count: Int) = io { stats.recentDays(count) }
    override suspend fun day(date: String) = io { stats.dayOverview(date) }
    override suspend fun weeks(anchor: String, count: Int) = io { stats.recentWeeks(anchor, count) }
    override suspend fun months(anchor: String, count: Int) = io { stats.recentMonths(anchor, count) }
    override suspend fun hourly(dates: List<String>) = io { stats.hourlySpeed(dates) }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
}
