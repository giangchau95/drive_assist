package com.geely.drivemem.core.engine

import android.content.SharedPreferences
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.di.MainPrefs
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Heartbeats of the background service ("beat_tele"/"restart_tele" in the drivemem prefs), so
 * the watchdog can restart a service that stopped ticking, at most every 30 min. Port of util/Beat.
 */
@Singleton
class Beat @Inject constructor(
    @MainPrefs private val prefs: SharedPreferences,
    private val clock: EngineClock,
) {
    fun mark(name: String) {
        prefs.edit().putLong("beat_$name", clock.wallMs()).apply()
    }

    fun clear(name: String) {
        prefs.edit().remove("beat_$name").apply()
    }

    /** True when a beat exists and is older than [maxAgeMs]. A beat in the future is reset. */
    fun isStale(name: String, maxAgeMs: Long): Boolean {
        val beat = prefs.getLong("beat_$name", 0L)
        if (beat == 0L) return false
        val now = clock.wallMs()
        if (beat > now) {
            prefs.edit().putLong("beat_$name", now).apply()
            return false
        }
        return now - beat > maxAgeMs
    }

    /** True (and records the restart) if the last restart was at least 30 min ago. */
    fun mayRestart(name: String): Boolean {
        val last = prefs.getLong("restart_$name", 0L)
        val now = clock.wallMs()
        if (last > now) {
            prefs.edit().putLong("restart_$name", now).apply()
            return false
        }
        if (now - last < MIN_RESTART_GAP_MS) return false
        prefs.edit().putLong("restart_$name", now).apply()
        return true
    }

    companion object {
        const val TELE = "tele"
        private const val MIN_RESTART_GAP_MS = 30L * 60 * 1000
    }
}
