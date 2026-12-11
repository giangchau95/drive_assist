package com.geely.drivemem.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.ota.UpdateRepository
import com.geely.drivemem.core.data.trends.TrendsRepository
import com.geely.drivemem.core.model.AppLanguage
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.UpdateInfo
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.trends.MonthSummary
import com.geely.drivemem.core.prefs.UserPrefs
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import com.geely.drivemem.navigation.TopLevelDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShellUiState(
    val destination: TopLevelDestination = TopLevelDestination.Home,
    val appearance: Appearance = Appearance.Default,
    val language: AppLanguage = AppLanguage.Default,
    /** Green dot on the update button. */
    val updateAvailable: Boolean = false,
    val helperPrompt: HelperPrompt? = null,
    /** One-shot notice (toast); cleared with [ShellAction.NoticeShown]. */
    val notice: ShellNotice? = null,
    /** Last month's summary, auto-shown once per month on resume while parked. */
    val monthSummary: MonthSummary? = null,
    /** LFP full-charge reminder, shown after the month summary is closed. */
    val fullChargeReminder: FullChargeStatus? = null,
)

data class HelperPrompt(val info: UpdateInfo, val error: OtaActionResult.Failed? = null)

enum class ShellNotice { AppearanceAuto, AppearanceLight, AppearanceDark, HelperUpdating }

sealed interface ShellAction {
    data class Select(val destination: TopLevelDestination) : ShellAction
    data object CycleAppearance : ShellAction
    data object ToggleLanguage : ShellAction
    data object Resumed : ShellAction
    data object HelperUpdate : ShellAction
    data object HelperLater : ShellAction
    data object HelperDismiss : ShellAction
    data object NoticeShown : ShellAction
    data object MonthSummaryClosed : ShellAction
    data object FullChargeRemindTomorrow : ShellAction
    data object FullChargeReminderOk : ShellAction
}

/** State holder for the app shell: rail selection, appearance, auto update check (ComfortActivity logic). */
@HiltViewModel
class ShellViewModel @Inject constructor(
    private val updates: UpdateRepository,
    private val prefs: UserPrefs,
    private val vehicle: VehicleStateRepository,
    private val trends: TrendsRepository,
) : ViewModel() {

    private val local = MutableStateFlow(ShellUiState())

    init {
        trends.markFirstRun()
    }

    val uiState: StateFlow<ShellUiState> = combine(local, prefs.appearance, prefs.language, updates.latest) { s, appearance, language, latest ->
        s.copy(appearance = appearance, language = language, updateAvailable = latest?.newer == true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShellUiState())

    fun onAction(action: ShellAction) {
        when (action) {
            is ShellAction.Select -> local.update { it.copy(destination = action.destination) }
            ShellAction.CycleAppearance -> cycleAppearance()
            ShellAction.ToggleLanguage -> prefs.setLanguage(uiState.value.language.next())
            ShellAction.Resumed -> {
                autoCheck()
                startupDialogs()
            }
            ShellAction.HelperUpdate -> updateHelper()
            ShellAction.HelperLater -> {
                updates.snoozeHelperPrompt()
                local.update { it.copy(helperPrompt = null) }
            }
            ShellAction.HelperDismiss -> local.update { it.copy(helperPrompt = null) }
            ShellAction.NoticeShown -> local.update { it.copy(notice = null) }
            ShellAction.MonthSummaryClosed -> {
                local.update { it.copy(monthSummary = null) }
                checkFullChargeReminder()
            }
            ShellAction.FullChargeRemindTomorrow -> snoozeFullCharge(DAY_MS)
            ShellAction.FullChargeReminderOk -> snoozeFullCharge(DAY_MS / 2)
        }
    }

    private val parked: Boolean get() = vehicle.state.value.parked == true

    /** MonthlySummary.check, then FullChargeReminder.check (ComfortActivity.onResume). Only in Park. */
    private fun startupDialogs() {
        val s = local.value
        if (!parked || s.monthSummary != null || s.fullChargeReminder != null) return
        viewModelScope.launch {
            val summary = runCatching { trends.pendingMonthSummary() }.getOrNull()
            if (summary != null) {
                local.update { it.copy(monthSummary = summary) }
            } else {
                checkFullChargeReminder()
            }
        }
    }

    private fun checkFullChargeReminder() {
        if (!parked || local.value.fullChargeReminder != null) return
        viewModelScope.launch {
            val due = runCatching { trends.fullChargeReminder() }.getOrNull() ?: return@launch
            local.update { it.copy(fullChargeReminder = due) }
        }
    }

    private fun snoozeFullCharge(forMs: Long) {
        local.update { it.copy(fullChargeReminder = null) }
        viewModelScope.launch { trends.snoozeFullChargeReminder(forMs) }
    }

    private fun cycleAppearance() {
        val next = uiState.value.appearance.next()
        prefs.setAppearance(next)
        val notice = when (next) {
            Appearance.Auto -> ShellNotice.AppearanceAuto
            Appearance.Light -> ShellNotice.AppearanceLight
            Appearance.Dark -> ShellNotice.AppearanceDark
        }
        local.update { it.copy(notice = notice) }
    }

    /** On every resume: at most every 6 h and only in Park, check; prompt for ModeHelper first, else open Update. */
    private fun autoCheck() {
        viewModelScope.launch {
            val check = updates.autoCheckIfDue() ?: return@launch
            if (updates.helperPromptDue(check)) {
                local.update { it.copy(helperPrompt = HelperPrompt(check.info)) }
            } else if (check.newer && vehicle.state.value.parked == true) {
                local.update { it.copy(destination = TopLevelDestination.Update) }
            }
        }
    }

    private fun updateHelper() {
        val prompt = local.value.helperPrompt ?: return
        when (val result = updates.updateHelper(prompt.info)) {
            is OtaActionResult.Failed -> local.update { it.copy(helperPrompt = prompt.copy(error = result)) }
            OtaActionResult.Started -> local.update { it.copy(helperPrompt = null, notice = ShellNotice.HelperUpdating) }
        }
    }
}

private const val DAY_MS = 86_400_000L
