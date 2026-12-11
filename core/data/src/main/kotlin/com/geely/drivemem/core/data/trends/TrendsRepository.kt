package com.geely.drivemem.core.data.trends

import android.content.Context
import com.geely.drivemem.core.data.stats.StatsDates
import com.geely.drivemem.core.data.stats.StatsRepository
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.trends.MonthSummary
import com.geely.drivemem.core.model.trends.TrendPeriod
import com.geely.drivemem.core.model.trends.TrendSeries
import com.geely.drivemem.core.prefs.PrefsFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the Trends tab and the startup dialogs read or change. */
interface TrendsRepository {
    /** Costs new AC sessions first (as the old tab did on every refresh), then builds the bars. */
    suspend fun series(period: TrendPeriod): TrendSeries
    suspend fun fullCharge(): FullChargeStatus
    suspend fun setFullChargeInterval(days: Int)
    /** "I charged to 100% on…": noon of that day; clears any snooze. */
    suspend fun setManualFullCharge(dayStartMs: Long)
    suspend fun acPrice(): Long
    suspend fun setAcPrice(vnd: Long)
    suspend fun recalculateAcCosts(): Int

    /** Last month's summary, or null when it has no data. */
    suspend fun lastMonthSummary(): MonthSummary?
    /** Last month's summary if it was never shown before (marks it shown), else null. */
    suspend fun pendingMonthSummary(): MonthSummary?
    /** A full-charge reminder is due and not snoozed. */
    suspend fun fullChargeReminder(): FullChargeStatus?
    suspend fun snoozeFullChargeReminder(forMs: Long)
    fun markFirstRun()
}

@Singleton
internal class DefaultTrendsRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val stats: StatsRepository,
    private val pricing: PricingRepository,
    private val fullCharge: FullChargeRepository,
    private val carDb: CarDb,
    private val clock: EngineClock,
) : TrendsRepository {
    private val io: CoroutineDispatcher = Dispatchers.IO
    private val trendsPrefs = context.getSharedPreferences(PrefsFiles.TRENDS, Context.MODE_PRIVATE)

    override suspend fun series(period: TrendPeriod): TrendSeries = withContext(io) {
        runCatching { pricing.runAutoCost(force = false) }
        val today = stats.today()
        val points: List<Pair<String, com.geely.drivemem.core.model.stats.DayOverview>> = when (period) {
            TrendPeriod.DAY -> (13 downTo 0).map { i ->
                val day = StatsDates.addDays(today, -i)
                barLabel(day, period) to stats.dayOverview(day)
            }
            TrendPeriod.WEEK -> stats.recentWeeks(today, 8).map { barLabel(it.days.firstOrNull()?.date ?: today, period) to it.totals }
            TrendPeriod.MONTH -> stats.recentMonths(today, 6).map { barLabel(it.days.firstOrNull()?.date ?: today, period) to it.totals }
        }
        TrendSeries(points.map { it.first }, points.map { it.second.distanceKm }, points.map { it.second.chargeCost })
    }

    override suspend fun fullCharge(): FullChargeStatus = withContext(io) { fullCharge.status() }

    override suspend fun setFullChargeInterval(days: Int) = withContext(io) { fullCharge.setIntervalDays(days) }

    override suspend fun setManualFullCharge(dayStartMs: Long) = withContext(io) {
        fullCharge.setManualFullMs(dayStartMs + 12 * FullChargeRepository.HOUR_MS)
        fullCharge.snooze(-clock.wallMs()) // snooze_until = 0
    }

    override suspend fun acPrice(): Long = withContext(io) { pricing.acPrice() }

    override suspend fun setAcPrice(vnd: Long) = withContext(io) { pricing.setAcPrice(vnd) }

    override suspend fun recalculateAcCosts(): Int = withContext(io) {
        pricing.runAutoCost(force = true).also { stats.invalidate() }
    }

    override suspend fun lastMonthSummary(): MonthSummary? = withContext(io) {
        loadMonth(lastMonth())?.takeIf { it.hasData }
    }

    override suspend fun pendingMonthSummary(): MonthSummary? = withContext(io) {
        val month = lastMonth()
        val key = KEY.format(month.time)
        if (key == trendsPrefs.getString(K_SHOWN, "") || !fullCharge.hasFirstSeen()) return@withContext null
        val summary = loadMonth(month)
        trendsPrefs.edit().putString(K_SHOWN, key).apply()
        summary?.takeIf { it.hasData }
    }

    override suspend fun fullChargeReminder(): FullChargeStatus? = withContext(io) { fullCharge.reminderDue() }

    override suspend fun snoozeFullChargeReminder(forMs: Long) = withContext(io) { fullCharge.snooze(forMs) }

    override fun markFirstRun() = fullCharge.touch()

    private fun lastMonth(): Calendar = Calendar.getInstance().apply {
        timeInMillis = clock.wallMs()
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, -1)
    }

    private fun loadMonth(month: Calendar): MonthSummary? = runCatching {
        val months = stats.recentMonths(StatsDates.dayFormat().format(month.time), 2)
        val cur = months.last().totals
        val prev = months.getOrNull(months.size - 2)?.totals
        val from = startOfDay(month)
        val to = startOfDay((month.clone() as Calendar).apply { add(Calendar.MONTH, 1) })
        val full = carDb.db().rawQuery(
            "SELECT COUNT(*) FROM charge_session WHERE soc_end >= 100 AND start_ms >= ? AND start_ms < ?",
            arrayOf(from.toString(), to.toString()),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        MonthSummary(
            key = KEY.format(month.time),
            name = SimpleDateFormat(com.geely.drivemem.core.model.tx("MMMM yyyy", "'Tháng' M/yyyy"), Locale.US).format(month.time),
            km = cur.distanceKm,
            kwhCharged = cur.chargeKwh,
            cost = cur.chargeCost,
            charges = cur.chargeCount,
            fullCharges = full,
            prevKm = prev?.distanceKm ?: 0.0,
            prevCost = prev?.chargeCost ?: 0.0,
            hasPrev = prev != null && (prev.distanceKm > 0.0 || prev.chargeCost > 0.0),
        )
    }.getOrNull()

    private fun startOfDay(cal: Calendar): Long = (cal.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    companion object {
        private const val K_SHOWN = "summary_shown"
        private val KEY get() = SimpleDateFormat("yyyy-MM", Locale.US)

        /** "d/M" for days and weeks, "M/yy" for months. */
        fun barLabel(day: String, period: TrendPeriod): String = runCatching {
            val (y, m, d) = day.split("-")
            if (period == TrendPeriod.MONTH) "${m.toInt()}/${y.substring(2)}" else "${d.toInt()}/${m.toInt()}"
        }.getOrDefault(day)
    }
}
