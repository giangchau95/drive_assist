package com.geely.drivemem.core.data.trends

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.geely.drivemem.core.data.stats.StatsDates
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.prefs.PrefsFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** When the LFP battery was last charged to 100% (FullCharge in the smali build, trends_prefs). */
@Singleton
class FullChargeRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val carDb: CarDb,
    private val clock: EngineClock,
) {
    private val prefs = context.getSharedPreferences(PrefsFiles.TRENDS, Context.MODE_PRIVATE)

    /** Remembers the first run, the base for "days since" before any 100% charge is known. */
    fun touch() {
        if (!prefs.contains(K_FIRST_SEEN)) prefs.edit().putLong(K_FIRST_SEEN, clock.wallMs()).apply()
    }

    fun hasFirstSeen(): Boolean = prefs.contains(K_FIRST_SEEN)
    fun intervalDays(): Int = prefs.getInt(K_INTERVAL, 30)
    fun setIntervalDays(days: Int) = prefs.edit().putInt(K_INTERVAL, days).apply()
    fun setManualFullMs(ms: Long) = prefs.edit().putLong(K_MANUAL, ms).apply()
    fun snoozeUntil(): Long = prefs.getLong(K_SNOOZE, 0L)
    fun snooze(forMs: Long) = prefs.edit().putLong(K_SNOOZE, clock.wallMs() + forMs).apply()

    /** Latest of: the date typed by hand, a charge ending at 100%, a day reaching 100%, a recent 100% sample. Blocking. */
    fun lastFullMs(): Long {
        val now = clock.wallMs()
        var last = prefs.getLong(K_MANUAL, 0L)
        try {
            val db = carDb.db()
            last = maxOf(last, db.long("SELECT MAX(end_ms) FROM charge_session WHERE soc_end >= 100"))
            db.string("SELECT MAX(date) FROM daily_stat WHERE max_battery_pct >= 100")?.let { day ->
                runCatching { StatsDates.dayFormat().parse(day)!!.time + 12 * HOUR_MS }.onSuccess { last = maxOf(last, it) }
            }
            last = maxOf(
                last,
                db.long("SELECT MAX(ts_ms) FROM telemetry_sample WHERE ts_ms > ? AND battery_pct >= 100", (now - 3 * DAY_MS).toString()),
            )
        } catch (_: Throwable) {
        }
        return minOf(last, now)
    }

    fun status(lastFullMs: Long = lastFullMs()): FullChargeStatus {
        val base = if (lastFullMs <= 0) prefs.getLong(K_FIRST_SEEN, clock.wallMs()) else lastFullMs
        val days = maxOf(0L, (clock.wallMs() - base) / DAY_MS).toInt()
        val interval = intervalDays()
        return FullChargeStatus(lastFullMs, days, interval, days >= interval)
    }

    /** A reminder should pop up: not snoozed and the goal interval has passed. Blocking. */
    fun reminderDue(): FullChargeStatus? {
        if (clock.wallMs() < snoozeUntil()) return null
        return status().takeIf { it.isDue }
    }

    private fun SQLiteDatabase.long(sql: String, vararg args: String): Long =
        rawQuery(sql, args).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L }

    private fun SQLiteDatabase.string(sql: String): String? =
        rawQuery(sql, null).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null }

    companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 86_400_000L
        private const val K_FIRST_SEEN = "first_seen"
        private const val K_INTERVAL = "interval_days"
        private const val K_MANUAL = "manual_full_ms"
        private const val K_SNOOZE = "snooze_until"
    }
}
