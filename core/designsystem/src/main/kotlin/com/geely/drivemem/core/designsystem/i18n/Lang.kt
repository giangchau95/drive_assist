package com.geely.drivemem.core.designsystem.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.geely.drivemem.core.model.AppLanguage

/** Language of the UI, provided once at the app root. */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.Default }

/** True when the UI is in Vietnamese; for plain (non-composable) text helpers that take a flag. */
val isVi: Boolean
    @Composable @ReadOnlyComposable get() = LocalAppLanguage.current == AppLanguage.Vietnamese

/** Picks the text for the current UI language. Strings live next to the code that shows them. */
@Composable
@ReadOnlyComposable
fun tr(en: String, vi: String): String = if (LocalAppLanguage.current == AppLanguage.Vietnamese) vi else en

/** Same as [tr] for code that already knows the language (formatters, view models). */
fun AppLanguage.pick(en: String, vi: String): String = if (this == AppLanguage.Vietnamese) vi else en
