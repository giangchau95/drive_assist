package com.geely.drivemem.feature.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.ota.UpdatePolicy
import com.geely.drivemem.core.data.ota.UpdateRepository
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.UpdateCheck
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Update tab: port of OtaDialog. Opening the tab shows the last known release if it is newer,
 * otherwise checks right away (as the dialog did on open).
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repository: UpdateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UpdateUiState(installed = repository.installedVersions()))
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var timeoutJob: Job? = null

    init {
        val known = repository.latest.value
        if (known != null && known.newer) showCheck(known) else checkNow()
        // A check started elsewhere (auto check on resume) also updates this tab.
        viewModelScope.launch {
            repository.latest.collect { check ->
                if (check != null && _uiState.value.status.isPassive()) showCheck(check)
            }
        }
    }

    fun onAction(action: UpdateAction) {
        when (action) {
            UpdateAction.CheckNow -> checkNow()
            UpdateAction.InstallNow -> installNow()
            UpdateAction.RequestUninstall -> _uiState.update { it.copy(confirmingUninstall = true) }
            UpdateAction.DismissUninstall -> _uiState.update { it.copy(confirmingUninstall = false) }
            UpdateAction.ConfirmUninstall -> uninstall()
        }
    }

    private fun checkNow() {
        if (checkJob?.isActive == true) return
        _uiState.update { it.copy(status = UpdateStatus.Checking, installed = repository.installedVersions()) }
        checkJob = viewModelScope.launch {
            repository.check()
                .onSuccess(::showCheck)
                .onFailure { e ->
                    val msg = e.message ?: e.toString()
                    _uiState.update { it.copy(status = UpdateStatus.CheckFailed(msg)) }
                }
        }
    }

    private fun showCheck(check: UpdateCheck) {
        _uiState.update {
            it.copy(
                installed = repository.installedVersions(),
                release = check.info,
                status = if (check.newer) UpdateStatus.Available(check.info) else UpdateStatus.UpToDate(check.info),
            )
        }
    }

    private fun installNow() {
        val info = _uiState.value.release ?: return
        when (val result = repository.installUpdate(info)) {
            is OtaActionResult.Failed ->
                _uiState.update { it.copy(status = UpdateStatus.ActionFailed(result, retryInstall = true)) }
            OtaActionResult.Started -> {
                _uiState.update { it.copy(status = UpdateStatus.Installing(info)) }
                timeoutJob?.cancel()
                timeoutJob = viewModelScope.launch {
                    delay(UpdatePolicy.INSTALL_TIMEOUT_MS)
                    _uiState.update { s ->
                        if (s.status is UpdateStatus.Installing) s.copy(status = UpdateStatus.InstallTimedOut(info)) else s
                    }
                }
            }
        }
    }

    private fun uninstall() {
        _uiState.update { it.copy(confirmingUninstall = false) }
        val status = when (val result = repository.uninstallAll()) {
            is OtaActionResult.Failed -> UpdateStatus.ActionFailed(result, retryInstall = false)
            OtaActionResult.Started -> UpdateStatus.Uninstalling
        }
        _uiState.update { it.copy(status = status) }
    }

    /** States that a background check may overwrite (never interrupt an install or an error the user must read). */
    private fun UpdateStatus.isPassive() =
        this is UpdateStatus.Idle || this is UpdateStatus.UpToDate || this is UpdateStatus.Available
}
