package com.geely.drivemem.feature.apps

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.data.apps.AppsPolicy
import com.geely.drivemem.core.data.apps.AppsRepository
import com.geely.drivemem.core.data.ota.UpdateRepository
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.apps.CatalogApp
import com.geely.drivemem.core.model.apps.StoreBlock
import com.geely.drivemem.core.model.apps.StoreStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Apps tab: port of AppsView. */
@HiltViewModel
class AppsViewModel @Inject constructor(
    private val repository: AppsRepository,
    private val updates: UpdateRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

    private var apps: List<CatalogApp> = emptyList()
    private val statuses = mutableMapOf<String, StoreStatus>()
    private var loadJob: Job? = null

    init {
        refresh()
        viewModelScope.launch {
            repository.storeStatus().collect { (pkg, status) ->
                statuses[pkg] = status
                render()
            }
        }
    }

    fun onAction(action: AppsAction) {
        when (action) {
            AppsAction.Refresh -> refresh()
            AppsAction.Resume -> render()
            is AppsAction.Install -> install(action.pkg)
            is AppsAction.Open -> if (!repository.open(action.pkg)) notice(AppsText.NO_LAUNCHER)
            is AppsAction.RequestUninstall -> requestUninstall(action.pkg)
            AppsAction.ConfirmUninstall -> confirmUninstall()
            AppsAction.DismissUninstall -> _uiState.update { it.copy(confirmUninstall = null) }
            AppsAction.HelperUpdate -> updateHelper()
            AppsAction.HelperLater -> _uiState.update { it.copy(helperPrompt = false) }
            AppsAction.NoticeShown -> _uiState.update { it.copy(notice = null) }
        }
    }

    suspend fun icon(app: CatalogApp): Bitmap? = repository.icon(app)

    private fun refresh() {
        if (loadJob?.isActive == true) return
        _uiState.update { it.copy(loading = true, loadError = null) }
        render()
        loadJob = viewModelScope.launch {
            repository.catalog()
                .onSuccess { list ->
                    apps = list
                    _uiState.update { it.copy(loading = false, loadError = null) }
                }
                .onFailure { e -> _uiState.update { it.copy(loading = false, loadError = e.message ?: e.toString()) } }
            render()
        }
    }

    /** Rebuilds the cards; installed versions are read fresh each time, like AppsView.render. */
    private fun render() {
        val now = clock.nowMs()
        statuses.entries.forEach { e ->
            if (AppsPolicy.timedOut(e.value, now)) e.setValue(StoreStatus(StoreStatus.ERROR, AppsText.NO_RESPONSE))
        }
        val cards = apps.map { AppCard(it, repository.installed(it.pkg), statuses[it.pkg]) }
        _uiState.update { s ->
            s.copy(
                cards = cards,
                confirmUninstall = s.confirmUninstall?.let { c -> cards.firstOrNull { it.app.pkg == c.app.pkg } },
            )
        }
    }

    private fun install(pkg: String) {
        handle(pkg, repository.install(pkg))
    }

    private fun requestUninstall(pkg: String) {
        val block = repository.storeBlock()
        if (block != null) {
            handle(pkg, block)
            return
        }
        _uiState.update { s -> s.copy(confirmUninstall = s.cards.firstOrNull { it.app.pkg == pkg }) }
    }

    private fun confirmUninstall() {
        val card = _uiState.value.confirmUninstall ?: return
        _uiState.update { it.copy(confirmUninstall = null) }
        handle(card.app.pkg, repository.uninstall(card.app.pkg))
    }

    /** null block = the request went out: show "Starting" and give ModeHelper 20 s to answer. */
    private fun handle(pkg: String, block: StoreBlock?) {
        if (block == null) {
            statuses[pkg] = StoreStatus(StoreStatus.START, "", 0, startedAtMs = clock.nowMs())
            render()
            viewModelScope.launch {
                delay(AppsPolicy.START_TIMEOUT_MS + 1_000)
                if (statuses[pkg]?.state == StoreStatus.START) render()
            }
            return
        }
        if (block == StoreBlock.HelperOutdated) _uiState.update { it.copy(helperPrompt = true) }
        statuses[pkg] = StoreStatus(StoreStatus.ERROR, AppsText.block(block))
        render()
    }

    private fun updateHelper() {
        _uiState.update { it.copy(helperPrompt = false) }
        viewModelScope.launch {
            updates.check()
                .onSuccess { check ->
                    val msg = when (val r = updates.updateHelper(check.info)) {
                        OtaActionResult.Started -> AppsText.HELPER_UPDATING
                        is OtaActionResult.Failed -> failureText(r.reason, r.detail)
                    }
                    notice(msg)
                }
                .onFailure { e -> notice(com.geely.drivemem.core.model.tx("Could not check for updates: ", "Không kiểm tra được cập nhật: ") + (e.message ?: e)) }
        }
    }

    private fun failureText(reason: OtaFailure, detail: String?): String = when (reason) {
        OtaFailure.NotParked -> AppsText.block(StoreBlock.NotParked)
        OtaFailure.Charging -> AppsText.block(StoreBlock.Charging)
        OtaFailure.VehicleStateUnknown -> AppsText.block(StoreBlock.VehicleStateUnknown)
        OtaFailure.HelperMissing, OtaFailure.HelperMissingForUninstall -> AppsText.block(StoreBlock.HelperMissing)
        OtaFailure.NoHelperUpdate, OtaFailure.InvalidUrl -> com.geely.drivemem.core.model.tx("No ModeHelper update is published.", "Chưa có bản cập nhật ModeHelper.")
        OtaFailure.HelperOutdatedForUninstall -> AppsText.block(StoreBlock.HelperOutdated)
        OtaFailure.BroadcastFailed -> com.geely.drivemem.core.model.tx("Could not start: ", "Không bắt đầu được: ") + detail.orEmpty()
    }

    private fun notice(text: String) {
        _uiState.update { it.copy(notice = text) }
    }
}
