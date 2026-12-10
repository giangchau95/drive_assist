package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import com.geely.drivemem.core.designsystem.theme.DaTheme

/** Full-screen vertical gradient (Style.screenBg). */
@Composable
fun DaBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DaTheme.colors.bgTop, DaTheme.colors.bgBottom))),
        content = content,
    )
}
