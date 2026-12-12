package com.geely.drivemem.core.data.home

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.model.home.LauncherApp
import com.geely.drivemem.core.model.home.ProjectionApps
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Apps pinned to the Home "Apps" card, in the order they were pinned. */
interface ShortcutsRepository {
    val pinned: StateFlow<List<LauncherApp>>

    /** Every app with a launcher entry, by label (Drive Assist itself left out). */
    suspend fun launchable(): List<LauncherApp>

    fun setPinned(packages: List<String>)

    /** Opens the app; false when it has no launch entry any more. */
    fun launch(packageName: String): Boolean
}

@Singleton
internal class PackageManagerShortcutsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : ShortcutsRepository {

    /** New file for a new feature; the smali build never had it. */
    private val prefs: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _pinned = MutableStateFlow(resolve(stored()))
    override val pinned: StateFlow<List<LauncherApp>> = _pinned.asStateFlow()

    override suspend fun launchable(): List<LauncherApp> = withContext(io) {
        val pm = context.packageManager
        // Launcher entries, plus INFO entries: some head-unit system apps (phone projection
        // among them) only declare those, and getLaunchIntentForPackage opens either.
        val found = LAUNCH_CATEGORIES.flatMap { cat ->
            runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0) }.getOrDefault(emptyList())
        }
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != context.packageName }
            .distinctBy { it.first }
            .map { (p, l) -> LauncherApp(p, l, ProjectionApps.matches(p, l)) }
        // Known projection apps with no such entry still show when they have any launch intent.
        val extra = ProjectionApps.KNOWN
            .filter { p -> found.none { it.packageName == p } && launchIntent(p) != null }
            .mapNotNull { p -> label(p)?.let { LauncherApp(p, it, projection = true) } }
        (found + extra).sortedWith(compareBy<LauncherApp>({ !it.projection }, { it.label.lowercase() }))
    }

    private fun label(p: String): String? =
        runCatching { context.packageManager.let { pm -> pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() } }.getOrNull()

    override fun setPinned(packages: List<String>) {
        // CarPlay is always pinned by the app itself, never stored.
        prefs.edit().putString(KEY, packages.distinct().filter { it != ProjectionApps.CARPLAY_PACKAGE }.joinToString(",")).apply()
        _pinned.value = resolve(packages)
    }

    override fun launch(packageName: String): Boolean {
        if (packageName == ProjectionApps.CARPLAY_PACKAGE) {
            val sent = runCatching {
                context.sendBroadcast(Intent(ProjectionApps.CARPLAY_FOREGROUND_ACTION).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
            }.isSuccess
            if (sent) return true
        }
        val intent = launchIntent(packageName) ?: return false
        // Same flags as the car's own launcher: a new task, or the running one brought back as it was.
        // The car's window manager places it in the app area above the dock, like any app.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /**
     * How to open [packageName]: the EX2 CarPlay activity by name, else the launcher entry, else any
     * MAIN activity (the car's projection apps only declare MAIN + DEFAULT).
     */
    private fun launchIntent(packageName: String): Intent? {
        val pm = context.packageManager
        if (packageName == ProjectionApps.CARPLAY_PACKAGE) {
            val cp = Intent(Intent.ACTION_MAIN).setClassName(packageName, ProjectionApps.CARPLAY_ACTIVITY)
            if (runCatching { pm.resolveActivity(cp, 0) }.getOrNull() != null) return cp
        }
        pm.getLaunchIntentForPackage(packageName)?.let { return it }
        return (LAUNCH_CATEGORIES + null).firstNotNullOfOrNull { cat ->
            val probe = Intent(Intent.ACTION_MAIN).setPackage(packageName).apply { cat?.let(::addCategory) }
            runCatching { pm.queryIntentActivities(probe, 0) }.getOrNull()?.firstOrNull { it.activityInfo.exported }?.activityInfo?.let { a ->
                Intent(Intent.ACTION_MAIN).apply { cat?.let(::addCategory) }.setClassName(a.packageName, a.name)
            }
        }
    }

    private fun stored(): List<String> = prefs.getString(KEY, "").orEmpty().split(',').filter { it.isNotBlank() }

    /** CarPlay first when the car has it, then the stored pins; uninstalled ones are kept but shown by package name. */
    private fun resolve(packages: List<String>): List<LauncherApp> {
        val pm = context.packageManager
        val label = { p: String -> runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrNull() }
        val carPlay = label(ProjectionApps.CARPLAY_PACKAGE)?.let { LauncherApp(ProjectionApps.CARPLAY_PACKAGE, it, projection = true, fixed = true) }
        return listOfNotNull(carPlay) + packages.distinct().filter { it != ProjectionApps.CARPLAY_PACKAGE }.map { p ->
            val l = label(p)
            LauncherApp(p, l ?: p, ProjectionApps.matches(p, l.orEmpty()))
        }
    }

    private companion object {
        const val FILE = "home_prefs"
        const val KEY = "pinned_apps"
        val LAUNCH_CATEGORIES = listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_INFO, Intent.CATEGORY_CAR_MODE)
    }
}
