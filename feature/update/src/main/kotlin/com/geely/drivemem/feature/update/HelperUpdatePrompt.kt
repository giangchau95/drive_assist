package com.geely.drivemem.feature.update

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaDialog
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.OtaActionResult

/** Port of HelperUpdateDialog. Stateless: the shell decides when to show it and handles the result. */
@Composable
fun HelperUpdatePrompt(
    error: OtaActionResult.Failed?,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onDismiss: () -> Unit,
) {
    DaDialog(
        title = stringResource(R.string.helper_title),
        message = error?.text() ?: stringResource(R.string.helper_message),
        messageColor = if (error != null) DaTheme.colors.heat else DaTheme.colors.textDim,
        onDismiss = onDismiss,
    ) {
        DaButton(stringResource(R.string.helper_later), onLater)
        DaButton(stringResource(R.string.helper_update), onUpdate, style = DaButtonStyle.Primary)
    }
}
