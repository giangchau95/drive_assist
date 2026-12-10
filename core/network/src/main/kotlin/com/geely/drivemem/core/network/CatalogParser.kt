package com.geely.drivemem.core.network

import com.geely.drivemem.core.model.apps.CatalogApp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** Parses apps/catalog.json with AppsView's org.json rules (optString / optLong defaults). */
object CatalogParser {

    fun parse(text: String): List<CatalogApp> {
        val root = Json.parseToJsonElement(text).jsonObject
        val apps = root["apps"]?.jsonArray ?: throw IllegalArgumentException("catalog.json has no apps")
        return apps.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val pkg = obj.string("package")
            if (pkg.isEmpty()) return@mapNotNull null
            val versionCode = obj.long("versionCode")
            CatalogApp(
                pkg = pkg,
                name = obj.string("name", default = pkg),
                description = obj.string("description"),
                versionName = obj.string("versionName"),
                icon = obj.string("icon"),
                versionCode = versionCode,
                size = obj.long("size"),
                hasApk = obj.string("apk").startsWith("https://") &&
                    obj.string("sha256").length == 64 &&
                    versionCode > 0,
            )
        }
    }

    private fun JsonObject.string(key: String, default: String = ""): String {
        val p = this[key] as? JsonPrimitive ?: return default
        return p.contentOrNull ?: default
    }

    private fun JsonObject.long(key: String): Long {
        val p = this[key] as? JsonPrimitive ?: return 0L
        return p.longOrNull ?: p.contentOrNull?.toDoubleOrNull()?.toLong() ?: 0L
    }
}
