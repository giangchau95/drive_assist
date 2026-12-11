package com.geely.drivemem.feature.charging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.charging.ChargingRepository
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Charging history tab (ChargeStatsView). */
@HiltViewModel
class ChargingViewModel @Inject constructor(
    private val repository: ChargingRepository,
    private val vehicle: VehicleStateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChargingUiState())
    val uiState: StateFlow<ChargingUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        refresh()
        viewModelScope.launch { repository.changes.collect { refresh() } }
    }

    fun onAction(action: ChargingAction) {
        when (action) {
            ChargingAction.Refresh -> refresh()
            is ChargingAction.SelectPeriod -> if (action.days != _uiState.value.periodDays) {
                _uiState.update { it.copy(periodDays = action.days) }
                refresh()
            }
            is ChargingAction.Select -> _uiState.update { it.copy(selectedId = action.id) }
            is ChargingAction.EditCost -> parkedOnly {
                viewModelScope.launch {
                    val last = repository.lastDcPrice()
                    _uiState.update { it.copy(dialog = ChargingDialog.Cost(action.session, last)) }
                }
            }
            is ChargingAction.ShowCurve -> parkedOnly {
                _uiState.update { it.copy(dialog = ChargingDialog.Curve(action.session, null)) }
                viewModelScope.launch {
                    val curve = repository.curve(action.session)
                    _uiState.update { s ->
                        val open = s.dialog as? ChargingDialog.Curve
                        if (open?.session?.id == action.session.id) s.copy(dialog = open.copy(curve = curve)) else s
                    }
                }
            }
            is ChargingAction.RememberDcPrice -> if (action.vndPerKwh in 1 until 100_000) {
                viewModelScope.launch { repository.setLastDcPrice(action.vndPerKwh) }
            }
            is ChargingAction.SaveCost -> {
                repository.updateCost(action.id, action.vnd.toDouble())
                _uiState.update { it.copy(dialog = null) }
            }
            ChargingAction.DismissDialog -> _uiState.update { it.copy(dialog = null) }
            ChargingAction.NoticeShown -> _uiState.update { it.copy(notice = null) }
        }
    }

    private inline fun parkedOnly(block: () -> Unit) {
        if (vehicle.state.value.parked == true) block() else _uiState.update { it.copy(notice = PARKED_ONLY) }
    }

    private fun refresh() {
        val days = _uiState.value.periodDays
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val overview = runCatching { repository.overview(days) }.getOrNull() ?: return@launch
            _uiState.update { s ->
                if (s.periodDays != days) return@update s
                val keep = overview.sessions.any { it.id == s.selectedId }
                s.copy(overview = overview, selectedId = if (keep) s.selectedId else overview.sessions.firstOrNull()?.id ?: -1)
            }
        }
    }

    companion object {
        val PARKED_ONLY get() = com.geely.drivemem.core.model.tx("Cost can only be entered while parked.", "Chỉ nhập chi phí được khi xe đang đỗ.")
    }
}
