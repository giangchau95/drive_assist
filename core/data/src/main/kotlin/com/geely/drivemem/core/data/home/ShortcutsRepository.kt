package com.geely.drivemem.core.data.home

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.model.home.LauncherApp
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
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(main, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != context.packageName }
            .distinctBy { it.first }
            .map { LauncherApp(it.first, it.second) }
            .sortedBy { it.label.lowercase() }
    }

    override fun setPinned(packages: List<String>) {
        prefs.edit().putString(KEY, packages.distinct().joinToString(",")).apply()
        _pinned.value = resolve(packages)
    }

    override fun launch(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    private fun stored(): List<String> = prefs.getString(KEY, "").orEmpty().split(',').filter { it.isNotBlank() }

    /** Labels for the pinned packages; uninstalled ones are kept but shown by package name. */
    private fun resolve(packages: List<String>): List<LauncherApp> {
        val pm = context.packageManager
        return packages.distinct().map { p ->
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrNull()
            LauncherApp(p, label ?: p)
        }
    }

    private companion object {
        const val FILE = "home_prefs"
        const val KEY = "pinned_apps"
    }
}
