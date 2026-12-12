package com.geely.drivemem.core.data.vhal

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.geely.drivemem.core.model.tx
import com.geely.drivemem.core.model.vhal.InstalledActivity
import com.geely.drivemem.core.model.vhal.InstalledPackage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Lists every installed package with its activities, and opens one activity on request. Read only otherwise. */
interface PackageInspectorRepository {
    suspend fun scan(): List<InstalledPackage>

    /**
     * Starts [activity] of [packageName] with an explicit intent; returns a short result line.
     * [bounds] (left, top, right, bottom on screen) asks the system to place the window there.
     */
    fun open(packageName: String, activity: InstalledActivity, bounds: IntArray? = null): String

    /** Strings in the dex code of [packages] matching [pattern], up to [limit], as package to string. */
    suspend fun searchCode(packages: List<String>, pattern: Regex, limit: Int = 400): List<Pair<String, String>>

    /** Sends a broadcast with [action] (any app listening may react); returns a short result line. */
    fun sendBroadcast(action: String): String
}

internal class DefaultPackageInspectorRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : PackageInspectorRepository {

    override suspend fun scan(): List<InstalledPackage> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        // One package at a time: asking for every package's activities at once can exceed the binder limit.
        val names = runCatching { pm.getInstalledPackages(DISABLED).map { it.packageName } }.getOrDefault(emptyList())
        names.mapNotNull { name -> runCatching { describe(pm, name) }.getOrNull() }
            .sortedWith(compareBy({ !it.projection }, { it.label.lowercase() }))
    }

    private fun describe(pm: PackageManager, name: String): InstalledPackage {
        val info = pm.getPackageInfo(name, PackageManager.GET_ACTIVITIES or DISABLED)
        val app = info.applicationInfo
        // MAIN filters of this package, with their categories (an intent without categories matches any).
        val mains = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).setPackage(name), PackageManager.GET_RESOLVED_FILTER or DISABLED)
        }.getOrDefault(emptyList()).associate { r ->
            r.activityInfo.name to r.filter?.categoriesIterator()?.asSequence()?.toList().orEmpty()
        }
        val activities = info.activities.orEmpty().map { a ->
            InstalledActivity(
                name = a.name,
                label = runCatching { a.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() && it != a.name },
                exported = a.exported,
                enabled = a.enabled,
                permission = a.permission,
                mainCategories = mains[a.name],
            )
        }.sortedWith(compareBy({ it.mainCategories == null }, { !it.exported }, { it.name }))
        return InstalledPackage(
            packageName = name,
            label = app?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: name,
            system = app != null && app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
            enabled = app?.enabled ?: true,
            versionName = info.versionName,
            activities = activities,
        )
    }

    override fun open(packageName: String, activity: InstalledActivity, bounds: IntArray?): String {
        val intent = Intent(Intent.ACTION_MAIN).setClassName(packageName, activity.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (activity.mainCategories?.contains(Intent.CATEGORY_LAUNCHER) == true) intent.addCategory(Intent.CATEGORY_LAUNCHER)
        val options = bounds?.let { b ->
            android.app.ActivityOptions.makeBasic().setLaunchBounds(android.graphics.Rect(b[0], b[1], b[2], b[3])).toBundle()
        }
        return try {
            context.startActivity(intent, options)
            val where = bounds?.let { " [${it.joinToString(",")}]" }.orEmpty()
            tx("Opened ${activity.shortName}$where", "Đã mở ${activity.shortName}$where")
        } catch (e: SecurityException) {
            tx("Blocked: ${activity.shortName} is not exported or needs a system permission", "Bị chặn: ${activity.shortName} không exported hoặc cần quyền hệ thống")
        } catch (e: ActivityNotFoundException) {
            tx("Not found: ${activity.shortName}", "Không tìm thấy: ${activity.shortName}")
        } catch (e: RuntimeException) {
            tx("Failed: ", "Lỗi: ") + (e.message ?: e.javaClass.simpleName)
        }
    }

    override suspend fun searchCode(packages: List<String>, pattern: Regex, limit: Int): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val out = LinkedHashSet<Pair<String, String>>()
        for (p in packages) {
            if (out.size >= limit) break
            val app = runCatching { pm.getApplicationInfo(p, DISABLED) }.getOrNull() ?: continue
            val dirs = listOfNotNull(app.sourceDir) + app.splitSourceDirs.orEmpty()
            for (dex in DexStrings.images(dirs)) {
                DexStrings.strings(dex).filter { it.length <= 200 && pattern.containsMatchIn(it) }.forEach { if (out.size < limit) out += p to it }
            }
        }
        out.toList()
    }

    override fun sendBroadcast(action: String): String = runCatching {
        context.sendBroadcast(Intent(action).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
        tx("Sent $action", "Đã gửi $action")
    }.getOrElse { tx("Failed: ", "Lỗi: ") + (it.message ?: it.javaClass.simpleName) }

    private companion object {
        /** PackageManager.MATCH_DISABLED_COMPONENTS (API 24). */
        const val DISABLED = 0x00000200
    }
}
