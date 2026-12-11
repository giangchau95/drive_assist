package com.geely.drivemem.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.geely.drivemem.core.model.AppLanguage
import com.geely.drivemem.core.model.Appearance
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import javax.inject.Inject
import javax.inject.Singleton

/** Typed access to the legacy SharedPreferences. Kept as SharedPreferences (not DataStore) on purpose. */
interface UserPrefs {
    val appearance: Flow<Appearance>
    fun setAppearance(value: Appearance)

    val language: Flow<AppLanguage>
    fun setLanguage(value: AppLanguage)

    fun helperSnoozeUntilMs(): Long
    fun setHelperSnoozeUntilMs(value: Long)
}

@Singleton
internal class SharedPreferencesUserPrefs @Inject constructor(
    @ApplicationContext context: Context,
) : UserPrefs {

    private val main: SharedPreferences = context.getSharedPreferences(PrefsFiles.MAIN, Context.MODE_PRIVATE)
    private val helper: SharedPreferences = context.getSharedPreferences(PrefsFiles.HELPER, Context.MODE_PRIVATE)

    override val appearance: Flow<Appearance> = main.observe(PrefsFiles.Keys.APPEARANCE) {
        Appearance.fromKey(getString(PrefsFiles.Keys.APPEARANCE, Appearance.Default.key))
    }

    override fun setAppearance(value: Appearance) {
        main.edit().putString(PrefsFiles.Keys.APPEARANCE, value.key).apply()
    }

    override val language: Flow<AppLanguage> = main.observe(PrefsFiles.Keys.LANGUAGE) {
        AppLanguage.fromKey(getString(PrefsFiles.Keys.LANGUAGE, null))
    }

    override fun setLanguage(value: AppLanguage) {
        main.edit().putString(PrefsFiles.Keys.LANGUAGE, value.key).apply()
    }

    override fun helperSnoozeUntilMs(): Long = helper.getLong(PrefsFiles.Keys.HELPER_SNOOZE_UNTIL, 0L)

    override fun setHelperSnoozeUntilMs(value: Long) {
        helper.edit().putLong(PrefsFiles.Keys.HELPER_SNOOZE_UNTIL, value).apply()
    }
}

/** Emits read() now and again whenever [key] changes. */
private fun <T> SharedPreferences.observe(key: String, read: SharedPreferences.() -> T): Flow<T> = callbackFlow {
    trySend(read())
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, changed ->
        if (changed == key) trySend(prefs.read())
    }
    registerOnSharedPreferenceChangeListener(listener)
    awaitClose { unregisterOnSharedPreferenceChangeListener(listener) }
}.conflate()
