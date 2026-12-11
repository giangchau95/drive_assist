package com.geely.drivemem.core.model

/** UI language, stored in prefs "drivemem" key "language". English stays the default. */
enum class AppLanguage(val key: String, val short: String) {
    English("en", "EN"), Vietnamese("vi", "VI");

    fun next(): AppLanguage = if (this == English) Vietnamese else English

    companion object {
        val Default = English

        /**
         * Language the UI shows now. Set by the app root whenever it changes, for texts made
         * outside composition (view models, UI state getters); composables use tr().
         */
        @Volatile
        @JvmStatic
        var current: AppLanguage = Default

        fun fromKey(key: String?): AppLanguage = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** Text in the current UI language, for code outside composition. */
fun tx(en: String, vi: String): String = if (AppLanguage.current == AppLanguage.Vietnamese) vi else en
