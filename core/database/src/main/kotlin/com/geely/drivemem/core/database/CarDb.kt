package com.geely.drivemem.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.geely.drivemem.core.model.energy.ChargeReplay
import com.geely.drivemem.core.model.energy.ChargeSample
import com.geely.drivemem.core.model.energy.DrivingConsumption
import java.io.File
import java.util.Locale

/**
 * car.db, schema version 25, byte-for-byte the same tables and migrations as the smali build
 * (car/CarDb). Installing this app over the old one opens the existing file as-is; rolling back
 * to the smali build must still open it, so never bump [VERSION] without a matching smali change.
 */
class CarDb(context: Context, name: String? = NAME) :
    SQLiteOpenHelper(context, name, null, VERSION) {

    fun db(): SQLiteDatabase = writableDatabase

    /** Id of the newest telemetry_sample row, or -1. */
    fun latestSampleId(): Long =
        db().rawQuery("SELECT id FROM telemetry_sample ORDER BY id DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) else -1L
        }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE telemetry_sample (id INTEGER PRIMARY KEY AUTOINCREMENT,ts_ms INTEGER NOT NULL," +
                "odo_km REAL,battery_pct INTEGER, battery_raw_pct REAL,speed_kmh REAL,gear INTEGER," +
                "is_charging INTEGER,charge_a REAL, charge_v REAL,park_mode INTEGER,outside_temp_c REAL," +
                "altitude_m REAL,instant_power_kw_est REAL,drive_energy_pct REAL,battery_energy_pct REAL," +
                "other_energy_pct REAL,power_spent_kw REAL,power_regen_kw REAL,energy_spent_kwh REAL," +
                "energy_regen_kwh REAL,energy_net_kwh REAL,battery_temp_c REAL,energy_measured INTEGER," +
                "energy_spent_est_kwh REAL, energy_regen_est_kwh REAL)",
        )
        db.execSQL("CREATE INDEX idx_sample_ts ON telemetry_sample(ts_ms)")
        db.execSQL("CREATE INDEX idx_sample_odo ON telemetry_sample(odo_km)")
        db.execSQL(
            "CREATE TABLE charge_session (id INTEGER PRIMARY KEY AUTOINCREMENT,start_ms INTEGER NOT NULL, " +
                "end_ms INTEGER NOT NULL,start_sample_id INTEGER, end_sample_id INTEGER,soc_start INTEGER, " +
                "soc_end INTEGER,kwh REAL, avg_power_w REAL,max_charge_v REAL,samples INTEGER," +
                "odo_start_km REAL,cost REAL,dismissed INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE park_session (id INTEGER PRIMARY KEY AUTOINCREMENT,start_ms INTEGER NOT NULL, " +
                "end_ms INTEGER,start_sample_id INTEGER, end_sample_id INTEGER)",
        )
        db.execSQL(
            "CREATE TABLE trip (id INTEGER PRIMARY KEY AUTOINCREMENT,start_ms INTEGER NOT NULL, end_ms INTEGER," +
                "start_sample_id INTEGER, end_sample_id INTEGER,ascent_m REAL, descent_m REAL,regen_kwh REAL," +
                "spent_kwh REAL,net_kwh REAL,energy_source TEXT, estimated_net_kwh REAL)",
        )
        createTripEnergySegment(db)
        db.execSQL(
            "CREATE TABLE comfort_event (id INTEGER PRIMARY KEY AUTOINCREMENT,ts_ms INTEGER NOT NULL," +
                "event TEXT NOT NULL,pointer INTEGER, out_c REAL, setpoint REAL, fan INTEGER,ac INTEGER, " +
                "recirc INTEGER, power INTEGER,detail TEXT)",
        )
        db.execSQL(
            "CREATE TABLE battery_health_reading (id INTEGER PRIMARY KEY AUTOINCREMENT,ts_ms INTEGER NOT NULL," +
                "odo_km REAL,soh_pct REAL NOT NULL,source TEXT NOT NULL)",
        )
        createValetSession(db)
        createChargeStopEvent(db)
        createDailyStat(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        val i = oldVersion
        if (i < 4) {
            for (t in listOf(
                "telemetry_sample", "charge_session", "daily_odometer", "park_session", "trip",
                "comfort_event", "battery_health_reading",
            )) {
                db.execSQL("DROP TABLE IF EXISTS $t")
            }
            onCreate(db)
            return
        }
        if (i < 5) {
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_odo (date TEXT PRIMARY KEY,first_odo_km REAL NOT NULL, last_odo_km REAL NOT NULL)")
        }
        if (i < 6) {
            db.execSQL("DROP TABLE IF EXISTS daily_odo")
            createDailyStat(db)
        }
        if (i < 7) {
            db.execSQL("ALTER TABLE daily_stat ADD COLUMN discharge_kwh REAL NOT NULL DEFAULT 0")
            db.execSQL("DELETE FROM daily_stat")
        }
        if (i < 8) {
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN power_spent_kw REAL")
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN power_regen_kw REAL")
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN energy_spent_kwh REAL")
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN energy_regen_kwh REAL")
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN energy_net_kwh REAL")
            db.execSQL("ALTER TABLE trip ADD COLUMN spent_kwh REAL")
            db.execSQL("ALTER TABLE trip ADD COLUMN net_kwh REAL")
            db.execSQL("ALTER TABLE daily_stat ADD COLUMN regen_kwh REAL NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE daily_stat ADD COLUMN net_kwh REAL NOT NULL DEFAULT 0")
            db.execSQL("DELETE FROM daily_stat")
        }
        if (i < 9) {
            db.execSQL("ALTER TABLE charge_session ADD COLUMN cost REAL")
            db.execSQL("ALTER TABLE charge_session ADD COLUMN dismissed INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE daily_stat ADD COLUMN charge_cost REAL NOT NULL DEFAULT 0")
        }
        if (i < 10) {
            db.execSQL("DELETE FROM daily_stat WHERE date IN (SELECT DISTINCT date(ts_ms/1000,'unixepoch','localtime') FROM telemetry_sample)")
        }
        if (i < 11) {
            db.execSQL("ALTER TABLE charge_session ADD COLUMN max_charge_v REAL")
            db.execSQL(
                "UPDATE charge_session SET max_charge_v = (SELECT MAX(charge_v) FROM telemetry_sample " +
                    "WHERE telemetry_sample.id BETWEEN charge_session.start_sample_id AND charge_session.end_sample_id) " +
                    "WHERE start_sample_id IS NOT NULL AND end_sample_id IS NOT NULL",
            )
        }
        if (i < 12) createValetSession(db)
        if (i < 13) rebuildValetSession(db, "valet_session_v12")
        if (i < 14) createChargeStopEvent(db)
        if (i < 15) rebuildValetSession(db, "valet_session_v14")
        if (i < 16) db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN battery_temp_c REAL")
        if (i < 17) rebuildValetSession(db, "valet_session_v16")
        if (i < 18) db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN battery_raw_pct REAL")
        if (i < 19) {
            db.execSQL("ALTER TABLE trip ADD COLUMN energy_source TEXT")
            db.execSQL("ALTER TABLE trip ADD COLUMN estimated_net_kwh REAL")
        }
        if (i < 20) createTripEnergySegment(db)
        if (i < 21) {
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN energy_measured INTEGER")
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN energy_spent_est_kwh REAL")
            db.execSQL("ALTER TABLE telemetry_sample ADD COLUMN energy_regen_est_kwh REAL")
            db.execSQL("ALTER TABLE daily_stat ADD COLUMN energy_source TEXT")
        }
        if (i < 22) repairEstimatedFlag(db)
        if (i < 23) CLEAR_BOGUS_BATTERY_TEMP_SQL.forEach(db::execSQL)
        if (i < 24) REPAIR_ZERO_ODO_SQL.forEach(db::execSQL)
        if (i < VERSION) removeFrozenFullTail(db)
    }

    companion object {
        const val NAME = "car.db"
        const val VERSION = 25

        /** Row was driving: gear known and not P, else not charging. */
        const val DRIVING_ROW_SQL =
            "(CASE WHEN gear IS NOT NULL THEN gear <> 4      ELSE (is_charging IS NULL OR is_charging = 0) END)"
        const val MEASURED_ROW_SQL = "(energy_measured = 1 OR battery_temp_c IS NOT NULL)"
        const val ESTIMATED_ROW_SQL = "(energy_measured = 0 AND battery_temp_c IS NULL)"
        const val ESTIMATED_ENERGY_ROW_SQL =
            "((energy_measured = 0 AND battery_temp_c IS NULL) AND (IFNULL(energy_spent_kwh,0) != 0 OR IFNULL(energy_regen_kwh,0) != 0))"

        const val RESUM_DAY_CHARGES_SQL =
            "UPDATE daily_stat SET  charge_kwh = (SELECT COALESCE(SUM(kwh), 0) FROM charge_session   " +
                "WHERE date(start_ms/1000,'unixepoch','localtime') = daily_stat.date), " +
                "charge_cost = (SELECT COALESCE(SUM(cost), 0) FROM charge_session   " +
                "WHERE date(start_ms/1000,'unixepoch','localtime') = daily_stat.date) " +
                "WHERE date = (SELECT date(start_ms/1000,'unixepoch','localtime') FROM charge_session WHERE id = ?)"

        internal val CLEAR_BOGUS_BATTERY_TEMP_SQL = listOf(
            "UPDATE telemetry_sample SET energy_measured = 1 WHERE battery_temp_c IS NOT NULL",
            "UPDATE telemetry_sample SET battery_temp_c = NULL WHERE battery_temp_c IS NOT NULL",
        )

        private const val DAY_ODO_SQL =
            "(SELECT odo_km FROM telemetry_sample WHERE odo_km > 0  AND date(ts_ms/1000,'unixepoch','localtime') = daily_stat.date ORDER BY id %s LIMIT 1)"

        internal val REPAIR_ZERO_ODO_SQL = listOf(
            "UPDATE telemetry_sample SET odo_km = NULL WHERE odo_km <= 0",
            "UPDATE charge_session SET odo_start_km = NULL WHERE odo_start_km <= 0",
            "UPDATE valet_session SET start_odo_km = NULL WHERE start_odo_km <= 0",
            "UPDATE valet_session SET end_odo_km = NULL WHERE end_odo_km <= 0",
            "UPDATE daily_stat SET last_odo_km = COALESCE(" + String.format(DAY_ODO_SQL, "DESC") +
                ", CASE WHEN first_odo_km > 0 THEN first_odo_km END, last_odo_km) WHERE last_odo_km <= 0",
            "UPDATE daily_stat SET first_odo_km = COALESCE(" + String.format(DAY_ODO_SQL, "ASC") +
                ", (SELECT p.last_odo_km FROM daily_stat p WHERE p.date < daily_stat.date   AND p.last_odo_km > 0 " +
                "AND p.last_odo_km <= daily_stat.last_odo_km ORDER BY p.date DESC LIMIT 1), last_odo_km) WHERE first_odo_km <= 0",
            "UPDATE daily_stat SET avg_speed_kmh = CASE WHEN driving_minutes > 0 THEN MAX(0, last_odo_km - first_odo_km) / " +
                "(driving_minutes / 60.0) ELSE 0 END WHERE avg_speed_kmh > 300",
        )

        fun isRowMeasured(energyMeasured: Int?, batteryTempC: Double?): Boolean =
            energyMeasured == 1 || batteryTempC != null

        fun isRowEstimated(energyMeasured: Int?, batteryTempC: Double?): Boolean =
            energyMeasured == 0 && batteryTempC == null

        fun file(context: Context): File = context.getDatabasePath(NAME)

        private fun createDailyStat(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_stat (date TEXT PRIMARY KEY,first_odo_km REAL NOT NULL, " +
                    "last_odo_km REAL NOT NULL,first_battery_pct INTEGER, last_battery_pct INTEGER," +
                    "min_battery_pct INTEGER, max_battery_pct INTEGER,avg_speed_kmh REAL, max_speed_kmh REAL," +
                    "min_temp_c REAL, avg_temp_c REAL, max_temp_c REAL,ascent_m REAL NOT NULL DEFAULT 0, " +
                    "descent_m REAL NOT NULL DEFAULT 0,trip_count INTEGER NOT NULL DEFAULT 0, " +
                    "driving_minutes REAL NOT NULL DEFAULT 0,charge_count INTEGER NOT NULL DEFAULT 0, " +
                    "charge_kwh REAL NOT NULL DEFAULT 0,charge_cost REAL NOT NULL DEFAULT 0," +
                    "discharge_kwh REAL NOT NULL DEFAULT 0,regen_kwh REAL NOT NULL DEFAULT 0," +
                    "net_kwh REAL NOT NULL DEFAULT 0,energy_source TEXT)",
            )
        }

        private fun createTripEnergySegment(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS trip_energy_segment (id INTEGER PRIMARY KEY AUTOINCREMENT, trip_id INTEGER," +
                    "start_ms INTEGER NOT NULL, end_ms INTEGER NOT NULL,source TEXT NOT NULL, net_kwh REAL NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_trip_energy_segment_trip ON trip_energy_segment(trip_id)")
        }

        private fun createValetSession(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS valet_session (id INTEGER PRIMARY KEY AUTOINCREMENT,start_ms INTEGER NOT NULL, " +
                    "end_ms INTEGER,start_odo_km REAL, end_odo_km REAL,start_soc INTEGER, end_soc INTEGER," +
                    "max_speed_kmh REAL, max_power_kw REAL)",
            )
        }

        private fun rebuildValetSession(db: SQLiteDatabase, tmp: String) {
            db.execSQL("ALTER TABLE valet_session RENAME TO $tmp")
            createValetSession(db)
            db.execSQL(
                "INSERT INTO valet_session (id,start_ms,end_ms,start_odo_km,end_odo_km,start_soc,end_soc,max_speed_kmh,max_power_kw) " +
                    "SELECT id,start_ms,end_ms,start_odo_km,end_odo_km,start_soc,end_soc,max_speed_kmh,max_power_kw FROM $tmp",
            )
            db.execSQL("DROP TABLE $tmp")
        }

        private fun createChargeStopEvent(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS charge_stop_event (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "session_id INTEGER NOT NULL,occurred_ms INTEGER NOT NULL, soc INTEGER, kwh REAL, " +
                    "published INTEGER NOT NULL DEFAULT 0,UNIQUE(session_id, occurred_ms))",
            )
        }

        private fun removeFrozenFullTail(db: SQLiteDatabase) {
            val sessions = db.rawQuery(
                "SELECT id, start_sample_id, end_sample_id FROM charge_session WHERE soc_end >= 100 " +
                    "AND start_sample_id >= 0 AND end_sample_id > start_sample_id",
                null,
            ).use { c -> buildList { while (c.moveToNext()) add(longArrayOf(c.getLong(0), c.getLong(1), c.getLong(2))) } }
            for ((id, from, to) in sessions.map { Triple(it[0], it[1], it[2]) }) {
                val rows = db.readChargeSamples(from, to)
                val kwh = ChargeReplay.frozenFullTailWh(rows) / 1000.0
                if (kwh >= 0.05) {
                    db.execSQL(
                        "UPDATE charge_session SET  avg_power_w = avg_power_w * MAX(0, kwh - ?) / kwh, " +
                            "cost = cost * MAX(0, kwh - ?) / kwh, kwh = MAX(0, kwh - ?) WHERE id = ? AND kwh > 0",
                        arrayOf<Any>(kwh, kwh, kwh, id),
                    )
                    db.execSQL(RESUM_DAY_CHARGES_SQL, arrayOf<Any>(id))
                    Log.i("CarDb", String.format(Locale.US, "v25: charge %d minus %.2f kWh counted after full", id, kwh))
                }
            }
        }

        private fun repairEstimatedFlag(db: SQLiteDatabase) {
            db.execSQL(
                "UPDATE telemetry_sample SET energy_measured = 1 WHERE energy_measured = 0 " +
                    "AND (energy_measured = 1 OR battery_temp_c IS NOT NULL)",
            )
            val days = db.rawQuery(
                "SELECT DISTINCT date(ts_ms/1000,'unixepoch','localtime') FROM telemetry_sample " +
                    "WHERE date(ts_ms/1000,'unixepoch','localtime') IN (SELECT date FROM daily_stat)",
                null,
            ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            if (days.isEmpty()) return
            val perDay = days.associateWith { DrivingConsumption() }
            db.forEachConsumptionRow(
                "date(ts_ms/1000,'unixepoch','localtime') IN (" + days.joinToString(",") { "?" } + ")",
                days.toTypedArray(),
                perDay,
            )
            for ((day, consumption) in perDay) {
                db.execSQL(
                    "UPDATE daily_stat SET energy_source = ? WHERE date = ?",
                    arrayOf<Any>(consumption.energySource().name, day),
                )
            }
        }
    }
}

/** telemetry_sample rows [from]..[to] with the columns charge math needs, oldest first. */
fun SQLiteDatabase.readChargeSamples(from: Long, to: Long): List<ChargeSample> =
    rawQuery(
        "SELECT ts_ms, charge_a, charge_v, battery_pct FROM telemetry_sample WHERE id BETWEEN ? AND ? ORDER BY id",
        arrayOf(from.toString(), to.toString()),
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    ChargeSample(
                        tsMs = c.getLong(0),
                        chargeA = if (c.isNull(1)) null else c.getFloat(1),
                        chargeV = if (c.isNull(2)) null else c.getFloat(2),
                        batteryPct = if (c.isNull(3)) null else c.getInt(3),
                    ),
                )
            }
        }
    }

