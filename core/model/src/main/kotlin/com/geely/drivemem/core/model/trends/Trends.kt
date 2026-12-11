package com.geely.drivemem.core.model.trends

/** Bar granularity of the Trends tab: last 14 days, 8 weeks or 6 months. */
enum class TrendPeriod(val unit: String, val subtitle: String, val unitVi: String, val subtitleVi: String) {
    DAY("day", "last 14 days", "ngày", "14 ngày qua"),
    WEEK("week", "last 8 weeks", "tuần", "8 tuần qua"),
    MONTH("month", "last 6 months", "tháng", "6 tháng qua"),
}

/** One bar per day/week/month, oldest first; the last one is the period in progress. */
data class TrendSeries(val labels: List<String>, val distanceKm: List<Double>, val cost: List<Double>)

/** LFP full-charge tracking (FullCharge in the smali build). lastFullMs 0 = none recorded. */
data class FullChargeStatus(
    val lastFullMs: Long,
    val daysSince: Int,
    val intervalDays: Int,
    val isDue: Boolean,
)

/** Totals of one calendar month for the Monthly summary dialog. */
data class MonthSummary(
    val key: String,
    val name: String,
    val km: Double,
    val kwhCharged: Double,
    val cost: Double,
    val charges: Int,
    val fullCharges: Int,
    val prevKm: Double,
    val prevCost: Double,
    val hasPrev: Boolean,
) {
    val hasData: Boolean get() = km > 0.0 || charges > 0 || cost > 0.0
}
