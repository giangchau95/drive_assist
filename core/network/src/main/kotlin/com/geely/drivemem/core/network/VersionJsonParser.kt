package com.geely.drivemem.core.network

import com.geely.drivemem.core.model.UpdateInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Parses update/version.json with the same rules as the smali build (org.json getInt/optString/optInt):
 * versionCode is required, every other field falls back to the old defaults, unknown fields are ignored.
 */
object VersionJsonParser {

    fun parse(text: String): UpdateInfo {
        val obj = Json.parseToJsonElement(text).jsonObject
        val versionCode = obj.int("versionCode")
            ?: throw IllegalArgumentException("version.json has no versionCode")
        return UpdateInfo(
            versionCode = versionCode,
            versionName = obj.string("versionName") ?: "build $versionCode",
            apkUrl = obj.string("apkUrl") ?: OtaEndpoints.DEFAULT_APK_URL,
            changelog = obj.string("changelog") ?: "",
            helperVersionCode = obj.int("helperVersionCode") ?: 0,
            helperUrl = obj.string("helperUrl") ?: OtaEndpoints.DEFAULT_HELPER_URL,
        )
    }

    private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

    /** org.json coerces "123" and 123.0 to an int; do the same. */
    private fun JsonObject.int(key: String): Int? {
        val p = primitive(key) ?: return null
        return p.intOrNull ?: p.contentOrNull?.toDoubleOrNull()?.toInt()
    }

    private fun JsonObject.string(key: String): String? {
        val p = primitive(key) ?: return null
        return if (p.contentOrNull == null) null else p.content
    }
}
