package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.charging.ChargingRepository
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.charging.ChargeCurve
import com.geely.drivemem.core.model.charging.ChargingOverview
import com.geely.drivemem.core.model.charging.ChargingProgress
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow

/** In-memory [ChargingRepository] for ViewModel tests. */
class TestChargingRepository : ChargingRepository {
    val changesFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: SharedFlow<Unit> = changesFlow
    override val progress = MutableStateFlow<ChargingProgress?>(null)
    var sessions: List<ChargeSummary> = listOf(testCharge(1, ac = true), testCharge(2, ac = false))
    var lastDc = 0L
    val costs = mutableMapOf<Long, Double>()
    val overviewCalls = mutableListOf<Int>()

    override suspend fun overview(periodDays: Int): ChargingOverview {
        overviewCalls += periodDays
        val list = sessions.sortedByDescending { it.startWallMs }
        val costed = list.filter { it.cost != null }
        return ChargingOverview(periodDays, list, list.sumOf { it.kwh }, costed.sumOf { it.cost!! }, costed.size, 500.0, emptyList())
    }

    override suspend fun curve(session: ChargeSummary) = ChargeCurve(emptyList(), emptyList(), emptyList(), null)
    override suspend fun lastDcPrice() = lastDc
    override suspend fun setLastDcPrice(vnd: Long) {
        lastDc = vnd
    }

    override fun updateCost(id: Long, cost: Double) {
        costs[id] = cost
        sessions = sessions.map { if (it.id == id) it.copy(cost = cost) else it }
        changesFlow.tryEmit(Unit)
    }
}

fun testCharge(id: Long, ac: Boolean, cost: Double? = null, startMs: Long = 1_765_000_000_000L + id * 86_400_000L) = ChargeSummary(
    id = id, startWallMs = startMs, endWallMs = startMs + 3_600_000L, socStart = 30, socEnd = 80, kwh = 20.0,
    avgPowerW = if (ac) 6_600.0 else 60_000.0, maxChargeV = if (ac) 230.0 else 400.0, samples = 100, odoStartKm = 1000.0,
    cost = cost, dismissed = false,
)