/**
 * Feeds every telemetry_sample row matching [where] into the [DrivingConsumption] of its local day
 * (rows of days not in [perDay] are skipped). Shared by the v22 repair and the daily rollup.
 */
fun SQLiteDatabase.forEachConsumptionRow(
    where: String,
    args: Array<String>,
    perDay: Map<String, DrivingConsumption>,
) {
    rawQuery(
        "SELECT date(ts_ms/1000,'unixepoch','localtime') AS day,        ts_ms, odo_km, speed_kmh, gear, is_charging," +
            "        energy_spent_kwh, energy_regen_kwh, instant_power_kw_est, energy_measured FROM telemetry_sample " +
            "WHERE $where ORDER BY day ASC, ts_ms ASC, id ASC",
        args,
    ).use { c ->
        fun d(i: Int) = if (c.isNull(i)) Double.NaN else c.getDouble(i)
        while (c.moveToNext()) {
            val consumption = perDay[c.getString(0)] ?: continue
            consumption.add(
                tsMs = c.getLong(1),
                odoKm = d(2),
                speedKmh = d(3),
                gear = if (c.isNull(4)) null else c.getInt(4),
                isCharging = !c.isNull(5) && c.getInt(5) != 0,
                spentKwh = d(6),
                regenKwh = d(7),
                instantPowerKw = d(8),
                energyMeasured = if (c.isNull(9)) null else c.getInt(9),
            )
        }
    }
}
