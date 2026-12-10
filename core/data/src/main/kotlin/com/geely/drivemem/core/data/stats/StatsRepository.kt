package com.geely.drivemem.core.data.stats

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.car.number
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.engine.state.TripSession
import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.energy.DrivingConsumption
import com.geely.drivemem.core.model.energy.EnergySource
import com.geely.drivemem.core.model.stats.DayEnergyBalance
import com.geely.drivemem.core.model.stats.DayItem
import com.geely.drivemem.core.model.stats.DayOverview
import com.geely.drivemem.core.model.stats.DaySession
import com.geely.drivemem.core.model.stats.Granularity
import com.geely.drivemem.core.model.stats.HourlySpeed
import com.geely.drivemem.core.model.stats.PeriodOverview
import com.geely.drivemem.core.model.stats.SpeedBucket
import com.geely.drivemem.core.model.stats.StatsDetail
import java.util.Calendar
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Day / week / month statistics from car.db plus the engine's open trip and charge.
 * Port of the smali sensors/DailyStatsProvider. Blocking: call from a background dispatcher.
 * Finished days are frozen in daily_stat; today is always computed live.
 */
@Singleton
class StatsRepository @Inject constructor(
    private val carDb: CarDb,
    private val actor: CarActor,
    private val trip: TripSession,
    private val charge: ChargeSession,
    private val clock: EngineClock,
    bus: EntityBus,
) {
    private val dayCache = ConcurrentHashMap<String, DayOverview>()

    init {
        // A finished charge, an edited price or a new trip can change past days.
        for (key in listOf(ChargeSession.COMPLETED, ChargeSession.COST_UPDATED, ChargeSession.DISMISSED, TripSession.COMPLETED)) {
            bus.subscribe(key) { _, _ -> dayCache.clear() }
        }
    }

    fun invalidate() = dayCache.clear()

    private val db: SQLiteDatabase get() = carDb.db()

    fun today(): String = StatsDates.format(clock.wallMs())

    // ---------------------------------------------------------------- periods

    fun recentWeeks(day: String, count: Int): List<PeriodOverview> = (count - 1 downTo 0).map { i ->
        val dates = StatsDates.weekDates(StatsDates.addDays(day, -7 * i))
        period(dates, StatsDates.weekLabel(dates))
    }

    fun recentMonths(day: String, count: Int): List<PeriodOverview> {
        val first = StatsDates.calendar(day).apply { set(Calendar.DAY_OF_MONTH, 1) }
        return (count - 1 downTo 0).map { i ->
            val cal = (first.clone() as Calendar).apply { add(Calendar.MONTH, -i) }
            val d = StatsDates.dayFormat().format(cal.time)
            period(StatsDates.monthDates(d), StatsDates.monthLabel(d))
        }
    }

    fun datesFor(granularity: Granularity, day: String): List<String> = when (granularity) {
        Granularity.DAY -> listOf(day)
        Granularity.WEEK -> StatsDates.weekDates(day)
        Granularity.MONTH -> StatsDates.monthDates(day)
    }

    fun detail(granularity: Granularity, day: String): StatsDetail {
        val dates = datesFor(granularity, day)
        val label = when (granularity) {
            Granularity.DAY -> StatsDates.displayDate(day)
            Granularity.WEEK -> StatsDates.weekLabel(dates)
            Granularity.MONTH -> StatsDates.monthLabel(day)
        }
        return StatsDetail(period(dates, label), hourlySpeed(dates), speedBuckets(dates))
    }

    private fun period(dates: List<String>, label: String): PeriodOverview {
        val days = dates.map(::dayOverview)
        return PeriodOverview(aggregate(days, label), days, label)
    }

    // ---------------------------------------------------------------- one day

    fun dayOverview(day: String): DayOverview {
        val isToday = day == today()
        if (!isToday) dayCache[day]?.let { return it }
        val overview = frozenDay(day) ?: computeDay(day, isToday)
        if (!isToday) dayCache[day] = overview
        return overview
    }

    /** A finished day from daily_stat (raw samples of old days are pruned after 90 days). */
    private fun frozenDay(day: String): DayOverview? {
        val base = db.rawQuery(
            "SELECT first_odo_km, last_odo_km, first_battery_pct, last_battery_pct,        min_battery_pct, max_battery_pct, " +
                "avg_speed_kmh, avg_temp_c,        ascent_m, descent_m, driving_minutes, charge_count, charge_kwh,        " +
                "discharge_kwh, regen_kwh, net_kwh, charge_cost, energy_source FROM daily_stat WHERE date = ?",
            arrayOf(day),
        ).use { c ->
            if (!c.moveToFirst()) return null
            val km = maxOf(0.0, c.getDouble(1) - c.getDouble(0))
            val spent = c.getDouble(13)
            val regen = if (c.isNull(14)) 0.0 else c.getDouble(14)
            DayOverview(
                date = day,
                displayDate = StatsDates.displayDate(day),
                distanceKm = km,
                dischargeKwh = spent,
                regenKwh = regen,
                netKwh = if (c.isNull(15)) spent - regen else c.getDouble(15),
                efficiencyKwh100km = DrivingConsumption.efficiencyKwh100km(km, spent, regen),
                ascentM = c.getDouble(8),
                descentM = c.getDouble(9),
                firstBatteryPct = c.intOr(2),
                lastBatteryPct = c.intOr(3),
                minBatteryPct = c.intOr(4),
                maxBatteryPct = c.intOr(5),
                drivingMinutes = c.getDouble(10),
                avgSpeedKmh = c.getDouble(6),
                avgTempC = c.getDouble(7),
                chargeCount = c.getInt(11),
                chargeKwh = c.getDouble(12),
                chargeCost = c.getDouble(16),
                energySource = parseEnergySource(if (c.isNull(17)) null else c.getString(17)),
            )
        }
        return base.copy(sessions = daySessions(day, isToday = false), maxAltitudeM = maxAltitude(day))
    }

    private fun computeDay(day: String, isToday: Boolean): DayOverview {
        val (from, to) = StatsDates.bounds(day)
        val args = arrayOf(from.toString(), to.toString())
        if (!isToday && !hasTelemetry(args)) {
            return DayOverview(date = day, displayDate = StatsDates.displayDate(day))
        }
        var km = 0.0
        var firstOdo = -1.0
        var firstPct = -1
        var lastPct = -1
        db.rawQuery(
            "SELECT first.odo_km, last.odo_km, first.battery_pct, last.battery_pct FROM (SELECT MIN(id) as first_id, " +
                "MAX(id) as last_id FROM telemetry_sample  WHERE ts_ms >= ? AND ts_ms < ? AND odo_km > 0) grp " +
                "JOIN telemetry_sample first ON first.id = grp.first_id JOIN telemetry_sample last ON last.id = grp.last_id",
            args,
        ).use { c ->
            if (c.moveToFirst()) {
                if (!c.isNull(0)) firstOdo = c.getDouble(0)
                km = maxOf(0.0, c.getDouble(1) - c.getDouble(0))
                firstPct = c.intOr(2)
                lastPct = c.intOr(3)
            }
        }
        if (isToday) {
            actor.get(CarActor.ODOMETER).number()?.toDouble()?.let { odo ->
                if (firstOdo >= 0 && odo >= firstOdo) km = odo - firstOdo
            }
            val battery = actor.get(CarActor.BATTERY)
            (battery.value as? Int)?.takeIf { battery.isOk }?.let {
                lastPct = it
                if (firstPct < 0) firstPct = it
            }
        }
        var minPct = -1
        var maxPct = -1
        var avgTemp = 0.0
        db.rawQuery(
            "SELECT MIN(battery_pct), MAX(battery_pct), AVG(outside_temp_c) FROM telemetry_sample WHERE ts_ms >= ? AND ts_ms < ?",
            args,
        ).use { c ->
            if (c.moveToFirst()) {
                minPct = c.intOr(0)
                maxPct = c.intOr(1)
                avgTemp = if (c.isNull(2)) 0.0 else c.getDouble(2)
            }
        }
        if (isToday) {
            if (lastPct >= 0) {
                if (minPct < 0 || lastPct < minPct) minPct = lastPct
                if (maxPct < 0 || lastPct > maxPct) maxPct = lastPct
            }
            actor.get(CarActor.OUTSIDE_TEMP).number()?.toDouble()?.let { if (avgTemp == 0.0) avgTemp = it }
        }
        var ascent = 0.0
        var descent = 0.0
        var drivingMin = 0.0
        db.rawQuery(
            "SELECT COALESCE(SUM(ascent_m),0), COALESCE(SUM(descent_m),0),        COALESCE(SUM(end_ms - start_ms),0) " +
                "FROM trip WHERE start_ms >= ? AND start_ms < ? AND end_ms IS NOT NULL",
            args,
        ).use { c ->
            if (c.moveToFirst()) {
                ascent = c.getDouble(0)
                descent = c.getDouble(1)
                drivingMin = c.getDouble(2) / 60_000.0
            }
        }
        val live = if (isToday) trip.liveTrip() else null
        if (live != null) {
            ascent += live.ascentM
            descent += live.descentM
            val ms = clock.wallMs() - live.startMs
            if (ms > 0) drivingMin += ms / 60_000.0
        }
        val avgSpeed = if (drivingMin > 0) km / (drivingMin / 60.0) else 0.0
        val liveCharge = charge.live.value
        val excludeRow = liveCharge != null && liveCharge.rowId > 0 && charge.isCharging
        var chargeCount = 0
        var chargeKwh = 0.0
        var chargeCost = 0.0
        db.rawQuery(
            "SELECT COUNT(*), COALESCE(SUM(kwh),0), COALESCE(SUM(cost),0) FROM charge_session WHERE start_ms >= ? AND start_ms < ?" +
                if (excludeRow) " AND id != ?" else "",
            if (excludeRow) args + liveCharge!!.rowId.toString() else args,
        ).use { c ->
            if (c.moveToFirst()) {
                chargeCount = c.getInt(0)
                chargeKwh = c.getDouble(1)
                chargeCost = c.getDouble(2)
            }
        }
        if (isToday && charge.isCharging && liveCharge != null) {
            chargeCount++
            chargeKwh += liveCharge.kwh
        }
        val consumption = consumption("ts_ms >= ? AND ts_ms < ?", args)
        val spent = consumption.totalSpent
        val regen = consumption.totalRegen
        return DayOverview(
            date = day,
            displayDate = StatsDates.displayDate(day),
            distanceKm = km,
            dischargeKwh = spent,
            regenKwh = regen,
            netKwh = spent - regen,
            efficiencyKwh100km = DrivingConsumption.efficiencyKwh100km(km, spent, regen),
            ascentM = ascent,
            descentM = descent,
            firstBatteryPct = firstPct,
            lastBatteryPct = lastPct,
            minBatteryPct = minPct,
            maxBatteryPct = maxPct,
            drivingMinutes = drivingMin,
            avgSpeedKmh = avgSpeed,
            avgTempC = avgTemp,
            chargeCount = chargeCount,
            chargeKwh = chargeKwh,
            chargeCost = chargeCost,
            maxAltitudeM = maxAltitude(day),
            energySource = consumption.energySource(),
            sessions = daySessions(day, isToday),
        )
    }

    private fun hasTelemetry(args: Array<String>): Boolean =
        db.rawQuery("SELECT EXISTS(SELECT 1 FROM telemetry_sample WHERE ts_ms >= ? AND ts_ms < ?)", args).use { c ->
            c.moveToFirst() && c.getInt(0) != 0
        }

    private fun maxAltitude(day: String): Double {
        val (from, to) = StatsDates.bounds(day)
        return db.rawQuery(
            "SELECT MAX(altitude_m) FROM telemetry_sample WHERE ts_ms >= ? AND ts_ms < ?",
            arrayOf(from.toString(), to.toString()),
        ).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getDouble(0) else 0.0 }
    }

    // ---------------------------------------------------------------- sessions

    private fun daySessions(day: String, isToday: Boolean): List<DaySession> {
        val (from, to) = StatsDates.bounds(day)
        val list = mutableListOf<DaySession>()
        db.rawQuery(
            "SELECT t.id, t.start_ms, t.end_ms, t.ascent_m, t.descent_m, t.regen_kwh,        s1.odo_km, s2.odo_km, " +
                "s1.battery_pct, s2.battery_pct,        t.spent_kwh, t.net_kwh, t.energy_source, t.estimated_net_kwh " +
                "FROM trip t LEFT JOIN telemetry_sample s1 ON t.start_sample_id = s1.id " +
                "LEFT JOIN telemetry_sample s2 ON t.end_sample_id = s2.id WHERE t.start_ms >= ? AND t.start_ms < ? " +
                "AND NOT EXISTS (SELECT 1 FROM valet_session v WHERE t.start_ms >= v.start_ms " +
                "AND t.start_ms < COALESCE(v.end_ms, 9223372036854775807)) ORDER BY t.start_ms ASC",
            arrayOf(from.toString(), to.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val start = c.getLong(1)
                val end = if (c.isNull(2)) 0L else c.getLong(2)
                val odo1 = if (c.isNull(6)) -1.0 else c.getDouble(6)
                val odo2 = if (c.isNull(7)) -1.0 else c.getDouble(7)
                val dist = if (odo1 <= 0.0 || odo2 < odo1) 0.0 else odo2 - odo1
                val source = parseTripEnergySource(if (c.isNull(12)) null else c.getString(12))
                val estimatedNet = if (c.isNull(13)) Double.NaN else c.getDouble(13)
                var spent = 0.0
                var regen = 0.0
                var net = 0.0
                if (source == EnergySource.ESTIMATED && estimatedNet.isFinite()) {
                    net = estimatedNet
                } else if (end > start) {
                    val consumption = consumption("ts_ms BETWEEN ? AND ?", arrayOf(start.toString(), end.toString()))
                    spent = consumption.totalSpent
                    regen = consumption.totalRegen
                    net = spent - regen
                }
                // 1.7.5 passed spent = regen = 0 here for SoC-estimated trips, so they never showed an
                // efficiency; use the estimated net energy instead.
                val efficiency = when {
                    dist > 0.2 && net != 0.0 -> maxOf(0.0, net) * 100.0 / dist
                    source == EnergySource.ESTIMATED -> DrivingConsumption.efficiencyKwh100km(dist, spent, regen)
                    else -> 0.0
                }
                list += DaySession.Drive(
                    tripId = c.getLong(0), startMs = start, endMs = end, distanceKm = dist,
                    socStart = c.intOr(8), socEnd = c.intOr(9), ascentM = c.getDouble(3), descentM = c.getDouble(4),
                    regenKwh = regen, spentKwh = spent, energyKwh = net, efficiencyKwh100km = efficiency,
                    energySource = source,
                )
            }
        }
        if (isToday) activeDrive()?.let { list += it }

        val liveCharge = charge.live.value
        val excludeRow = liveCharge != null && liveCharge.rowId > 0 && charge.isCharging
        val args = arrayOf(from.toString(), to.toString()).let { if (excludeRow) it + liveCharge!!.rowId.toString() else it }
        db.rawQuery(
            "SELECT c.id, c.start_ms, c.end_ms, c.soc_start, c.soc_end, c.kwh, c.avg_power_w,        c.max_charge_v, c.cost " +
                "FROM charge_session c WHERE c.start_ms >= ? AND c.start_ms < ?" +
                (if (excludeRow) " AND c.id != ? " else "") + "ORDER BY c.start_ms ASC",
            args,
        ).use { c ->
            while (c.moveToNext()) {
                val maxV = if (c.isNull(7)) Double.NaN else c.getFloat(7).toDouble()
                list += DaySession.Charge(
                    chargeId = c.getLong(0), startMs = c.getLong(1), endMs = c.getLong(2),
                    socStart = c.getInt(3), socEnd = c.getInt(4), kwh = c.getDouble(5),
                    avgPowerKw = c.getDouble(6) / 1000.0, isDcfc = ChargeSummary.isDcfc(maxV),
                    cost = if (c.isNull(8)) null else c.getDouble(8),
                )
            }
        }
        if (isToday && charge.isCharging && liveCharge != null) {
            val ms = clock.wallMs() - liveCharge.startWallMs
            val volts = (actor.get(CarActor.TICK).let { if (it.isOk) it.value as? Map<*, *> else null })?.get("charge_v") as? Float
            list += DaySession.Charge(
                chargeId = 0, startMs = liveCharge.startWallMs, endMs = 0, socStart = liveCharge.socStart,
                socEnd = liveCharge.socEnd, kwh = liveCharge.kwh,
                avgPowerKw = if (ms > 0) liveCharge.kwh / (ms / 3_600_000.0) else 0.0,
                isDcfc = volts != null && ChargeSummary.isDcfc(volts.toDouble()), cost = null,
            )
        }
        return list.sortedBy { it.startMs }
    }

    /** The trip being driven right now, or null. */
    fun activeDrive(): DaySession.Drive? {
        val live = trip.liveTrip() ?: return null
        var startOdo = live.startOdoKm
        var startSoc = live.startSoc
        if (startOdo < 0 || startSoc < 0) {
            val byId = if (live.startSampleId > 0) {
                db.rawQuery("SELECT odo_km, battery_pct FROM telemetry_sample WHERE id = ?", arrayOf(live.startSampleId.toString()))
            } else {
                null
            }
            byId?.use { c ->
                if (c.moveToFirst()) {
                    if (startOdo < 0 && !c.isNull(0)) startOdo = c.getDouble(0)
                    if (startSoc < 0 && !c.isNull(1)) startSoc = c.getInt(1)
                }
            }
            if ((startOdo < 0 || startSoc < 0) && live.startMs > 0) {
                db.rawQuery(
                    "SELECT odo_km, battery_pct FROM telemetry_sample WHERE ts_ms >= ? ORDER BY id ASC LIMIT 1",
                    arrayOf(live.startMs.toString()),
                ).use { c ->
                    if (c.moveToFirst()) {
                        if (startOdo < 0 && !c.isNull(0)) startOdo = c.getDouble(0)
                        if (startSoc < 0 && !c.isNull(1)) startSoc = c.getInt(1)
                    }
                }
            }
        }
        var odo = actor.get(CarActor.ODOMETER).number()?.toDouble() ?: -1.0
        val battery = actor.get(CarActor.BATTERY)
        var soc = if (battery.isOk) (battery.value as? Int) ?: -1 else -1
        if (odo < 0 || soc < 0) {
            db.rawQuery("SELECT odo_km, battery_pct FROM telemetry_sample ORDER BY id DESC LIMIT 1", null).use { c ->
                if (c.moveToFirst()) {
                    if (odo < 0 && !c.isNull(0)) odo = c.getDouble(0)
                    if (soc < 0 && !c.isNull(1)) soc = c.getInt(1)
                }
            }
        }
        val dist = if (startOdo > 0 && odo >= startOdo) odo - startOdo else 0.0
        val consumption = consumption("ts_ms >= ?", arrayOf(live.startMs.toString()))
        val spent = consumption.totalSpent
        val regen = consumption.totalRegen
        return DaySession.Drive(
            tripId = 0, startMs = live.startMs, endMs = 0, distanceKm = dist, socStart = startSoc, socEnd = soc,
            ascentM = live.ascentM, descentM = live.descentM, regenKwh = regen, spentKwh = spent, energyKwh = spent - regen,
            efficiencyKwh100km = DrivingConsumption.efficiencyKwh100km(dist, spent, regen),
            energySource = consumption.energySource(),
        )
    }

    // ---------------------------------------------------------------- charts

    /** Km per hour of day by speed band, over [dates]. */
    fun hourlySpeed(dates: List<String>): HourlySpeed {
        val km = List(24) { DoubleArray(HourlySpeed.BANDS) }
        val cal = Calendar.getInstance()
        for (day in dates) {
            val (from, to) = StatsDates.bounds(day)
            db.rawQuery(
                "SELECT odo_km, speed_kmh, ts_ms FROM telemetry_sample WHERE ts_ms >= ? AND ts_ms < ? AND ${CarDb.DRIVING_ROW_SQL} ORDER BY id ASC",
                arrayOf(from.toString(), to.toString()),
            ).use { c ->
                var previous = -1.0
                while (c.moveToNext()) {
                    if (c.isNull(0) || c.isNull(1)) continue
                    val odo = c.getDouble(0)
                    val speed = c.getDouble(1)
                    if (odo <= 0.0 || speed < 0.0) continue
                    if (previous >= 0 && odo >= previous && odo - previous < 50.0) {
                        cal.timeInMillis = c.getLong(2)
                        km[cal.get(Calendar.HOUR_OF_DAY)][speedBand(speed)] += odo - previous
                    }
                    previous = odo
                }
            }
        }
        return HourlySpeed(km, km.maxOf { it.sum() })
    }

    /** kWh/100 km per speed band over [dates]. */
    fun speedBuckets(dates: List<String>): List<SpeedBucket> {
        val range = if (dates.isEmpty()) StatsDates.bounds(today()) else StatsDates.bounds(dates.first()).first to StatsDates.bounds(dates.last()).second
        val c = consumption("ts_ms >= ? AND ts_ms < ?", arrayOf(range.first.toString(), range.second.toString()))
        return List(DrivingConsumption.BANDS) { i ->
            SpeedBucket(DrivingConsumption.per100km(c.spent[i], c.regen[i], c.distance[i]), c.distance[i])
        }
    }

    /** Per day for the last [days] days: driving energy and AC / DC charged (sessions split across midnight). */
    fun energyBalance(sessions: List<ChargeSummary>, days: Int): List<DayEnergyBalance> {
        val cal = Calendar.getInstance()
        // Ends with today (1.7.5 stopped at yesterday, so a charge from today never showed).
        cal.timeInMillis = clock.wallMs() - (days - 1) * DAY_MS
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return List(days) {
            val from = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            val to = cal.timeInMillis
            var spent = 0.0
            var regen = 0.0
            var source = EnergySource.NO_DATA
            db.rawQuery(
                "SELECT COALESCE(SUM(energy_spent_kwh),0), COALESCE(SUM(energy_regen_kwh),0),        " +
                    "SUM(CASE WHEN ${CarDb.MEASURED_ROW_SQL} THEN 1 ELSE 0 END),        " +
                    "SUM(CASE WHEN ${CarDb.ESTIMATED_ENERGY_ROW_SQL} THEN 1 ELSE 0 END) FROM telemetry_sample " +
                    "WHERE ts_ms >= ? AND ts_ms < ? AND (is_charging IS NULL OR is_charging = 0)",
                arrayOf(from.toString(), to.toString()),
            ).use { c ->
                if (c.moveToFirst()) {
                    spent = c.getDouble(0)
                    regen = c.getDouble(1)
                    source = EnergySource.resolve(c.getLong(2), c.getLong(3))
                }
            }
            var ac = 0.0
            var dc = 0.0
            for (s in sessions) {
                val share = s.kwh * overlapFraction(from, to, s.startWallMs, s.endWallMs)
                if (s.isDcfc) dc += share else ac += share
            }
            DayEnergyBalance(StatsDates.format(from), spent, regen, ac, dc, source)
        }
    }

    /** Km per day for the last [count] days, today included (live odometer). */
    fun recentDays(count: Int): List<DayItem> {
        val km = TreeMap<String, Double>()
        db.rawQuery(
            "SELECT date, MAX(0, last_odo_km - first_odo_km) AS km FROM daily_stat ORDER BY date DESC LIMIT ?",
            arrayOf(count.toString()),
        ).use { c -> while (c.moveToNext()) km[c.getString(0)] = c.getDouble(1) }
        val today = today()
        db.rawQuery(
            "SELECT grp.day, MAX(0, last.odo_km - first.odo_km) AS km FROM (SELECT date(ts_ms/1000,'unixepoch','localtime') AS day," +
                "         MIN(id) AS first_id, MAX(id) AS last_id  FROM telemetry_sample WHERE odo_km > 0 AND ts_ms >= ? GROUP BY day) grp " +
                "JOIN telemetry_sample first ON first.id = grp.first_id JOIN telemetry_sample last ON last.id = grp.last_id " +
                "WHERE grp.day NOT IN (SELECT date FROM daily_stat) ORDER BY grp.day DESC LIMIT ?",
            arrayOf((StatsDates.bounds(today).first - 7 * DAY_MS).toString(), count.toString()),
        ).use { c -> while (c.moveToNext()) km[c.getString(0)] = c.getDouble(1) }
        if (!km.containsKey(today)) km[today] = 0.0
        val (from, to) = StatsDates.bounds(today)
        db.rawQuery(
            "SELECT odo_km FROM telemetry_sample WHERE ts_ms >= ? AND ts_ms < ?   AND odo_km > 0 ORDER BY id ASC LIMIT 1",
            arrayOf(from.toString(), to.toString()),
        ).use { c ->
            if (c.moveToFirst()) {
                val first = c.getDouble(0)
                actor.get(CarActor.ODOMETER).number()?.toDouble()?.let { if (it >= first) km[today] = it - first }
            }
        }
        return km.entries.toList().takeLast(count).map { (d, v) -> DayItem(d, StatsDates.shortLabel(d), v) }
    }

    /**
     * Km driven in the last [days] days (OdoStats.kmSince): first odometer of each day from daily_stat
     * and recent telemetry, plus the live odometer so today counts too.
     */
    fun kmSince(days: Int): Double {
        val readings = mutableListOf<Pair<String, Double>>()
        val lastFrozenEnd = db.rawQuery("SELECT MAX(date) FROM daily_stat", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) StatsDates.bounds(c.getString(0)).second else 0L
        }
        db.rawQuery(
            "SELECT date, first_odo_km AS odo_km FROM daily_stat UNION ALL SELECT grp.day AS date, ts.odo_km FROM " +
                "telemetry_sample ts JOIN (SELECT date(ts_ms/1000,'unixepoch','localtime') AS day, MIN(id) AS first_id       " +
                "FROM telemetry_sample WHERE odo_km > 0 AND ts_ms >= ? GROUP BY day) grp ON ts.id = grp.first_id ORDER BY date ASC",
            arrayOf(lastFrozenEnd.toString()),
        ).use { c -> while (c.moveToNext()) readings += c.getString(0) to c.getDouble(1) }
        actor.get(CarActor.ODOMETER).number()?.toDouble()?.let { odo ->
            if (readings.isEmpty() || odo > readings.last().second) readings += today() to odo
        }
        if (readings.size < 2) return 0.0
        val cutoff = clock.wallMs() - days * DAY_MS
        var base = readings.first()
        for (r in readings) {
            val dayMs = runCatching { StatsDates.dayFormat().parse(r.first)!!.time }.getOrDefault(-1L)
            if (dayMs < 0 || dayMs >= cutoff) break
            base = r
        }
        return maxOf(0.0, readings.last().second - base.second)
    }

    // ---------------------------------------------------------------- helpers

    private fun consumption(where: String, args: Array<String>): DrivingConsumption {
        val dc = DrivingConsumption()
        db.rawQuery(
            "SELECT ts_ms, odo_km, speed_kmh, gear, is_charging,        energy_spent_kwh, energy_regen_kwh, instant_power_kw_est, " +
                "energy_measured,        battery_temp_c FROM telemetry_sample WHERE $where ORDER BY ts_ms ASC, id ASC",
            args,
        ).use { c ->
            fun d(i: Int) = if (c.isNull(i)) Double.NaN else c.getDouble(i)
            while (c.moveToNext()) {
                val measured = if (c.isNull(8)) null else c.getInt(8)
                // A row with a battery temperature was measured even if the flag says otherwise.
                val flag = if (!c.isNull(9) && (measured == null || measured == 0)) 1 else measured
                dc.add(
                    c.getLong(0), d(1), d(2), if (c.isNull(3)) null else c.getInt(3),
                    !c.isNull(4) && c.getInt(4) != 0, d(5), d(6), d(7), flag,
                )
            }
        }
        return dc
    }

    companion object {
        const val DAY_MS = 86_400_000L
        private val SPEED_BAND_MAX = doubleArrayOf(40.0, 80.0, 120.0, Double.MAX_VALUE)

        fun speedBand(kmh: Double): Int = SPEED_BAND_MAX.indexOfFirst { kmh < it }.let { if (it < 0) SPEED_BAND_MAX.size - 1 else it }

        fun overlapFraction(from: Long, to: Long, start: Long, end: Long): Double {
            if (end <= start) return 0.0
            val a = maxOf(from, start)
            val b = minOf(to, end)
            return if (b <= a) 0.0 else (b - a).toDouble() / (end - start)
        }

        fun aggregate(days: List<DayOverview>, label: String): DayOverview {
            var km = 0.0
            var spent = 0.0
            var regen = 0.0
            var ascent = 0.0
            var descent = 0.0
            var minutes = 0.0
            var charges = 0
            var chargeKwh = 0.0
            var cost = 0.0
            var minPct = -1
            var maxPct = -1
            var firstPct = -1
            var lastPct = -1
            var tempSum = 0.0
            var tempDays = 0
            var maxAlt = 0.0
            for (d in days) {
                km += d.distanceKm
                spent += d.dischargeKwh
                regen += d.regenKwh
                ascent += d.ascentM
                descent += d.descentM
                minutes += d.drivingMinutes
                charges += d.chargeCount
                chargeKwh += d.chargeKwh
                cost += d.chargeCost
                if (d.minBatteryPct >= 0 && (minPct < 0 || d.minBatteryPct < minPct)) minPct = d.minBatteryPct
                if (d.maxBatteryPct >= 0 && d.maxBatteryPct > maxPct) maxPct = d.maxBatteryPct
                if (firstPct < 0 && d.firstBatteryPct >= 0) firstPct = d.firstBatteryPct
                if (d.lastBatteryPct >= 0) lastPct = d.lastBatteryPct
                if (d.avgTempC != 0.0) {
                    tempSum += d.avgTempC
                    tempDays++
                }
                if (d.maxAltitudeM > maxAlt) maxAlt = d.maxAltitudeM
            }
            return DayOverview(
                date = label, displayDate = label, distanceKm = km, dischargeKwh = spent, regenKwh = regen,
                netKwh = spent - regen, efficiencyKwh100km = DrivingConsumption.efficiencyKwh100km(km, spent, regen),
                ascentM = ascent, descentM = descent, firstBatteryPct = firstPct, lastBatteryPct = lastPct,
                minBatteryPct = minPct, maxBatteryPct = maxPct, drivingMinutes = minutes,
                avgSpeedKmh = if (minutes > 0) km / (minutes / 60.0) else 0.0,
                avgTempC = if (tempDays > 0) tempSum / tempDays else 0.0,
                chargeCount = charges, chargeKwh = chargeKwh, chargeCost = cost, maxAltitudeM = maxAlt,
                energySource = EnergySource.combine(days.map { it.energySource }),
                sessions = days.flatMap { it.sessions },
            )
        }

        private fun parseEnergySource(name: String?): EnergySource =
            EnergySource.entries.firstOrNull { it.name == name } ?: EnergySource.NO_DATA

        private fun parseTripEnergySource(name: String?): EnergySource = when (name) {
            "SOC_ESTIMATED" -> EnergySource.ESTIMATED
            "MIXED" -> EnergySource.MIXED
            else -> EnergySource.MEASURED
        }

        private fun Cursor.intOr(i: Int, fallback: Int = -1): Int = if (isNull(i)) fallback else getInt(i)
    }
}
