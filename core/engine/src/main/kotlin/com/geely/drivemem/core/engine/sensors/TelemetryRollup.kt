package com.geely.drivemem.core.engine.sensors

import android.content.ContentValues
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.CarDbWriter
import com.geely.drivemem.core.database.forEachConsumptionRow
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.di.MainPrefs
import com.geely.drivemem.core.model.energy.DrivingConsumption
import com.geely.drivemem.core.model.energy.EnergySource
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Once a day: freezes every finished day that has samples into a daily_stat row, then deletes
 * raw samples older than 90 days whose day is frozen. Port of sensors/TelemetryRollup
 * (prefs key rollup_last_day_v10 shared with the smali build).
 */
@Singleton
class TelemetryRollup @Inject constructor(
    private val db: CarDb,
    private val writer: CarDbWriter,
    @MainPrefs private val prefs: SharedPreferences,
    private val clock: EngineClock,
) {
    fun runIfDue() {
        val today = dayFormat().format(Date(clock.wallMs()))
        writer.write { runNow(today) }
    }

    internal fun runNow(today: String) {
        if (today == prefs.getString(K_LAST_DAY, "")) return
        try {
            val sqlite = db.db()
            freezeCompletedDays(sqlite, today)
            pruneOldRawRows(sqlite)
            prefs.edit().putString(K_LAST_DAY, today).apply()
            Log.i(TAG, "rollup: done for $today")
        } catch (t: Throwable) {
            Log.w(TAG, "rollup: $t")
        }
    }

    private fun freezeCompletedDays(sqlite: SQLiteDatabase, today: String) {
        val firstLast = LinkedHashMap<String, DoubleArray>()
        sqlite.rawQuery(
            "SELECT grp.day, first.odo_km, last.odo_km, first.battery_pct, last.battery_pct FROM " +
                "(SELECT date(ts_ms/1000,'unixepoch','localtime') AS day,         MIN(id) AS first_id, MAX(id) AS last_id  " +
                "FROM telemetry_sample WHERE odo_km > 0 GROUP BY day) grp " +
                "JOIN telemetry_sample first ON first.id = grp.first_id " +
                "JOIN telemetry_sample last ON last.id = grp.last_id " +
                "WHERE grp.day < ? AND grp.day NOT IN (SELECT date FROM daily_stat)",
            arrayOf(today),
        ).use { c ->
            while (c.moveToNext()) {
                firstLast[c.getString(0)] = doubleArrayOf(
                    c.getDouble(1),
                    c.getDouble(2),
                    if (c.isNull(3)) Double.NaN else c.getDouble(3),
                    if (c.isNull(4)) Double.NaN else c.getDouble(4),
                )
            }
        }
        if (firstLast.isEmpty()) return
        val days = firstLast.keys.toList()
        val from = dayBoundsMs(days.min()).first.toString()
        val to = dayBoundsMs(days.max()).second.toString()

        val maxSpeed = grouped(
            sqlite,
            "SELECT date(ts_ms/1000,'unixepoch','localtime') AS day, MAX(speed_kmh) FROM telemetry_sample " +
                "WHERE speed_kmh > 0 AND ts_ms >= ? AND ts_ms < ? GROUP BY day",
            1, from, to,
        )
        val temps = grouped(
            sqlite,
            "SELECT date(ts_ms/1000,'unixepoch','localtime') AS day, MIN(outside_temp_c), AVG(outside_temp_c), " +
                "MAX(outside_temp_c) FROM telemetry_sample WHERE outside_temp_c IS NOT NULL AND ts_ms >= ? AND ts_ms < ? GROUP BY day",
            3, from, to,
        )
        val battery = grouped(
            sqlite,
            "SELECT date(ts_ms/1000,'unixepoch','localtime') AS day, MIN(battery_pct), MAX(battery_pct) FROM telemetry_sample " +
                "WHERE battery_pct IS NOT NULL AND ts_ms >= ? AND ts_ms < ? GROUP BY day",
            2, from, to,
        )
        val trips = grouped(
            sqlite,
            "SELECT date(start_ms/1000,'unixepoch','localtime') AS day, COALESCE(SUM(ascent_m),0), COALESCE(SUM(descent_m),0), " +
                "COUNT(*), COALESCE(SUM(end_ms-start_ms),0) FROM trip WHERE end_ms IS NOT NULL AND start_ms >= ? AND start_ms < ? GROUP BY day",
            4, from, to,
        )
        val charges = grouped(
            sqlite,
            "SELECT date(start_ms/1000,'unixepoch','localtime') AS day, COUNT(*), COALESCE(SUM(kwh),0), COALESCE(SUM(cost),0) " +
                "FROM charge_session WHERE start_ms >= ? AND start_ms < ? GROUP BY day",
            3, from, to,
        )
        val consumption = days.associateWith { DrivingConsumption() }
        sqlite.forEachConsumptionRow("ts_ms >= ? AND ts_ms < ?", arrayOf(from, to), consumption)

        for (day in days) {
            val fl = firstLast.getValue(day)
            val values = ContentValues().apply {
                put("date", day)
                put("first_odo_km", fl[0])
                put("last_odo_km", fl[1])
                if (!fl[2].isNaN()) put("first_battery_pct", fl[2].toInt())
                if (!fl[3].isNaN()) put("last_battery_pct", fl[3].toInt())
                battery[day]?.let {
                    put("min_battery_pct", it[0].toInt())
                    put("max_battery_pct", it[1].toInt())
                }
                maxSpeed[day]?.let { put("max_speed_kmh", it[0]) }
                temps[day]?.let {
                    put("min_temp_c", it[0])
                    put("avg_temp_c", it[1])
                    put("max_temp_c", it[2])
                }
                val trip = trips[day]
                put("ascent_m", trip?.get(0) ?: 0.0)
                put("descent_m", trip?.get(1) ?: 0.0)
                put("trip_count", trip?.get(2)?.toInt() ?: 0)
                val drivingMinutes = trip?.let { it[3] / 60_000.0 } ?: 0.0
                put("driving_minutes", drivingMinutes)
                put("avg_speed_kmh", if (drivingMinutes > 0.0) (fl[1] - fl[0]) / (drivingMinutes / 60.0) else 0.0)
                val charge = charges[day]
                put("charge_count", charge?.get(0)?.toInt() ?: 0)
                put("charge_kwh", charge?.get(1) ?: 0.0)
                put("charge_cost", charge?.get(2) ?: 0.0)
                val energy = consumption[day]
                val spent = energy?.totalSpent ?: 0.0
                val regen = energy?.totalRegen ?: 0.0
                put("discharge_kwh", spent)
                put("regen_kwh", regen)
                put("net_kwh", spent - regen)
                put("energy_source", (energy?.energySource() ?: EnergySource.NO_DATA).name)
            }
            sqlite.insertWithOnConflict("daily_stat", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
        Log.i(TAG, "rollup: froze ${days.size} day(s) into daily_stat")
    }

    private fun pruneOldRawRows(sqlite: SQLiteDatabase) {
        val deleted = sqlite.delete(
            "telemetry_sample",
            "ts_ms < ? AND date(ts_ms/1000,'unixepoch','localtime') IN (SELECT date FROM daily_stat)",
            arrayOf((clock.wallMs() - RETAIN_MS).toString()),
        )
        if (deleted > 0) Log.i(TAG, "rollup: pruned $deleted raw row(s) older than 90d")
    }

    companion object {
        private const val TAG = "DriveMem"
        private const val K_LAST_DAY = "rollup_last_day_v10"
        private const val RETAIN_MS = 90L * 24 * 60 * 60 * 1000

        private fun dayFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        /** Local midnight of [day] and of the day after. */
        internal fun dayBoundsMs(day: String): Pair<Long, Long> {
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            try {
                cal.time = dayFormat().parse(day)!!
            } catch (_: Exception) {
            }
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            return start to cal.timeInMillis
        }

        private fun grouped(sqlite: SQLiteDatabase, sql: String, width: Int, vararg args: String): Map<String, DoubleArray> =
            sqlite.rawQuery(sql, args.takeIf { it.isNotEmpty() }?.let { arrayOf(*it) }).use { c ->
                buildMap {
                    while (c.moveToNext()) put(c.getString(0), DoubleArray(width) { c.getDouble(it + 1) })
                }
            }
    }
}
