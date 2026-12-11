package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.geely.drivemem.core.designsystem.theme.DaTheme

/** Stand-in for a tab that has not been ported yet. */
@Composable
fun DaComingSoon(title: String, message: String, modifier: Modifier = Modifier) {
    DaCard(modifier = modifier) {
        Text(title, style = DaTheme.typography.title, color = DaTheme.colors.text)
        Spacer(Modifier.height(DaTheme.spacing.sm))
        Text(message, style = DaTheme.typography.body, color = DaTheme.colors.textDim)
    }
}
