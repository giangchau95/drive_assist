package com.geely.drivemem.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.model.Appearance

@Immutable
data class DaShapes(
    val cardRadius: Dp = 20.dp,
    val controlRadius: Dp = 16.dp,
    val strokeWidth: Dp = 1.dp,
) {
    val card get() = RoundedCornerShape(cardRadius)
    val control get() = RoundedCornerShape(controlRadius)
}

@Immutable
data class DaSpacing(
    val xs: Dp = 6.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 20.dp,
    val lg: Dp = 28.dp,
    val xl: Dp = 36.dp,
    /** Width of the left rail, same as the smali sidebar. */
    val railWidth: Dp = 84.dp,
    /** Minimum touch target for in-car use. */
    val touchTarget: Dp = 62.dp,
)

private val LocalDaColors = staticCompositionLocalOf { Ex2Dark }
private val LocalDaTypography = staticCompositionLocalOf { DaTypography() }
private val LocalDaShapes = staticCompositionLocalOf { DaShapes() }
private val LocalDaSpacing = staticCompositionLocalOf { DaSpacing() }

/** Accessor for the tokens, e.g. `DaTheme.colors.accent`. */
object DaTheme {
    val colors: DaColors @Composable get() = LocalDaColors.current
    val typography: DaTypography @Composable get() = LocalDaTypography.current
    val shapes: DaShapes @Composable get() = LocalDaShapes.current
    val spacing: DaSpacing @Composable get() = LocalDaSpacing.current
}

@Composable
fun Appearance.isLight(): Boolean = when (this) {
    Appearance.Light -> true
    Appearance.Dark -> false
    Appearance.Auto -> !isSystemInDarkTheme()
}

/**
 * App theme. Material 3 is only the base (ripples, dialogs, text fields); every colour,
 * font and shape the app draws comes from the Da* tokens so the look can be tuned freely.
 */
@Composable
fun DaTheme(
    appearance: Appearance = Appearance.Default,
    content: @Composable () -> Unit,
) {
    val colors = if (appearance.isLight()) Ex2Light else Ex2Dark
    val typography = DaTypography()
    val m3 = if (colors.isLight) {
        lightColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent,
            background = colors.bgTop, onBackground = colors.text,
            surface = colors.card, onSurface = colors.text, onSurfaceVariant = colors.textDim,
            error = colors.danger,
        )
    } else {
        darkColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent,
            background = colors.bgTop, onBackground = colors.text,
            surface = colors.card, onSurface = colors.text, onSurfaceVariant = colors.textDim,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(
        LocalDaColors provides colors,
        LocalDaTypography provides typography,
        LocalDaShapes provides DaShapes(),
        LocalDaSpacing provides DaSpacing(),
    ) {
        MaterialTheme(colorScheme = m3, content = content)
    }
}
