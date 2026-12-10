package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.daily.DailyRepository
import com.geely.drivemem.core.model.stats.DayItem
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.HourlySpeed
import com.geely.drivemem.core.model.stats.PeriodOverview
import kotlinx.coroutines.flow.MutableSharedFlow

/** In-memory [DailyRepository]: 14 days ending [todayDate], km = day number. */
class TestDailyRepository(var todayDate: String = "2026-12-14") : DailyRepository {
    override val updates = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val dayKm = mutableMapOf<String, Double>()
    val hourlyCalls = mutableListOf<List<String>>()

    private fun dates(): List<String> = (13 downTo 0).map { "2026-12-%02d".format(todayDate.takeLast(2).toInt() - it) }

    override fun today() = todayDate
    override suspend fun recentDays(count: Int) = dates().map { DayItem(it, it.takeLast(2).toInt().toString() + "/12", km(it)) }
    override suspend fun day(date: String) = DayOverview(date, "monday, $date", distanceKm = km(date))
    override suspend fun weeks(anchor: String, count: Int) = List(count) { i ->
        val d = DayOverview("2026-11-%02d".format(i + 1), "w$i", distanceKm = 100.0 + i)
        PeriodOverview(d.copy(date = "W$i"), listOf(d), "Week $i")
    }
    override suspend fun months(anchor: String, count: Int) = List(count) { i ->
        val d = DayOverview("2026-%02d-01".format(i + 1), "m$i", distanceKm = 1000.0 + i)
        PeriodOverview(d.copy(date = "M$i"), listOf(d), "Month $i")
    }
    override suspend fun hourly(dates: List<String>): HourlySpeed {
        hourlyCalls += dates
        return HourlySpeed(List(24) { DoubleArray(4) }, 0.0)
    }

    private fun km(date: String) = dayKm[date] ?: date.takeLast(2).toDouble()
}
