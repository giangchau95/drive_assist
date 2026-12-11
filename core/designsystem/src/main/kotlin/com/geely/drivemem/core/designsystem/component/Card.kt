package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.geely.drivemem.core.designsystem.theme.DaTheme

/** Rounded surface with the palette's hairline stroke. */
@Composable
fun DaCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(DaTheme.spacing.lg),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = DaTheme.shapes.card
    Column(
        modifier = modifier
            .clip(shape)
            .background(DaTheme.colors.card)
            .border(DaTheme.shapes.strokeWidth, DaTheme.colors.stroke, shape)
            .padding(contentPadding),
        content = content,
    )
}
