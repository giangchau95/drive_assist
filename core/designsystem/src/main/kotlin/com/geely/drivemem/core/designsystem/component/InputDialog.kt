package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.designsystem.theme.DaTheme

/** Card-styled dialog with one number field. [onConfirm] gets the digits typed (may be empty). */
@Composable
fun DaNumberInputDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    width: Dp = 560.dp,
    message: String? = null,
    confirmText: String = "OK",
    dismissText: String = com.geely.drivemem.core.designsystem.i18n.tr("Cancel", "Huỷ"),
) {
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(modifier = Modifier.width(width)) {
            Text(title, style = DaTheme.typography.title, color = DaTheme.colors.text)
            if (message != null) {
                Spacer(Modifier.height(DaTheme.spacing.xs))
                Text(message, style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim)
            }
            Spacer(Modifier.height(DaTheme.spacing.md))
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' } },
                singleLine = true,
                textStyle = DaTheme.typography.headline.copy(color = DaTheme.colors.text),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DaTheme.colors.accent,
                    unfocusedBorderColor = DaTheme.colors.stroke,
                    cursorColor = DaTheme.colors.accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(DaTheme.spacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DaTheme.spacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DaButton(dismissText, onDismiss)
                DaButton(confirmText, { onConfirm(text) }, style = DaButtonStyle.Primary)
            }
        }
    }
}
