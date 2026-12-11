package com.geely.drivemem.core.network

/** Where the car looks for releases. Same URLs as the smali OtaUpdater; do not change before cut-over. */
object OtaEndpoints {
    const val REPO_RAW = "https://raw.githubusercontent.com/giangchau95/drive_assist/main/update/"
    const val VERSION_URL = REPO_RAW + "version.json"
    const val DEFAULT_APK_URL = REPO_RAW + "drive_assist.apk"
    const val CATALOG_URL = "https://raw.githubusercontent.com/giangchau95/drive_assist/main/apps/catalog.json"
    val DEFAULT_HELPER_URL = REPO_RAW.replace("/update/", "/install/") + "modehelper_lite.apk"
}
