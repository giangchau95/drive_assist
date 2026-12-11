package com.geely.drivemem.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.geely.drivemem.core.designsystem.R

/** Onest in the 4 weights the smali build bundles. */
val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold),
    Font(R.font.onest_bold, FontWeight.Bold),
)

/**
 * Type scale for a 14.6" landscape head unit read at arm's length. Sizes follow the smali
 * dialogs (title 30, status 24, body 22, notes 21) so the first screens feel the same.
 */
@Immutable
data class DaTypography(
    val display: TextStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 48.sp),
    val title: TextStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp),
    val headline: TextStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    val body: TextStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 30.sp),
    val bodyDim: TextStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Normal, fontSize = 21.sp, lineHeight = 29.sp),
    val label: TextStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    val caption: TextStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp),
)
