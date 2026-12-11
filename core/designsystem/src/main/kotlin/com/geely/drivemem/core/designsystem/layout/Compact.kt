package com.geely.drivemem.core.designsystem.layout

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height

/**
 * True when the app runs in a narrow window (split screen 5:5, 6:4, 7:3, or the small side of
 * it). Screens then stack their side-by-side blocks vertically and scroll, instead of fitting
 * everything into one landscape screen. Provided once at the app root.
 */
val LocalCompact = staticCompositionLocalOf { false }

/** Window aspect (width / height) under which the app switches to the vertical layout. */
const val COMPACT_ASPECT = 1.45f

/**
 * Blocks side by side on a wide screen (each sized by its weight), stacked full width in a
 * narrow window ([LocalCompact]). Each slot gets the modifier to put on its root.
 */
@androidx.compose.runtime.Composable
fun DaAdaptiveRow(
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    gap: androidx.compose.ui.unit.Dp = com.geely.drivemem.core.designsystem.component.DaBlockGap,
    weights: List<Float>,
    equalHeight: Boolean = false,
    slot: @androidx.compose.runtime.Composable (index: Int, modifier: androidx.compose.ui.Modifier) -> Unit,
) {
    if (LocalCompact.current) {
        androidx.compose.foundation.layout.Column(
            modifier,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap),
        ) {
            weights.indices.forEach { i -> slot(i, androidx.compose.ui.Modifier.fillMaxWidth()) }
        }
    } else {
        androidx.compose.foundation.layout.Row(
            if (equalHeight) modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max) else modifier,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap),
        ) {
            weights.forEachIndexed { i, w ->
                val m = androidx.compose.ui.Modifier.weight(w)
                slot(i, if (equalHeight) m.fillMaxHeight() else m)
            }
        }
    }
}
