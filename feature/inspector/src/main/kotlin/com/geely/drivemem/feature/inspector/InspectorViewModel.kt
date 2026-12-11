package com.geely.drivemem.feature.inspector

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.vhal.VhalInspectorRepository
import com.geely.drivemem.core.model.vhal.VhalProperty
import com.geely.drivemem.core.model.vhal.VhalReport
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class InspectorFilter(val label: String) { All("All"), Readable("Readable"), Known("Known"), Vendor("Vendor") }

data class InspectorUiState(
    val loading: Boolean = false,
    val report: VhalReport? = null,
    val query: String = "",
    val filter: InspectorFilter = InspectorFilter.Readable,
    val notice: String? = null,
) {
    val visible: List<VhalProperty>
        get() = report?.properties.orEmpty().filter { p ->
            when (filter) {
                InspectorFilter.All -> true
                InspectorFilter.Readable -> p.value != null
                InspectorFilter.Known -> p.name != null
                InspectorFilter.Vendor -> p.group == "Vendor"
            }
        }.filter { p ->
            val q = query.trim()
            q.isEmpty() ||
                p.hexId.contains(q, ignoreCase = true) ||
                p.id.toString().contains(q) ||
                p.name?.contains(q, ignoreCase = true) == true ||
                p.value?.contains(q, ignoreCase = true) == true
        }

    val summary: String
        get() {
            val r = report ?: return if (loading) "Reading the car's properties…" else ""
            if (!r.connected) return "The car service did not answer. This screen only works on the head unit."
            val readable = r.properties.count { it.value != null }
            return "${r.properties.size} properties, $readable readable · read only, nothing is written to the car"
        }
}

sealed interface InspectorAction {
    data object Scan : InspectorAction
    data class Query(val text: String) : InspectorAction
    data class Filter(val filter: InspectorFilter) : InspectorAction
    data object Export : InspectorAction
    data object NoticeShown : InspectorAction
}

@HiltViewModel
class InspectorViewModel @Inject constructor(
    private val repository: VhalInspectorRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InspectorUiState())
    val uiState: StateFlow<InspectorUiState> = _uiState.asStateFlow()
    private var scanJob: Job? = null

    init {
        scan()
    }

    fun onAction(action: InspectorAction) {
        when (action) {
            InspectorAction.Scan -> scan()
            is InspectorAction.Query -> _uiState.update { it.copy(query = action.text) }
            is InspectorAction.Filter -> _uiState.update { it.copy(filter = action.filter) }
            InspectorAction.Export -> export()
            InspectorAction.NoticeShown -> _uiState.update { it.copy(notice = null) }
        }
    }

    private fun scan() {
        if (scanJob?.isActive == true) return
        _uiState.update { it.copy(loading = true) }
        scanJob = viewModelScope.launch {
            val report = runCatching { repository.scan() }.getOrElse { VhalReport(emptyList(), 0, connected = false) }
            _uiState.update { it.copy(loading = false, report = report) }
        }
    }

    private fun export() {
        val report = _uiState.value.report ?: return
        viewModelScope.launch {
            val msg = runCatching { "Saved: " + repository.export(report) }.getOrElse { "Could not save: ${it.message}" }
            _uiState.update { it.copy(notice = msg) }
        }
    }
}
