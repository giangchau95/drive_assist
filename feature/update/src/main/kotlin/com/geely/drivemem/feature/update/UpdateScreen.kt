package com.geely.drivemem.feature.update

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.designsystem.component.DaBackground
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaScreenHeader
import com.geely.drivemem.core.designsystem.component.DaDialog
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.Appearance
import com.geely.drivemem.core.model.InstalledVersions
import com.geely.drivemem.core.model.UpdateInfo

/** Route: binds the ViewModel. Everything below it is stateless and previewable. */
@Composable
fun UpdateRoute(
    modifier: Modifier = Modifier,
    viewModel: UpdateViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    UpdateScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier, launcherCard = { LauncherModeRoute() })
}

@Composable
fun UpdateScreen(
    uiState: UpdateUiState,
    onAction: (UpdateAction) -> Unit,
    modifier: Modifier = Modifier,
    display: DisplayInfo? = rememberDisplayInfo(),
    launcherCard: @Composable () -> Unit = {},
) {
    val spacing = DaTheme.spacing
    // Split screen: the two columns stack and the tab scrolls; the release card keeps a fixed height.
    val compact = com.geely.drivemem.core.designsystem.layout.LocalCompact.current
    Column(if (compact) modifier.fillMaxSize().verticalScroll(rememberScrollState()) else modifier.fillMaxSize()) {
    DaScreenHeader(
        title = stringResource(R.string.update_title),
        subtitle = stringResource(
            R.string.update_installed,
            uiState.installed.appVersionName,
            uiState.installed.appVersionCode,
        ),
    )
    com.geely.drivemem.core.designsystem.layout.DaAdaptiveRow(
        modifier = if (compact) Modifier else Modifier.weight(1f),
        weights = listOf(1.6f, 1f),
    ) { slot, m ->
      if (slot == 0) DaCard(modifier = if (compact) m.height(560.dp) else m.fillMaxWidth()) {
            StatusLine(uiState.status)
            Spacer(Modifier.height(spacing.sm))
            Changelog(uiState.release, Modifier.weight(1f, fill = false))
            Spacer(Modifier.height(spacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (uiState.canCheck) {
                    DaButton(stringResource(R.string.update_action_check), { onAction(UpdateAction.CheckNow) })
                }
                if (uiState.canInstall) {
                    DaButton(
                        stringResource(R.string.update_action_install),
                        { onAction(UpdateAction.InstallNow) },
                        style = DaButtonStyle.Primary,
                    )
                }
            }
        }
        else Column(modifier = m, verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            DeviceCard(uiState.installed, display)
            launcherCard()
            DaCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.update_uninstall_message),
                    style = DaTheme.typography.bodyDim,
                    color = DaTheme.colors.textDim,
                )
                Spacer(Modifier.height(spacing.md))
                DaButton(
                    stringResource(R.string.update_action_uninstall),
                    { onAction(UpdateAction.RequestUninstall) },
                    style = DaButtonStyle.Danger,
                )
            }
        }
    }
    }
    if (uiState.confirmingUninstall) {
        DaDialog(
            title = stringResource(R.string.update_uninstall_title),
            message = stringResource(R.string.update_uninstall_message),
            onDismiss = { onAction(UpdateAction.DismissUninstall) },
        ) {
            DaButton(stringResource(R.string.update_action_cancel), { onAction(UpdateAction.DismissUninstall) })
            DaButton(
                stringResource(R.string.update_action_uninstall),
                { onAction(UpdateAction.ConfirmUninstall) },
                style = DaButtonStyle.Danger,
            )
        }
    }
}

