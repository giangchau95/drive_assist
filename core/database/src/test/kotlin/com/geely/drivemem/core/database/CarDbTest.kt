package com.geely.drivemem.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class CarDbTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @After
    fun tearDown() {
        context.deleteDatabase(CarDb.NAME)
    }

    private fun SQLiteDatabase.columns(table: String): List<String> =
        rawQuery("PRAGMA table_info($table)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }

    @Test
    fun `fresh database has the v25 schema`() {
        val db = CarDb(context).db()
        assertEquals(25, db.version)
        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null)
            .use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        assertTrue(
            tables.containsAll(
                listOf(
                    "telemetry_sample", "charge_session", "park_session", "trip", "trip_energy_segment",
                    "comfort_event", "battery_health_reading", "valet_session", "charge_stop_event", "daily_stat",
                ),
            ),
        )
        assertEquals(26, db.columns("telemetry_sample").size)
        assertEquals(14, db.columns("charge_session").size)
        assertEquals(23, db.columns("daily_stat").size)
    }

    @Test
    fun `a v25 file written by the smali app opens untouched`() {
        CarDb(context).db().execSQL(
            "INSERT INTO charge_session (start_ms, end_ms, soc_start, soc_end, kwh, cost) VALUES (1, 2, 20, 80, 24.0, 90000)",
        )
        val reopened = CarDb(context).db()
        reopened.rawQuery("SELECT kwh, cost FROM charge_session", null).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(24.0, c.getDouble(0), 1e-9)
            assertEquals(90_000.0, c.getDouble(1), 1e-9)
        }
    }

    @Test
    fun `upgrade from v24 removes energy counted after full`() {
        val file = context.getDatabasePath(CarDb.NAME).apply { parentFile?.mkdirs() }
        // Build a v24 file: same tables (v25 changed no schema), version 24.
        SQLiteDatabase.openOrCreateDatabase(file, null).use { raw ->
            CarDb(context, name = null).onCreate(raw)
            raw.version = 24
            // 20 samples 1 min apart at 10 A × 400 V, the last 15 already at 100 %.
            for (i in 0 until 20) {
                raw.execSQL(
                    "INSERT INTO telemetry_sample (ts_ms, charge_a, charge_v, battery_pct) VALUES (?, 10, 400, ?)",
                    arrayOf<Any>(1_000_000L + i * 60_000L, if (i < 5) 95 else 100),
                )
            }
            raw.execSQL(
                "INSERT INTO charge_session (start_ms, end_ms, start_sample_id, end_sample_id, soc_start, soc_end, kwh, avg_power_w, cost) " +
                    "VALUES (0, 1140000, 1, 20, 95, 100, 1.2667, 4000, 3800)",
            )
        }
        val db = CarDb(context).db()
        assertEquals(25, db.version)
        db.rawQuery("SELECT kwh, cost FROM charge_session", null).use { c ->
            assertTrue(c.moveToFirst())
            // Full since sample 5 (t=5 min); counted until t=15 min, the last 4 minutes dropped.
            assertEquals(1.2667 - 4 * 4.0 / 60, c.getDouble(0), 0.01)
            assertTrue(c.getDouble(1) < 3800)
        }
    }

    @Test
    fun `latest sample id`() {
        val carDb = CarDb(context, name = null)
        assertEquals(-1L, carDb.latestSampleId())
        carDb.db().execSQL("INSERT INTO telemetry_sample (ts_ms) VALUES (1)")
        carDb.db().execSQL("INSERT INTO telemetry_sample (ts_ms) VALUES (2)")
        assertEquals(2L, carDb.latestSampleId())
    }
}
