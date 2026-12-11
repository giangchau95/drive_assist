package com.geely.drivemem.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Design tokens. Values are the "EX2" palette of the smali Style.THEMES (dark + light),
 * plus the theme-aware status colours added in 1.7.5.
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
)

val Ex2Dark = DaColors(
    isLight = false,
    bgTop = Color(0xFF0B0B0D),
    bgBottom = Color(0xFF000000),
    card = Color(0xFF151517),
    cardHigh = Color(0xFF222225),
    stroke = Color(0x14FFFFFF),
    text = Color(0xFFF5F7FA),
    textDim = Color(0xFF9B9BA3),
    onAccent = Color(0xFFFFFFFF),
    accent = Color(0xFF0A84FF),
    cool = Color(0xFF32D1FF),
    heat = Color(0xFFFF9F1C),
    good = Color(0xFF30D158),
    warn = Color(0xFFFF9F0A),
    danger = Color(0xFFFF453A),
    purple = Color(0xFFBF5AF2),
)

val Ex2Light = DaColors(
    isLight = true,
    bgTop = Color(0xFFF5F7FA),
    bgBottom = Color(0xFFEEF1F6),
    card = Color(0xFFFFFFFF),
    cardHigh = Color(0xFFE6EEFF),
    stroke = Color(0xFFE3E8F0),
    text = Color(0xFF10131A),
    textDim = Color(0xFF5B6475),
    onAccent = Color(0xFFFFFFFF),
    accent = Color(0xFF007AFF),
    cool = Color(0xFF0A5CFF),
    heat = Color(0xFFFF7A00),
    good = Color(0xFF248A3D),
    warn = Color(0xFFC93400),
    danger = Color(0xFFD70015),
    purple = Color(0xFF8944AB),
)