@Composable
private fun StatusLine(status: UpdateStatus) {
    val colors = DaTheme.colors
    val (text, color) = when (status) {
        UpdateStatus.Idle -> "" to colors.text
        UpdateStatus.Checking -> stringResource(R.string.update_checking) to colors.text
        is UpdateStatus.CheckFailed -> stringResource(R.string.update_check_failed, status.message) to colors.danger
        is UpdateStatus.UpToDate -> stringResource(R.string.update_latest) to colors.text
        is UpdateStatus.Available -> stringResource(R.string.update_available, status.info.versionName) to colors.good
        is UpdateStatus.Installing -> stringResource(R.string.update_installing) to colors.text
        is UpdateStatus.InstallTimedOut -> stringResource(R.string.update_install_timeout) to colors.warn
        UpdateStatus.Uninstalling -> stringResource(R.string.update_uninstalling) to colors.text
        is UpdateStatus.ActionFailed -> status.failure.text() to colors.danger
    }
    Text(text, style = DaTheme.typography.headline, color = color)
}

@Composable
private fun Changelog(release: UpdateInfo?, modifier: Modifier = Modifier) {
    if (release == null || release.changelog.isBlank()) return
    Column(modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.update_whats_new), style = DaTheme.typography.label, color = DaTheme.colors.textDim)
        Spacer(Modifier.height(DaTheme.spacing.xs))
        Text(release.changelog, style = DaTheme.typography.body, color = DaTheme.colors.text)
    }
}

@Composable
private fun DeviceCard(installed: InstalledVersions, display: DisplayInfo?) {
    DaCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.update_device_title), style = DaTheme.typography.headline, color = DaTheme.colors.text)
        Spacer(Modifier.height(DaTheme.spacing.sm))
        val helper = if (installed.helperInstalled) {
            stringResource(R.string.update_helper_installed, installed.helperVersionCode)
        } else {
            stringResource(R.string.update_helper_missing)
        }
        Text(helper, style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim)
        if (display != null) {
            Spacer(Modifier.height(DaTheme.spacing.xs))
            Text(
                stringResource(
                    R.string.update_device_display,
                    display.widthPx, display.heightPx, display.densityDpi, display.densityLabel,
                    display.widthDp, display.heightDp,
                ),
                style = DaTheme.typography.bodyDim,
                color = DaTheme.colors.textDim,
            )
        }
    }
}

/** Physical screen size of the head unit; shown so the real EX2 resolution can be read off the car. */
data class DisplayInfo(val widthPx: Int, val heightPx: Int, val densityDpi: Int, val density: Float) {
    val widthDp: Int get() = (widthPx / density).toInt()
    val heightDp: Int get() = (heightPx / density).toInt()
    val densityLabel: String get() = "%.2f".format(density)
}

@Composable
private fun rememberDisplayInfo(): DisplayInfo? {
    val context = LocalContext.current
    return remember(context) { readDisplayInfo(context) }
}

@Suppress("DEPRECATION")
private fun readDisplayInfo(context: Context): DisplayInfo? = runCatching {
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val dm = DisplayMetrics()
    if (Build.VERSION.SDK_INT >= 30) {
        val b = wm.maximumWindowMetrics.bounds
        dm.setTo(context.resources.displayMetrics)
        DisplayInfo(b.width(), b.height(), dm.densityDpi, dm.density)
    } else {
        wm.defaultDisplay.getRealMetrics(dm)
        DisplayInfo(dm.widthPixels, dm.heightPixels, dm.densityDpi, dm.density)
    }
}.getOrNull()

@Preview(widthDp = 1100, heightDp = 640)
@Composable
private fun UpdateScreenAvailablePreview() {
    val info = UpdateInfo(
        versionCode = 29_960_000, versionName = "1.8.0-29960000",
        apkUrl = "https://example.com/a.apk", changelog = "Rewritten in Jetpack Compose.",
        helperVersionCode = 29_911_176, helperUrl = "https://example.com/h.apk",
    )
    com.geely.drivemem.core.designsystem.theme.DaTheme(Appearance.Dark) {
        DaBackground {
            UpdateScreen(
                uiState = UpdateUiState(
                    installed = InstalledVersions(29_948_574, "1.7.5-29948574", 29_911_176),
                    status = UpdateStatus.Available(info),
                    release = info,
                ),
                onAction = {},
                display = DisplayInfo(1920, 1080, 160, 1f),
            )
        }
    }
}
