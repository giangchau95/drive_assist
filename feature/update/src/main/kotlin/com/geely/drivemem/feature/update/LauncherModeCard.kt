package com.geely.drivemem.feature.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.data.home.HomeModeRepository
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class LauncherModeViewModel @Inject constructor(val repository: HomeModeRepository) : ViewModel()

/** "Use Drive Assist as the Home screen", with the way back to the original launcher. */
@Composable
fun LauncherModeRoute(modifier: Modifier = Modifier, viewModel: LauncherModeViewModel = hiltViewModel()) {
    val repo = viewModel.repository
    val enabled by repo.enabled.collectAsStateWithLifecycle()
    var isDefault by remember { mutableStateOf(repo.isDefaultHome()) }
    LifecycleResumeEffect(Unit) {
        repo.refresh()
        isDefault = repo.isDefaultHome()
        onPauseOrDispose { }
    }
    LauncherModeCard(
        enabled = enabled,
        isDefault = isDefault,
        onEnable = repo::enable,
        onDisable = {
            repo.disable()
            isDefault = repo.isDefaultHome()
        },
        modifier = modifier,
    )
}

@Composable
fun LauncherModeCard(
    enabled: Boolean,
    isDefault: Boolean,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = DaTheme.colors
    DaCard(modifier = modifier.fillMaxWidth()) {
        Text(tr("Home screen", "Màn hình chính"), style = DaTheme.typography.headline, color = c.text)
        Spacer(Modifier.height(DaTheme.spacing.xs))
        val status = when {
            enabled && isDefault -> tr(
                "Drive Assist is the Home screen. The Home button opens it.",
                "Drive Assist đang là màn hình chính. Nút Home sẽ mở Drive Assist.",
            )
            enabled -> tr(
                "Drive Assist can be the Home screen. Press Home and pick Drive Assist, then \"Always\".",
                "Drive Assist đã sẵn sàng làm màn hình chính. Bấm Home, chọn Drive Assist rồi chọn \"Luôn luôn\".",
            )
            else -> tr(
                "The car's original launcher is the Home screen.",
                "Launcher gốc của xe đang là màn hình chính.",
            )
        }
        Text(status, style = DaTheme.typography.bodyDim, color = if (enabled && isDefault) c.good else c.textDim)
        Spacer(Modifier.height(DaTheme.spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(DaTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            if (!enabled || !isDefault) {
                DaButton(tr("Use Drive Assist as Home", "Dùng Drive Assist làm Home"), onEnable, style = DaButtonStyle.Primary)
            }
            if (enabled) {
                DaButton(tr("Back to original launcher", "Trả về launcher gốc"), onDisable)
            }
        }
    }
}
