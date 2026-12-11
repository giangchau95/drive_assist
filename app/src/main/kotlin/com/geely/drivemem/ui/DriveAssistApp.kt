package com.geely.drivemem.ui

import com.geely.drivemem.ui.demo.DemoOverlay
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.unit.dp
import com.geely.drivemem.R
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.feature.apps.AppsRoute
import com.geely.drivemem.feature.dashboard.DashboardRoute
import com.geely.drivemem.feature.inspector.InspectorRoute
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
    // Laid out for a 1800 x 1080 dp landscape screen; any other screen (an emulator, another
    // display density) gets the same layout scaled to fit, so no card is squeezed or clipped.
    // A narrow window (split screen) switches to the vertical layout: it is laid out for a
    // 1000 dp wide window (760 dp for the small side of 7:3), scaled by width, and scrolls.
    // The EX2's dock (climate / apps bar) floats over the bottom ~110 px of every app window
    // without reporting an inset, so that band is kept free. The scale still comes from the
    // whole window, so the UI keeps its size and only gets a little shorter (car test 2026-12-11).
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val aspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 2f
        val compact = aspect < com.geely.drivemem.core.designsystem.layout.COMPACT_ASPECT
        val scale = if (compact) {
            (maxWidth.value / (if (aspect < 0.75f) NARROW_WIDTH_DP else COMPACT_WIDTH_DP)).coerceIn(0.4f, 1.15f)
        } else {
            minOf(maxWidth.value / DESIGN_WIDTH_DP, maxHeight.value / DESIGN_HEIGHT_DP).coerceIn(0.4f, 1.15f)
        }
        val base = androidx.compose.ui.platform.LocalDensity.current
        // Font scale fixed at 1: the cards are laid out to a fixed design, and the head unit's
        // larger system font cut off their last lines (car test 2026-12-11).
        Box(Modifier.fillMaxSize().padding(bottom = CAR_DOCK_DP.dp)) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density * scale, 1f),
                com.geely.drivemem.core.designsystem.layout.LocalCompact provides compact,
            ) {
                LocalizedApp(state.language) { ScaledApp(state, onAction) }
            }
        }
    }
}

/**
 * Provides the chosen UI language: [com.geely.drivemem.core.designsystem.i18n.tr] for texts kept in
 * code, and a resources object in that locale for stringResource and toasts. The context stays a
 * wrapper around the activity so Hilt still finds it.
 */
@Composable
private fun LocalizedApp(language: com.geely.drivemem.core.model.AppLanguage, content: @Composable () -> Unit) {
    com.geely.drivemem.core.model.AppLanguage.current = language
    val baseContext = LocalContext.current
    val baseConfig = androidx.compose.ui.platform.LocalConfiguration.current
    val config = androidx.compose.runtime.remember(baseConfig, language) {
        android.content.res.Configuration(baseConfig).apply { setLocale(java.util.Locale(language.key)) }
    }
    val context = androidx.compose.runtime.remember(baseContext, config) {
        val res = baseContext.createConfigurationContext(config).resources
        object : android.content.ContextWrapper(baseContext) {
            override fun getResources(): android.content.res.Resources = res
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage provides language,
        androidx.compose.ui.platform.LocalConfiguration provides config,
        LocalContext provides context,
        content = content,
    )
}

private const val DESIGN_WIDTH_DP = 1800f
private const val DESIGN_HEIGHT_DP = 1080f
private const val COMPACT_WIDTH_DP = 1000f
private const val CAR_DOCK_DP = 110
private const val NARROW_WIDTH_DP = 760f

@Composable
private fun ScaledApp(state: ShellUiState, onAction: (ShellAction) -> Unit) {
    val compact = com.geely.drivemem.core.designsystem.layout.LocalCompact.current
    DaTheme(appearance = state.appearance) {
        DaBackground {
            Row(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 8.dp, top = 12.dp, bottom = 12.dp, end = if (compact) 16.dp else 36.dp),
            ) {
                SideRail(
                    selected = state.destination,
                    appearance = state.appearance,
                    updateAvailable = state.updateAvailable,
                    onSelect = { onAction(ShellAction.Select(it)) },
                    onCycleAppearance = { onAction(ShellAction.CycleAppearance) },
                )
                Spacer(Modifier.width(if (compact) 12.dp else 24.dp))
                Column(Modifier.weight(1f)) {
                    // Like the smali build: the charging banner sits on top of the stats tabs.
                    val stats = state.destination in STATS_TABS
                    AnimatedVisibility(visible = stats, enter = fadeIn(), exit = fadeOut()) { ChargingBannerRoute() }
                    // No tab animation: on the head unit, composing the new tab while the old one
                    // still animates out made every switch stutter (car test 2026-12-11).
                    val destination = state.destination
                    Box(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxSize()) {
                            when (destination) {
                                TopLevelDestination.Home -> DashboardRoute(
                                    onOpenInspector = { onAction(ShellAction.Select(TopLevelDestination.Inspector)) },
                                    language = state.language,
                                    onToggleLanguage = { onAction(ShellAction.ToggleLanguage) },
                                )
                                TopLevelDestination.Update -> UpdateRoute()
                                TopLevelDestination.Trends -> TrendsRoute()
                                TopLevelDestination.Charging -> ChargingRoute()
                                TopLevelDestination.Daily -> DailyRoute()
                                TopLevelDestination.Apps -> AppsRoute()
                                TopLevelDestination.Inspector -> InspectorRoute()
                            }
                        }
                    }
                }
            }
            if (com.geely.drivemem.BuildConfig.DEMO) DemoOverlay()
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

private val STATS_TABS = setOf(TopLevelDestination.Daily, TopLevelDestination.Charging, TopLevelDestination.Trends)
