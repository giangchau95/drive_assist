package com.geely.drivemem.core.data.ota

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.geely.drivemem.core.model.InstalledVersions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Reads installed version codes of this app and ModeHelper. */
fun interface InstalledVersionSource {
    fun read(): InstalledVersions
}

internal class PackageManagerVersionSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : InstalledVersionSource {

    override fun read(): InstalledVersions {
        val pm = context.packageManager
        val self = runCatching { pm.getPackageInfo(context.packageName, 0) }.getOrNull()
        val helper = try {
            pm.getPackageInfo(ModeHelperContract.PACKAGE, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        return InstalledVersions(
            appVersionCode = self?.longCode() ?: 0L,
            appVersionName = self?.versionName ?: "?",
            helperVersionCode = helper?.longCode() ?: -1L,
        )
    }

    private fun PackageInfo.longCode(): Long = longVersionCode
}
