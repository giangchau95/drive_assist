package com.geely.drivemem.feature.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.trends.TrendsRepository
import com.geely.drivemem.core.model.trends.TrendPeriod
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Trends tab (TrendsView): distance and cost bars, LFP full-charge tracker, AC price. */
@HiltViewModel
class TrendsViewModel @Inject constructor(
    private val repository: TrendsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrendsUiState())
    val uiState: StateFlow<TrendsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun onAction(action: TrendsAction) {
        val state = _uiState.value
        when (action) {
            TrendsAction.Refresh -> refresh()
            is TrendsAction.SelectPeriod -> if (action.period != state.period) {
                _uiState.update { it.copy(period = action.period, series = null) }
                refresh()
            }
            TrendsAction.ToggleInterval -> launchThenRefresh {
                val current = state.fullCharge?.intervalDays ?: 30
                repository.setFullChargeInterval(if (current == 30) 15 else 30)
            }
            TrendsAction.PickFullChargeDate -> showDialog(TrendsDialog.FullChargeDate)
            is TrendsAction.FullChargeDatePicked -> {
                showDialog(null)
                launchThenRefresh { repository.setManualFullCharge(action.dayStartMs) }
            }
            TrendsAction.EditAcPrice -> showDialog(TrendsDialog.AcPrice)
            is TrendsAction.AcPriceEntered -> {
                showDialog(null)
                val vnd = action.text.trim().toDoubleOrNull()?.let { Math.round(it) }
                if (vnd != null && vnd > 0) launchThenRefresh { repository.setAcPrice(vnd) }
            }
            TrendsAction.AskRecalc -> showDialog(TrendsDialog.ConfirmRecalc)
            TrendsAction.ConfirmRecalc -> {
                showDialog(null)
                launchThenRefresh {
                    val n = repository.recalculateAcCosts()
                    _uiState.update { it.copy(notice = com.geely.drivemem.core.model.tx("Recalculated $n AC session${if (n == 1) "" else "s"}", "Đã tính lại $n phiên sạc AC")) }
                }
            }
            TrendsAction.ShowLastMonth -> viewModelScope.launch {
                val summary = repository.lastMonthSummary()
                _uiState.update {
                    if (summary != null) it.copy(dialog = TrendsDialog.Summary(summary)) else it.copy(notice = com.geely.drivemem.core.model.tx("No data for last month yet", "Chưa có dữ liệu tháng trước"))
                }
            }
            TrendsAction.DismissDialog -> showDialog(null)
            TrendsAction.NoticeShown -> _uiState.update { it.copy(notice = null) }
        }
    }

    private fun showDialog(dialog: TrendsDialog?) = _uiState.update { it.copy(dialog = dialog) }

    private fun launchThenRefresh(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            refresh()
        }
    }

    private fun refresh() {
        val period = _uiState.value.period
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val series = runCatching { repository.series(period) }.getOrNull()
            val full = runCatching { repository.fullCharge() }.getOrNull()
            val price = repository.acPrice()
            _uiState.update { s ->
                if (s.period != period) s else s.copy(series = series ?: s.series, fullCharge = full ?: s.fullCharge, acPrice = price)
            }
        }
    }

    companion object {
        val PERIODS = TrendPeriod.entries
    }
}
