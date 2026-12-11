package com.geely.drivemem.core.data.home

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Drive Assist as the head unit's Home screen (launcher), like the GeelyOS launcher does.
 * Off by default. Only touches Drive Assist's own components and its own default choice, so no
 * system permission is needed, and turning it off always hands Home back to the original launcher.
 */
interface HomeModeRepository {
    /** The Home entry of Drive Assist is on (Android may still need the person to pick it). */
    val enabled: StateFlow<Boolean>

    /** Drive Assist is what the Home button opens now. */
    fun isDefaultHome(): Boolean

    /** Turns the Home entry on and lets the person pick Drive Assist as Home. */
    fun enable()

    /** Turns it off, clears the default choice and opens the original launcher. */
    fun disable()

    /** Refreshes [enabled] (the person may have changed things in Android settings). */
    fun refresh()
}

@Singleton
internal class PackageManagerHomeModeRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : HomeModeRepository {

    private val pm: PackageManager get() = context.packageManager
    private val alias = ComponentName(context.packageName, HomeModeComponents.ALIAS_CLASS)
    private val _enabled = MutableStateFlow(read())
    override val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    override fun refresh() {
        _enabled.value = read()
    }

    override fun isDefaultHome(): Boolean =
        runCatching { pm.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }
            .getOrNull() == context.packageName

    override fun enable() {
        HomeModeComponents.setAliasEnabled(context, true)
        refresh()
        // A launcher already chosen with "Always" answers the Home intent itself; then the
        // person has to switch in Android's Home settings. Otherwise Android asks which one.
        val current = runCatching { pm.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo }.getOrNull()
        val chooserShows = current == null || current.packageName == "android" || current.name.contains("Resolver")
        val intent = if (chooserShows || current?.packageName == context.packageName) homeIntent() else Intent(Settings.ACTION_HOME_SETTINGS)
        start(intent) || start(Intent(Settings.ACTION_SETTINGS))
    }

    override fun disable() {
        HomeModeComponents.restoreOriginalHome(context)
        refresh()
        originalLauncher()?.let { start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(it)) }
    }

    private fun read(): Boolean = pm.getComponentEnabledSetting(alias) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** The head unit's own launcher: a system app answering Home, other than Drive Assist. */
    private fun originalLauncher(): ComponentName? {
        val all = runCatching { pm.queryIntentActivities(homeIntent(), 0) }.getOrDefault(emptyList())
            .filter { it.activityInfo.packageName != context.packageName && !it.activityInfo.name.contains("FallbackHome") }
        val pick = all.firstOrNull { (it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 } ?: all.firstOrNull()
        return pick?.activityInfo?.let { ComponentName(it.packageName, it.name) }
    }

    private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    private fun start(intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Log.w("DA-Home", "could not open $intent", it) }.isSuccess
}

/** Component switches shared with the crash guard (which runs before Hilt is usable). */
object HomeModeComponents {
    /** activity-alias in the app manifest; disabled by default. */
    const val ALIAS_CLASS = "com.geely.drivemem.ui.HomeAlias"

    fun isAliasEnabled(context: Context): Boolean = runCatching {
        context.packageManager.getComponentEnabledSetting(ComponentName(context.packageName, ALIAS_CLASS)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }.getOrDefault(false)

    fun setAliasEnabled(context: Context, on: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context.packageName, ALIAS_CLASS),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    /** Clears Drive Assist's "Always" Home choice and removes its Home entry. */
    fun restoreOriginalHome(context: Context) {
        @Suppress("DEPRECATION")
        runCatching { context.packageManager.clearPackagePreferredActivities(context.packageName) }
        runCatching { setAliasEnabled(context, false) }
    }
}
