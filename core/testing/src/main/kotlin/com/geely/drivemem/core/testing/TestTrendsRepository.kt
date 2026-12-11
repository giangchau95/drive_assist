package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.trends.TrendsRepository
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.trends.MonthSummary
import com.geely.drivemem.core.model.trends.TrendPeriod
import com.geely.drivemem.core.model.trends.TrendSeries

/** In-memory [TrendsRepository] for ViewModel tests. */
class TestTrendsRepository : TrendsRepository {
    var seriesByPeriod: Map<TrendPeriod, TrendSeries> = TrendPeriod.entries.associateWith {
        TrendSeries(listOf("1/12", "2/12"), listOf(10.0, 20.0), listOf(0.0, 50_000.0))
    }
    var status = FullChargeStatus(lastFullMs = 0, daysSince = 3, intervalDays = 30, isDue = false)
    var acPrice = 5500L
    var summary: MonthSummary? = null
    var pending: MonthSummary? = null
    var reminder: FullChargeStatus? = null
    var recalculated = 0
    var manualFullMs = 0L
    var snoozedForMs = 0L
    val seriesCalls = mutableListOf<TrendPeriod>()

    override suspend fun series(period: TrendPeriod): TrendSeries {
        seriesCalls += period
        return seriesByPeriod.getValue(period)
    }

    override suspend fun fullCharge() = status
    override suspend fun setFullChargeInterval(days: Int) {
        status = status.copy(intervalDays = days)
    }

    override suspend fun setManualFullCharge(dayStartMs: Long) {
        manualFullMs = dayStartMs
    }

    override suspend fun acPrice() = acPrice
    override suspend fun setAcPrice(vnd: Long) {
        acPrice = vnd
    }

    override suspend fun recalculateAcCosts(): Int = (++recalculated).let { 4 }
    override suspend fun lastMonthSummary() = summary
    override suspend fun pendingMonthSummary() = pending.also { pending = null }
    override suspend fun fullChargeReminder() = reminder
    override suspend fun snoozeFullChargeReminder(forMs: Long) {
        snoozedForMs = forMs
        reminder = null
    }

    override fun markFirstRun() = Unit
}
