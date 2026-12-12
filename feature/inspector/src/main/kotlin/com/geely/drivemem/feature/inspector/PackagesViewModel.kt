package com.geely.drivemem.feature.inspector

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.vhal.PackageInspectorRepository
import com.geely.drivemem.core.model.tx
import com.geely.drivemem.core.model.vhal.InstalledActivity
import com.geely.drivemem.core.model.vhal.InstalledPackage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Projection: only CarPlay / Android Auto / phone link candidates. All: every installed package. */
enum class PackageFilter { Projection, All }

data class PackagesUiState(
    val loading: Boolean = false,
    val packages: List<InstalledPackage>? = null,
    val query: String = "",
    val filter: PackageFilter = PackageFilter.Projection,
    /** Packages whose activities are shown; projection candidates start open. */
    val expanded: Set<String> = emptySet(),
    val notice: String? = null,
    /** "Search in code" panel, null when closed. */
    val code: CodeSearchState? = null,
) {
    val visible: List<InstalledPackage>
        get() = packages.orEmpty().filter { (filter == PackageFilter.All || it.projection) && it.matches(query) }

    val summary: String
        get() {
            val all = packages ?: return if (loading) tx("Reading installed apps…", "Đang đọc ứng dụng đã cài…") else ""
            return tx(
                "${all.size} packages, ${all.count { it.projection }} projection candidates · Try open starts one activity, nothing else",
                "${all.size} gói, ${all.count { it.projection }} gói chiếu điện thoại · Mở thử chỉ mở một màn hình, không đổi gì khác",
            )
        }
}

/** Strings found in apps' dex code, e.g. the intent the car's launcher uses for CarPlay. */
data class CodeSearchState(
    val pattern: String = "carplay",
    val allPackages: Boolean = true,
    val running: Boolean = false,
    val results: List<Pair<String, String>>? = null,
    val error: String? = null,
)

sealed interface PackagesAction {
    data object Scan : PackagesAction
    data class Query(val text: String) : PackagesAction
    data class Filter(val filter: PackageFilter) : PackagesAction
    data class Toggle(val packageName: String) : PackagesAction
    /** [bounds]: left, top, right, bottom on screen to open the window in, or null for the default. */
    data class Open(val packageName: String, val activity: InstalledActivity, val bounds: IntArray? = null) : PackagesAction
    data object OpenCodeSearch : PackagesAction
    data object CloseCodeSearch : PackagesAction
    data class CodePattern(val text: String) : PackagesAction
    data class CodeScope(val allPackages: Boolean) : PackagesAction
    data object RunCodeSearch : PackagesAction
    data object NoticeShown : PackagesAction
}

@HiltViewModel
class PackagesViewModel @Inject constructor(
    private val repository: PackageInspectorRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PackagesUiState())
    val uiState: StateFlow<PackagesUiState> = _uiState.asStateFlow()
    private var scanJob: Job? = null

    init {
        scan()
    }

    fun onAction(action: PackagesAction) {
        when (action) {
            PackagesAction.Scan -> scan()
            is PackagesAction.Query -> _uiState.update { it.copy(query = action.text) }
            is PackagesAction.Filter -> _uiState.update { it.copy(filter = action.filter) }
            is PackagesAction.Toggle -> _uiState.update { s ->
                s.copy(expanded = if (action.packageName in s.expanded) s.expanded - action.packageName else s.expanded + action.packageName)
            }
            is PackagesAction.Open -> {
                val msg = repository.open(action.packageName, action.activity, action.bounds)
                _uiState.update { it.copy(notice = msg) }
            }
            PackagesAction.NoticeShown -> _uiState.update { it.copy(notice = null) }
            PackagesAction.OpenCodeSearch -> _uiState.update { it.copy(code = it.code ?: CodeSearchState()) }
            PackagesAction.CloseCodeSearch -> _uiState.update { it.copy(code = null) }
            is PackagesAction.CodePattern -> _uiState.update { s -> s.copy(code = s.code?.copy(pattern = action.text)) }
            is PackagesAction.CodeScope -> _uiState.update { s -> s.copy(code = s.code?.copy(allPackages = action.allPackages)) }
            PackagesAction.RunCodeSearch -> runCodeSearch()
        }
    }

    private fun runCodeSearch() {
        val s = _uiState.value
        val code = s.code ?: return
        if (code.running) return
        val regex = runCatching { Regex(code.pattern.trim(), RegexOption.IGNORE_CASE) }.getOrElse {
            _uiState.update { st -> st.copy(code = code.copy(error = tx("Invalid pattern", "Mẫu tìm không hợp lệ"))) }
            return
        }
        if (code.pattern.isBlank()) return
        val packages = s.packages.orEmpty().filter { code.allPackages || it.projection }.map { it.packageName }
        _uiState.update { it.copy(code = code.copy(running = true, error = null, results = null)) }
        viewModelScope.launch {
            val found = runCatching { repository.searchCode(packages, regex) }
            _uiState.update { st ->
                st.copy(code = st.code?.copy(running = false, results = found.getOrDefault(emptyList()), error = found.exceptionOrNull()?.message))
            }
        }
    }

    private fun scan() {
        if (scanJob?.isActive == true) return
        _uiState.update { it.copy(loading = true) }
        scanJob = viewModelScope.launch {
            val list = runCatching { repository.scan() }.getOrDefault(emptyList())
            _uiState.update { s ->
                s.copy(loading = false, packages = list, expanded = s.expanded + list.filter { it.projection }.map { it.packageName })
            }
        }
    }
}
