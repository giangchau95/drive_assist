package com.geely.drivemem.core.model.vhal

/** An installed package, for the HAL Inspector "Packages" view (finding the car's own CarPlay entry). */
data class InstalledPackage(
    val packageName: String,
    val label: String,
    val system: Boolean,
    val enabled: Boolean,
    val versionName: String?,
    val activities: List<InstalledActivity>,
) {
    /** Phone projection candidates: CarPlay, Android Auto, phone link apps. */
    val projection: Boolean get() = PROJECTION.containsMatchIn(packageName) || PROJECTION.containsMatchIn(label)

    fun matches(query: String): Boolean {
        val q = query.trim()
        return q.isEmpty() || packageName.contains(q, true) || label.contains(q, true) ||
            activities.any { it.name.contains(q, true) || it.label?.contains(q, true) == true }
    }

    private companion object {
        val PROJECTION = Regex("(?i)carplay|car play|airplay|iap|apple|projection|android ?auto|gearhead|link|mirror|cplay")
    }
}

/**
 * One activity of a package. [exported] decides whether Drive Assist (not platform-signed) can open it.
 * [mainCategories] is null when the activity has no ACTION_MAIN filter, else that filter's categories.
 */
data class InstalledActivity(
    val name: String,
    val label: String?,
    val exported: Boolean,
    val enabled: Boolean,
    val permission: String?,
    val mainCategories: List<String>?,
) {
    val shortName: String get() = name.substringAfterLast('.')
}
