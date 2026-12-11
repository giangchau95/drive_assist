package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.dashboard.DashboardRepository
import com.geely.drivemem.core.model.dashboard.DashboardSummary
import com.geely.drivemem.core.model.dashboard.LiveCar
import com.geely.drivemem.core.model.stats.DayOverview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

class TestDashboardRepository(
    var summary: DashboardSummary = DashboardSummary(
        today = DayOverview("2026-12-11", "Friday, December 11"),
        month = DayOverview("2026-12", "December 2026"),
        lastCharge = null,
        fullCharge = null,
    ),
) : DashboardRepository {
    val liveState = MutableStateFlow(LiveCar())
    private val updatesFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    var summaryCalls = 0

    fun emitUpdate() {
        updatesFlow.tryEmit(Unit)
    }

    override val updates: Flow<Unit> = updatesFlow
    override fun live(intervalMs: Long): Flow<LiveCar> = liveState

    override suspend fun summary(): DashboardSummary {
        summaryCalls++
        return summary
    }
}
