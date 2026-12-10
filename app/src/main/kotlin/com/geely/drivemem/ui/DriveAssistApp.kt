package com.geely.drivemem.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.geely.drivemem.R
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.component.DaComingSoon
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.feature.charging.ChargingBannerRoute
import com.geely.drivemem.feature.charging.ChargingRoute
import com.geely.drivemem.feature.daily.DailyRoute
import com.geely.drivemem.feature.trends.FullChargeReminderDialog
import com.geely.drivemem.feature.trends.MonthSummaryDialog
import com.geely.drivemem.feature.trends.TrendsRoute
import com.geely.drivemem.feature.update.HelperUpdatePrompt
import com.geely.drivemem.feature.update.UpdateRoute
import com.geely.drivemem.navigation.TopLevelDestination

/** App shell: rail on the left, the selected tab on the right (ComfortActivity layout). */
@Composable
fun DriveAssistApp(state: ShellUiState, onAction: (ShellAction) -> Unit) {
    DaTheme(appearance = state.appearance) {
        DaBackground {
            Row(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 8.dp, top = 12.dp, bottom = 32.dp, end = 36.dp),
            ) {
                SideRail(
                    selected = state.destination,
                    appearance = state.appearance,
                    updateAvailable = state.updateAvailable,
                    onSelect = { onAction(ShellAction.Select(it)) },
                    onCycleAppearance = { onAction(ShellAction.CycleAppearance) },
                )
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    // Like the smali build: the charging banner sits on top of the stats tabs.
                    if (state.destination != TopLevelDestination.Update && state.destination != TopLevelDestination.Apps) {
                        ChargingBannerRoute()
                    }
                    Box(Modifier.weight(1f)) {
                        when (state.destination) {
                            TopLevelDestination.Update -> UpdateRoute()
                            TopLevelDestination.Trends -> TrendsRoute()
                            TopLevelDestination.Charging -> ChargingRoute()
                            TopLevelDestination.Daily -> DailyRoute()
                            else -> DaComingSoon(
                                title = stringResource(state.destination.label),
                                message = stringResource(R.string.coming_soon),
                            )
                        }
                    }
                }
            }
            state.helperPrompt?.let { prompt ->
                HelperUpdatePrompt(
                    error = prompt.error,
                    onUpdate = { onAction(ShellAction.HelperUpdate) },
                    onLater = { onAction(ShellAction.HelperLater) },
                    onDismiss = { onAction(ShellAction.HelperDismiss) },
                )
            }
            state.monthSummary?.let { MonthSummaryDialog(it, onClose = { onAction(ShellAction.MonthSummaryClosed) }) }
            state.fullChargeReminder?.let {
                FullChargeReminderDialog(
                    status = it,
                    onRemindTomorrow = { onAction(ShellAction.FullChargeRemindTomorrow) },
                    onOk = { onAction(ShellAction.FullChargeReminderOk) },
                )
            }
        }
    }
    NoticeToast(state.notice) { onAction(ShellAction.NoticeShown) }
}

@Composable
private fun NoticeToast(notice: ShellNotice?, onShown: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(notice) {
        val text = when (notice ?: return@LaunchedEffect) {
            ShellNotice.AppearanceAuto -> R.string.appearance_auto
            ShellNotice.AppearanceLight -> R.string.appearance_light
            ShellNotice.AppearanceDark -> R.string.appearance_dark
            ShellNotice.HelperUpdating -> com.geely.drivemem.feature.update.R.string.helper_started
        }
        val length = if (notice == ShellNotice.HelperUpdating) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        Toast.makeText(context, text, length).show()
        onShown()
    }
}
