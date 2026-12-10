package com.geely.drivemem.feature.trends

import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.trends.MonthSummary
import com.geely.drivemem.core.model.trends.TrendPeriod
import com.geely.drivemem.core.model.trends.TrendSeries
import org.junit.Assert.assertEquals
import org.junit.Test

class TrendsTextTest {
    @Test
    fun `deltas compare the last two bars`() {
        assertEquals("▼ 50% vs yesterday", TrendsChartText.delta(listOf(10.0, 5.0), TrendPeriod.DAY))
        assertEquals("0% vs last week", TrendsChartText.delta(listOf(10.0, 10.0), TrendPeriod.WEEK))
        assertEquals("no data last month", TrendsChartText.delta(listOf(0.0, 5.0), TrendPeriod.MONTH))
        assertEquals("", TrendsChartText.delta(listOf(0.0, 0.0), TrendPeriod.MONTH))
    }

    @Test
    fun `cost line`() {
        val noCosts = TrendsChartText.of(TrendSeries(listOf("a", "b"), listOf(1.0, 2.0), listOf(0.0, 0.0)), TrendPeriod.DAY)
        assertEquals("No charging costs yet", noCosts.costSub)
        assertEquals("—", noCosts.costHead)
        val costs = TrendsChartText.of(TrendSeries(listOf("a", "b"), listOf(100.0, 200.0), listOf(100_000.0, 150_000.0)), TrendPeriod.WEEK)
        assertEquals("150,000 đ", costs.costHead)
        assertEquals("▲ 50% vs last week  ·  750 đ/km", costs.costSub)
        assertEquals("The last bar is the current week, still in progress.", costs.note)
    }

    @Test
    fun `full charge texts`() {
        assertEquals("No 100% charge recorded yet", FullChargeText.of(FullChargeStatus(0, 5, 30, false)).head)
        assertEquals("Charged to 100% today", FullChargeText.of(FullChargeStatus(1_000, 0, 30, false)).head)
        assertEquals("12 days since the last 100% charge", FullChargeText.of(FullChargeStatus(1_000, 12, 15, false)).head)
    }

    @Test
    fun `month summary texts`() {
        val t = MonthSummaryText.of(MonthSummary("k", "n", 1000.0, 150.0, 500_000.0, 7, 2, 800.0, 500_000.0, true))
        assertEquals("1,000 km", t.distance)
        assertEquals("  (▲ 25% vs the month before)", t.distanceSub)
        assertEquals("500 đ/km  (same as the month before)", t.costSub)
        assertEquals("7  ·  150 kWh", t.sessions)
        assertEquals("2 full charges to 100%", t.sessionsSub)
        val noCost = MonthSummaryText.of(MonthSummary("k", "n", 10.0, 0.0, 0.0, 0, 0, 0.0, 0.0, false))
        assertEquals("Enter DC prices in Charging history to complete this", noCost.costSub)
        assertEquals("No charge to 100% this month", noCost.sessionsSub)
    }
}
