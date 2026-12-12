package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.vhal.PackageInspectorRepository
import com.geely.drivemem.core.model.vhal.InstalledActivity
import com.geely.drivemem.core.model.vhal.InstalledPackage

class TestPackageInspectorRepository(
    var packages: List<InstalledPackage> = listOf(
        InstalledPackage(
            "com.ecarx.carplay", "Apple CarPlay", system = true, enabled = true, versionName = "2.1",
            activities = listOf(
                InstalledActivity("com.ecarx.carplay.ui.CarPlayActivity", "Apple CarPlay", exported = true, enabled = true, permission = null, mainCategories = listOf("com.ecarx.category.APP")),
                InstalledActivity("com.ecarx.carplay.ui.SettingsActivity", null, exported = false, enabled = true, permission = null, mainCategories = null),
            ),
        ),
        InstalledPackage(
            "com.flyme.auto.music", "Music", system = true, enabled = true, versionName = "1.0",
            activities = listOf(InstalledActivity("com.flyme.auto.music.MainActivity", null, exported = true, enabled = true, permission = null, mainCategories = listOf("android.intent.category.LAUNCHER"))),
        ),
    ),
) : PackageInspectorRepository {
    var scans = 0
    val opened = mutableListOf<String>()

    override suspend fun scan(): List<InstalledPackage> {
        scans++
        return packages
    }

    override fun open(packageName: String, activity: InstalledActivity, bounds: IntArray?): String {
        opened += "$packageName/${activity.name}" + (bounds?.let { " " + it.joinToString(",") } ?: "")
        return "Opened ${activity.shortName}"
    }

    var codeHits: List<Pair<String, String>> = listOf("com.flyme.auto.music" to "com.njda.carplay.action.SHOW")
    val searches = mutableListOf<Pair<List<String>, String>>()
    val broadcasts = mutableListOf<String>()

    override fun sendBroadcast(action: String): String {
        broadcasts += action
        return "Sent $action"
    }

    override suspend fun searchCode(packages: List<String>, pattern: Regex, limit: Int): List<Pair<String, String>> {
        searches += packages to pattern.pattern
        return codeHits.filter { it.first in packages && pattern.containsMatchIn(it.second) }
    }
}
