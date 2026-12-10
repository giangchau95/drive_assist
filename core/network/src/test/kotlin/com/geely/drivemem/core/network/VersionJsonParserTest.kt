package com.geely.drivemem.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class VersionJsonParserTest {

    @Test
    fun `parses the live version json including helper fields`() {
        val info = VersionJsonParser.parse(
            """
            {
              "versionCode": 29948574,
              "versionName": "1.7.5-29948574",
              "apkUrl": "https://raw.githubusercontent.com/giangchau95/drive_assist/main/update/drive_assist.apk",
              "helperVersionCode": 29911176,
              "helperUrl": "https://raw.githubusercontent.com/giangchau95/drive_assist/main/install/modehelper_lite.apk",
              "changelog": "UI polish."
            }
            """.trimIndent(),
        )
        assertEquals(29948574, info.versionCode)
        assertEquals("1.7.5-29948574", info.versionName)
        assertEquals(29911176, info.helperVersionCode)
        assertEquals("UI polish.", info.changelog)
        assertEquals(OtaEndpoints.DEFAULT_HELPER_URL, info.helperUrl)
    }

    @Test
    fun `missing optional fields fall back to the smali defaults`() {
        val info = VersionJsonParser.parse("""{"versionCode": 5}""")
        assertEquals("build 5", info.versionName)
        assertEquals(OtaEndpoints.DEFAULT_APK_URL, info.apkUrl)
        assertEquals("", info.changelog)
        assertEquals(0, info.helperVersionCode)
        assertEquals(
            "https://raw.githubusercontent.com/giangchau95/drive_assist/main/install/modehelper_lite.apk",
            info.helperUrl,
        )
    }

    @Test
    fun `unknown fields are ignored and numeric strings are accepted`() {
        val info = VersionJsonParser.parse("""{"versionCode": "42", "minVersionCode": 1, "extra": [1,2]}""")
        assertEquals(42, info.versionCode)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `missing versionCode is an error`() {
        VersionJsonParser.parse("""{"versionName": "x"}""")
    }
}
