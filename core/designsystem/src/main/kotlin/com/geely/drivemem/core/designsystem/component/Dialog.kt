package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.designsystem.theme.DaTheme

/** Card-styled modal: title, message, buttons aligned to the end. */
@Composable
fun DaDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    width: Dp = 640.dp,
    messageColor: androidx.compose.ui.graphics.Color = DaTheme.colors.textDim,
    buttons: @Composable RowScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(modifier = Modifier.width(width)) {
            Text(title, style = DaTheme.typography.title, color = DaTheme.colors.text)
            Spacer(Modifier.height(DaTheme.spacing.sm))
            Text(message, style = DaTheme.typography.body, color = messageColor)
            Spacer(Modifier.height(DaTheme.spacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DaTheme.spacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = buttons,
            )
        }
    }
}
