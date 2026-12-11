package com.geely.drivemem.feature.daily

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.charging.ChargingRepository
import com.geely.drivemem.core.data.daily.DailyRepository
import com.geely.drivemem.core.data.weather.WeatherRepository
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.stats.DayItem
import com.geely.drivemem.core.model.stats.Granularity
import com.geely.drivemem.core.model.stats.PeriodOverview
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Daily Statistics tab (DailyStatsView): last 14 days, or 8 weeks / 12 months around the selected day. */
@HiltViewModel
class DailyViewModel @Inject constructor(
    private val repository: DailyRepository,
    private val charging: ChargingRepository,
    private val vehicle: VehicleStateRepository,
    private val weather: WeatherRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DailyUiState())
    val uiState: StateFlow<DailyUiState> = _uiState.asStateFlow()

    private var days: List<DayItem> = emptyList()
    private var periods: List<PeriodOverview> = emptyList()
    private var dayIndex = -1
    private var periodIndex = -1
    private var anchor: String? = null
    private var job: Job? = null

    init {
        reloadDays()
        viewModelScope.launch { repository.updates.collect { onLiveUpdate() } }
        viewModelScope.launch { weather.snapshot.collect { w -> _uiState.update { it.copy(weather = w.days) } } }
        viewModelScope.launch { runCatching { weather.refreshIfStale() } }
    }

    fun onAction(action: DailyAction) {
        when (action) {
            DailyAction.Refresh -> if (_uiState.value.granularity == Granularity.DAY) reloadDays() else loadPeriods()
            is DailyAction.SetGranularity -> setGranularity(action.granularity)
            is DailyAction.SelectBar -> select(action.index)
            DailyAction.Prev -> select(_uiState.value.selected - 1)
            DailyAction.Next -> select(_uiState.value.selected + 1)
            is DailyAction.EditChargeCost -> editCost(action)
            is DailyAction.RememberDcPrice -> if (action.vndPerKwh in 1 until 100_000) {
                viewModelScope.launch { charging.setLastDcPrice(action.vndPerKwh) }
            }
            is DailyAction.SaveCost -> {
                val dialog = _uiState.value.costDialog ?: return
                charging.updateCost(dialog.session.id, action.vnd.toDouble())
                _uiState.update { it.copy(costDialog = null) }
            }
            DailyAction.DismissDialog -> _uiState.update { it.copy(costDialog = null) }
            DailyAction.NoticeShown -> _uiState.update { it.copy(notice = null) }
        }
    }

    private fun launch(block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch { block() }
    }

    private fun reloadDays() = launch {
        days = repository.recentDays(14)
        if (days.isEmpty()) return@launch
        if (dayIndex !in days.indices) dayIndex = days.lastIndex
        if (_uiState.value.granularity == Granularity.DAY) showDay()
    }

    private suspend fun showDay() {
        val item = days.getOrNull(dayIndex) ?: return
        val overview = repository.day(item.date)
        val hourly = repository.hourly(listOf(item.date))
        _uiState.update {
            it.copy(
                barLabels = days.map(DayItem::shortLabel),
                barKm = days.map(DayItem::km),
                selected = dayIndex,
                navLabel = DailyText.capitalized(overview.displayDate),
                overview = overview,
                periodDays = null,
                hourly = hourly,
            )
        }
    }

    private fun setGranularity(g: Granularity) {
        val current = _uiState.value.granularity
        if (g == current) return
        _uiState.update { it.copy(granularity = g) }
        if (g == Granularity.DAY) {
            launch { showDay() }
        } else {
            if (anchor == null) anchor = days.getOrNull(dayIndex)?.date ?: repository.today()
            periodIndex = -1
            loadPeriods()
        }
    }

    private fun loadPeriods() = launch {
        val g = _uiState.value.granularity
        val a = anchor ?: repository.today()
        periods = if (g == Granularity.WEEK) repository.weeks(a, 8) else repository.months(a, 12)
        if (periodIndex !in periods.indices) periodIndex = periods.lastIndex
        showPeriod()
    }

    private suspend fun showPeriod() {
        val g = _uiState.value.granularity
        val p = periods.getOrNull(periodIndex) ?: return
        val hourly = repository.hourly(p.days.map { it.date })
        _uiState.update {
            it.copy(
                barLabels = periods.map { o ->
                    val first = o.days.firstOrNull()?.date ?: ""
                    if (g == Granularity.WEEK) DailyText.weekLabel(first) else DailyText.monthLabel(first)
                },
                barKm = periods.map { o -> o.totals.distanceKm },
                selected = periodIndex,
                navLabel = p.label,
                overview = p.totals,
                periodDays = p.days.reversed().filter { d -> d.distanceKm > 0.05 || d.chargeCount > 0 },
                hourly = hourly,
            )
        }
    }

    private fun select(index: Int) {
        if (_uiState.value.granularity == Granularity.DAY) {
            if (index !in days.indices || index == dayIndex) return
            dayIndex = index
            launch { showDay() }
        } else {
            if (index !in periods.indices || index == periodIndex) return
            periodIndex = index
            launch { showPeriod() }
        }
    }

    /** Every 30 s tick: update today's bar, and the cards if today is shown (DailyStatsView.onLiveTick). */
    private fun onLiveUpdate() {
        if (_uiState.value.granularity != Granularity.DAY || days.isEmpty() || job?.isActive == true) return
        viewModelScope.launch {
            val today = repository.today()
            if (days.last().date != today) {
                reloadDays()
                return@launch
            }
            val overview = repository.day(today)
            days = days.dropLast(1) + days.last().copy(km = overview.distanceKm)
            if (dayIndex == days.lastIndex) {
                showDay()
            } else {
                _uiState.update { it.copy(barKm = days.map(DayItem::km)) }
            }
        }
    }

    private fun editCost(action: DailyAction.EditChargeCost) {
        val s = action.session
        if (s.inProgress || s.chargeId <= 0) return
        if (vehicle.state.value.parked != true) {
            _uiState.update { it.copy(notice = com.geely.drivemem.core.model.tx("Cost can only be entered while parked.", "Chỉ nhập chi phí được khi xe đang đỗ.")) }
            return
        }
        viewModelScope.launch {
            val summary = ChargeSummary(
                id = s.chargeId, startWallMs = s.startMs, endWallMs = s.endMs, socStart = s.socStart, socEnd = s.socEnd,
                kwh = s.kwh, avgPowerW = s.avgPowerKw * 1000, maxChargeV = if (s.isDcfc) 400.0 else 230.0, samples = 0,
                odoStartKm = 0.0, cost = s.cost, dismissed = false,
            )
            _uiState.update { it.copy(costDialog = CostDialog(summary, charging.lastDcPrice())) }
        }
    }
}
