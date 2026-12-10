package com.geely.drivemem.core.testing

import android.graphics.Bitmap
import com.geely.drivemem.core.data.apps.AppsRepository
import com.geely.drivemem.core.model.apps.CatalogApp
import com.geely.drivemem.core.model.apps.InstalledApp
import com.geely.drivemem.core.model.apps.StoreBlock
import com.geely.drivemem.core.model.apps.StoreStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

class TestAppsRepository(
    var apps: List<CatalogApp> = listOf(testApp("com.example.music"), testApp("com.example.maps")),
) : AppsRepository {
    var catalogError: Throwable? = null
    val installedApps = mutableMapOf<String, InstalledApp>()
    var block: StoreBlock? = null
    val sent = mutableListOf<String>()
    val opened = mutableListOf<String>()
    var canOpen = true
    var catalogCalls = 0
    private val status = MutableSharedFlow<Pair<String, StoreStatus>>(extraBufferCapacity = 16)

    fun emitStatus(pkg: String, status: StoreStatus) {
        this.status.tryEmit(pkg to status)
    }

    override suspend fun catalog(): Result<List<CatalogApp>> {
        catalogCalls++
        return catalogError?.let { Result.failure(it) } ?: Result.success(apps)
    }

    override fun installed(pkg: String): InstalledApp? = installedApps[pkg]
    override fun storeStatus(): Flow<Pair<String, StoreStatus>> = status
    override fun install(pkg: String): StoreBlock? = send("install:$pkg")
    override fun uninstall(pkg: String): StoreBlock? = send("uninstall:$pkg")

    private fun send(request: String): StoreBlock? {
        if (block == null) sent += request
        return block
    }
    override fun storeBlock(): StoreBlock? = block

    override fun open(pkg: String): Boolean {
        opened += pkg
        return canOpen
    }

    override suspend fun icon(app: CatalogApp): Bitmap? = null
}

fun testApp(pkg: String, versionCode: Long = 20, hasApk: Boolean = true) = CatalogApp(
    pkg = pkg,
    name = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
    description = "Test app $pkg",
    versionName = "2.0",
    icon = "",
    versionCode = versionCode,
    size = 25L * 1_048_576,
    hasApk = hasApk,
)
