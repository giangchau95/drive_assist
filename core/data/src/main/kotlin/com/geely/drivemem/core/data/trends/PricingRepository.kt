package com.geely.drivemem.core.data.trends

import android.content.Context
import android.util.Log
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.prefs.PrefsFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Charging prices in pricing_prefs and automatic AC costing (AutoCost in the smali build). */
@Singleton
class PricingRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val carDb: CarDb,
    private val charge: ChargeSession,
) {
    private val prefs = context.getSharedPreferences(PrefsFiles.PRICING, Context.MODE_PRIVATE)

    fun acPrice(): Long = prefs.getLong(K_AC, DEFAULT_AC_PRICE)
    fun setAcPrice(vnd: Long) = prefs.edit().putLong(K_AC, maxOf(0L, vnd)).apply()
    fun lastDcPrice(): Long = prefs.getLong(K_DC_LAST, 0L)
    fun setLastDcPrice(vnd: Long) = prefs.edit().putLong(K_DC_LAST, maxOf(0L, vnd)).apply()

    /**
     * Costs finished AC sessions at kWh × AC price. Without [force] only sessions with no cost yet;
     * with it every AC session (hand-typed AC costs are overwritten, DC is never touched).
     * Returns the number of sessions updated. Blocking.
     */
    fun runAutoCost(force: Boolean): Int {
        val price = acPrice()
        if (price <= 0) return 0
        return try {
            val db = carDb.db()
            val activeRow = if (charge.isSessionActive) charge.live.value?.rowId ?: -1L else -1L
            val where = "kwh > 0 AND end_ms > 0 AND dismissed = 0 AND max_charge_v IS NOT NULL AND max_charge_v < 250" +
                if (force) "" else " AND (cost IS NULL OR cost = 0)"
            val updates = db.rawQuery("SELECT id, kwh FROM charge_session WHERE $where", null).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        if (id != activeRow) add(id to Math.round(c.getDouble(1) * price))
                    }
                }
            }
            if (updates.isEmpty()) return 0
            db.beginTransaction()
            try {
                for ((id, cost) in updates) {
                    db.execSQL("UPDATE charge_session SET cost = ? WHERE id = ?", arrayOf<Any>(cost.toDouble(), id))
                    db.execSQL(CarDb.RESUM_DAY_CHARGES_SQL, arrayOf<Any>(id))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updates.size
        } catch (t: Throwable) {
            Log.w("DriveAssist", "autocost: $t")
            0
        }
    }

    companion object {
        const val DEFAULT_AC_PRICE = 5500L
        private const val K_AC = "ac_price"
        private const val K_DC_LAST = "dc_last_price"
    }
}
