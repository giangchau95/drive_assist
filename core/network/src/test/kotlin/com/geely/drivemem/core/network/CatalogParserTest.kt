package com.geely.drivemem.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogParserTest {
    private val sha = "a".repeat(64)

    @Test
    fun `parses apps with AppsView defaults`() {
        val apps = CatalogParser.parse(
            """
            {"apps":[
              {"package":"com.a","name":"A","description":"d","versionName":"1.2","icon":"https://i/a.png",
               "versionCode":12,"size":"2048","apk":"https://x/a.apk","sha256":"$sha","extra":1},
              {"package":"com.b","versionCode":5,"apk":"http://x/b.apk","sha256":"$sha"},
              {"package":"com.c","versionCode":0,"apk":"https://x/c.apk","sha256":"$sha"},
              {"package":"","name":"skipped"},
              {"package":"com.d","versionCode":3,"apk":"https://x/d.apk","sha256":"short"}
            ]}
            """.trimIndent(),
        )
        assertEquals(listOf("com.a", "com.b", "com.c", "com.d"), apps.map { it.pkg })
        val a = apps[0]
        assertEquals("A", a.name)
        assertEquals(2048L, a.size)
        assertEquals(12L, a.versionCode)
        assertTrue(a.hasApk)
        assertEquals("com.b", apps[1].name)
        assertFalse(apps[1].hasApk) // not https
        assertFalse(apps[2].hasApk) // versionCode 0
        assertFalse(apps[3].hasApk) // bad sha256
    }

    @Test(expected = IllegalArgumentException::class)
    fun `no apps array is an error`() {
        CatalogParser.parse("""{"items":[]}""")
    }
}
