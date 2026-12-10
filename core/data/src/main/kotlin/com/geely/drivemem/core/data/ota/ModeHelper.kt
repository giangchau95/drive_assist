package com.geely.drivemem.core.data.ota

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Contract with com.geely.modehelper (system-signed, does the silent installs). Unchanged from smali. */
object ModeHelperContract {
    const val PACKAGE = "com.geely.modehelper"
    const val ACTION_INSTALL_APK = "com.geely.modehelper.INSTALL_APK"
    const val ACTION_UNINSTALL_ALL = "com.geely.modehelper.UNINSTALL_ALL"
    const val EXTRA_URL = "url"

    /** First ModeHelper-lite build that understands UNINSTALL_ALL. */
    const val MIN_VC_UNINSTALL_ALL = 29_877_584L
}

/** Sends broadcasts to ModeHelper. Behind an interface so the repository can be unit-tested. */
interface ModeHelperClient {
    fun requestInstall(url: String)
    fun requestUninstallAll()
}

internal class BroadcastModeHelperClient @Inject constructor(
    @ApplicationContext private val context: Context,
) : ModeHelperClient {

    override fun requestInstall(url: String) {
        send(Intent(ModeHelperContract.ACTION_INSTALL_APK).putExtra(ModeHelperContract.EXTRA_URL, url))
    }

    override fun requestUninstallAll() {
        send(Intent(ModeHelperContract.ACTION_UNINSTALL_ALL))
    }

    private fun send(intent: Intent) {
        intent.setPackage(ModeHelperContract.PACKAGE)
        // ModeHelper has no activity and is usually in the stopped state.
        intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        context.sendBroadcast(intent)
    }
}
