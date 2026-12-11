package com.geely.drivemem.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Design tokens. Since 1.8.1 the look follows the person's GeelyOS reference shots: deep navy
 * background, slate cards with a hairline border, a Fluent-style blue for selection, and soft
 * tinted fills for "on" states. Only the visual style is borrowed; no layout or assets.
 */
@Immutable
data class DaColors(
    val isLight: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val card: Color,
    val cardHigh: Color,
    val stroke: Color,
    val text: Color,
    val textDim: Color,
    val onAccent: Color,
    val accent: Color,
    val cool: Color,
    val heat: Color,
    val good: Color,
    val warn: Color,
    val danger: Color,
    /** Regeneration in the energy balance chart. */
    val purple: Color,
    /** Tinted fill behind a selected/outlined control (accent at low strength). */
    val accentSoft: Color,
    /** Raised tile inside a card (metric squares, list rows). */
    val tile: Color,
)

val Ex2Dark = DaColors(
    isLight = false,
    bgTop = Color(0xFF151A22),
    bgBottom = Color(0xFF10141B),
    card = Color(0xFF222831),
    cardHigh = Color(0xFF2D333F),
    stroke = Color(0xFF2E3542),
    text = Color(0xFFF1F4F8),
    textDim = Color(0xFF9AA4B4),
    onAccent = Color(0xFFFFFFFF),
    accent = Color(0xFF0A7FD9),
    cool = Color(0xFF4FC3F7),
    heat = Color(0xFFF5A524),
    good = Color(0xFF6CCB5F),
    warn = Color(0xFFF59E0B),
    danger = Color(0xFFF05252),
    purple = Color(0xFFB57BFF),
    accentSoft = Color(0xFF183551),
    tile = Color(0xFF2A303B),
)

val Ex2Light = DaColors(
    isLight = true,
    bgTop = Color(0xFFEEF2F7),
    bgBottom = Color(0xFFE6EBF2),
    card = Color(0xFFFFFFFF),
    cardHigh = Color(0xFFE9EEF5),
    stroke = Color(0xFFD9E0EA),
    text = Color(0xFF111827),
    textDim = Color(0xFF5B6576),
    onAccent = Color(0xFFFFFFFF),
    accent = Color(0xFF0067C0),
    cool = Color(0xFF0284C7),
    heat = Color(0xFFE57A00),
    good = Color(0xFF2E8B3A),
    warn = Color(0xFFB45309),
    danger = Color(0xFFC81E1E),
    purple = Color(0xFF8944AB),
    accentSoft = Color(0xFFDCEBFA),
    tile = Color(0xFFF3F6FA),
)
