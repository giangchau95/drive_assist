package com.geely.drivemem.core.engine.demo

import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.car.RawProperty
import java.util.concurrent.ConcurrentHashMap

/**
 * Simulated car for preview builds: the same property ids the real head unit answers, so the
 * real engine, repositories and screens run unchanged. Values change from the Demo panel and,
 * while driving or charging, from [step].
 */
class DemoCarPropertySource : CarPropertySource {
    private val values = ConcurrentHashMap<Int, Any>()

    /** Per-area values (tyres: one area per wheel), keyed by [areaKey]. Read before [values]. */
    private val areaValues = ConcurrentHashMap<Long, Any>()
    private val listeners = ConcurrentHashMap<Int, CarPropertySource.PropertyListener>()

    init {
        values[PropIds.BATTERY_SOC] = 72f
        values[PropIds.ODOMETER] = 12_345f
        values[PropIds.RANGE] = 288f
        values[PropIds.PERF_VEHICLE_SPEED] = 0f
        values[PropIds.GEAR] = PropIds.GEAR_PARK
        values[PropIds.HVAC_POWER_ON] = true
        values[PropIds.TRIP_KM] = 0f
        values[PropIds.CHARGE_WORK_CURRENT] = 0f
        values[PropIds.CHARGE_WORK_VOLTAGE] = 0f
        values[PropIds.PLUG_CONNECTED] = 0
        values[PropIds.PARK_MODE] = 0
        values[PropIds.AC_AMBIENT_TEMP] = 141 // (141 - 80) / 2 = 30.5 °C
        // A few extra ids so the HAL Inspector has something to list.
        EXTRA.forEach { (id, v) -> values[id] = v }
        // Tyres: 2.5 bar and about 28 °C each, the front left a little softer.
        TIRE_AREAS.forEachIndexed { i, area ->
            areaValues[areaKey(PropIds.TIRE_PRESSURE, area)] = floatArrayOf(240f, 250f, 250f, 248f)[i]
            areaValues[areaKey(PropIds.TIRE_TEMPERATURE, area)] = floatArrayOf(28f, 29f, 27f, 27f)[i]
        }
        // Body: everything closed and locked, parking brake on, lights off.
        DOOR_AREAS.forEach { areaValues[areaKey(PropIds.DOOR_POS, it)] = 0 }
        LOCK_AREAS.forEach { areaValues[areaKey(PropIds.DOOR_OPEN_VENDOR, it)] = 0 }
        values[PropIds.BATTERY_12V_VOLTAGE] = 12.66f
        WINDOW_AREAS.forEach { areaValues[areaKey(PropIds.WINDOW_POS, it)] = 0 }
        LOCK_AREAS.forEach { areaValues[areaKey(PropIds.DOOR_LOCK, it)] = true }
        values[PropIds.PARKING_BRAKE_ON] = true
        values[PropIds.HEADLIGHTS_STATE] = 0
        values[PropIds.EV_INSTANT_CHARGE_RATE] = -300_000f // 0.3 kW standby
    }

    private fun areaKey(prop: Int, area: Int): Long = (prop.toLong() shl 32) or (area.toLong() and 0xffffffffL)

    private fun value(prop: Int, area: Int): Any? = areaValues[areaKey(prop, area)] ?: values[prop]

    @Volatile override var isReady: Boolean = false
        private set

    override fun connect(): Boolean {
        isReady = true
        return true
    }

    override fun readInt(prop: Int, area: Int): Int? = value(prop, area).let { v -> (v as? Number)?.toInt() ?: (v as? Boolean)?.let { if (it) 1 else 0 } }
    override fun readFloat(prop: Int, area: Int): Float? = (value(prop, area) as? Number)?.toFloat()
    override fun readBoolean(prop: Int, area: Int): Boolean? = value(prop, area).let { v -> v as? Boolean ?: (v as? Number)?.let { it.toInt() != 0 } }

    override fun listAll(): List<RawProperty> = (
        values.entries.map { (id, v) -> RawProperty(id, 0, v.javaClass.simpleName, v) } +
            areaValues.entries.map { (k, v) -> RawProperty((k shr 32).toInt(), k.toInt(), v.javaClass.simpleName, v) }
        ).sortedWith(compareBy({ it.id }, { it.areaId }))

    override fun watch(prop: Int, listener: CarPropertySource.PropertyListener): Boolean {
        listeners[prop] = listener
        return true
    }

    // --- Controls (Demo panel and the history seeder) -------------------------------------------

    val soc: Float get() = readFloat(PropIds.BATTERY_SOC, 0) ?: 0f
    val speed: Float get() = readFloat(PropIds.PERF_VEHICLE_SPEED, 0) ?: 0f
    val gear: Int get() = readInt(PropIds.GEAR, 0) ?: PropIds.GEAR_PARK
    val plugged: Boolean get() = (readInt(PropIds.PLUG_CONNECTED, 0) ?: 0) != 0
    val acOn: Boolean get() = readBoolean(PropIds.HVAC_POWER_ON, 0) == true
    val odometer: Float get() = readFloat(PropIds.ODOMETER, 0) ?: 0f

    fun setGear(value: Int) {
        set(PropIds.GEAR, value)
        if (value == PropIds.GEAR_PARK || value == GEAR_N) set(PropIds.PERF_VEHICLE_SPEED, 0f)
    }

    fun setSpeed(kmh: Float) = set(PropIds.PERF_VEHICLE_SPEED, if (gear == PropIds.GEAR_PARK) 0f else kmh.coerceIn(0f, 160f))

    fun setSoc(pct: Float) {
        set(PropIds.BATTERY_SOC, pct.coerceIn(0f, 100f))
        set(PropIds.RANGE, pct.coerceIn(0f, 100f) * RANGE_PER_PCT)
    }

    fun setAc(on: Boolean) = set(PropIds.HVAC_POWER_ON, on)

    /** Plugs in with an AC (7 kW) or DC (60 kW) charger, or unplugs. Shifts to P first. */
    fun setCharging(mode: ChargeMode) {
        if (mode != ChargeMode.Off) setGear(PropIds.GEAR_PARK)
        when (mode) {
            ChargeMode.Off -> {
                set(PropIds.PLUG_CONNECTED, 0)
                set(PropIds.CHARGE_WORK_CURRENT, 0f)
                set(PropIds.CHARGE_WORK_VOLTAGE, 0f)
            }
            ChargeMode.Ac -> {
                set(PropIds.PLUG_CONNECTED, 1)
                set(PropIds.CHARGE_WORK_CURRENT, 32f)
                set(PropIds.CHARGE_WORK_VOLTAGE, 220f)
            }
            ChargeMode.Dc -> {
                set(PropIds.PLUG_CONNECTED, 1)
                set(PropIds.CHARGE_WORK_CURRENT, 150f)
                set(PropIds.CHARGE_WORK_VOLTAGE, 400f)
            }
        }
    }

    /** Charger power in kW: up to 11 kW is AC (220 V), above that DC (400 V); 0 unplugs. Shifts to P. */
    fun setChargePower(kw: Float) {
        if (kw <= 0f) return setCharging(ChargeMode.Off)
        setGear(PropIds.GEAR_PARK)
        val volts = if (kw > 11f) 400f else 220f
        set(PropIds.PLUG_CONNECTED, 1)
        set(PropIds.CHARGE_WORK_VOLTAGE, volts)
        set(PropIds.CHARGE_WORK_CURRENT, kw * 1000f / volts)
    }

    fun setOdometer(km: Float) = set(PropIds.ODOMETER, km.coerceAtLeast(0f))

    fun setRange(km: Float) = set(PropIds.RANGE, km.coerceAtLeast(0f))

    /** Outside temperature, stored the way the car reports it: raw = °C × 2 + 80. */
    fun setOutsideTempC(c: Float) = set(PropIds.AC_AMBIENT_TEMP, Math.round(c * 2 + 80))

    /** Any property id, for testing what the app does with a value (HAL Inspector lists it too). */
    fun setProperty(prop: Int, value: Any) = set(prop, value)

    /**
     * Tyre pressure in kPa for one wheel area (1 FL, 2 FR, 4 RL, 8 RR), or every wheel when
     * [area] is null. A value of 0 or less removes it, like a car without TPMS.
     */
    fun setTirePressure(area: Int?, kpa: Float) = setTire(PropIds.TIRE_PRESSURE, area, kpa)

    /** Tyre temperature in °C, same rules as [setTirePressure]. */
    fun setTireTemp(area: Int?, c: Float) = setTire(PropIds.TIRE_TEMPERATURE, area, c, allowZero = true)

    // --- Body and power (Home "Vehicle status" and "Power" cards) ---------------------------------

    /** Door (or hood / trunk) area from [DOOR_AREAS], or every side door when null. */
    fun setDoorOpen(area: Int?, open: Boolean) {
        (area?.let { listOf(it) } ?: LOCK_AREAS).forEach {
            areaValues[areaKey(PropIds.DOOR_POS, it)] = if (open) 100 else 0
            // Side doors also in the ECARX vendor id, as the EX2 reports them.
            if (it in LOCK_AREAS) areaValues[areaKey(PropIds.DOOR_OPEN_VENDOR, it)] = if (open) 1 else 0
        }
        if (open) setLocked(false)
    }

    /** Window area from [WINDOW_AREAS], or all four side windows when null; percent open. */
    fun setWindow(area: Int?, pct: Int) {
        (area?.let { listOf(it) } ?: WINDOW_AREAS.take(4)).forEach { areaValues[areaKey(PropIds.WINDOW_POS, it)] = pct.coerceIn(0, 100) }
    }

    fun setLocked(locked: Boolean) = LOCK_AREAS.forEach { areaValues[areaKey(PropIds.DOOR_LOCK, it)] = locked }

    fun setParkingBrake(on: Boolean) = set(PropIds.PARKING_BRAKE_ON, on)

    fun setHeadlights(state: Int) = set(PropIds.HEADLIGHTS_STATE, state)

    /** Removes the body values: the card then shows what a car that reports none would. */
    fun clearBody() {
        DOOR_AREAS.forEach { areaValues.remove(areaKey(PropIds.DOOR_POS, it)) }
        LOCK_AREAS.forEach { areaValues.remove(areaKey(PropIds.DOOR_OPEN_VENDOR, it)) }
        WINDOW_AREAS.forEach { areaValues.remove(areaKey(PropIds.WINDOW_POS, it)) }
        LOCK_AREAS.forEach { areaValues.remove(areaKey(PropIds.DOOR_LOCK, it)) }
    }

    /** Fixed battery power in kW (positive = using energy); null = simulated from speed. */
    @Volatile var powerOverrideKw: Float? = null

    /** Speed the live simulation eases towards (adb), so speeding up and braking take a few seconds. */
    @Volatile var targetSpeed: Float? = null

    private var lastSpeed = 0f

    /** Power the simulation reports, in kW (positive = using energy). */
    private fun simulatedPowerKw(): Float {
        powerOverrideKw?.let { return it }
        if (plugged) {
            val kw = (readFloat(PropIds.CHARGE_WORK_CURRENT, 0) ?: 0f) * (readFloat(PropIds.CHARGE_WORK_VOLTAGE, 0) ?: 0f) / 1000f
            if (kw > 0f) return -kw
        }
        val v = speed
        val dv = v - lastSpeed
        val ac = if (acOn) 1.4f else 0f
        if (v <= 0.5f) return 0.3f + ac
        val cruise = 1.0f + 0.0026f * v * v + ac
        return when {
            dv < -0.5f -> -(minOf(60f, -dv * 4f + v * 0.15f)) // braking: regen
            dv > 0.5f -> cruise + dv * 3.5f
            else -> cruise
        }
    }

    /** Removes every tyre value: the car then looks like one without TPMS. */
    fun clearTires() {
        TIRE_AREAS.forEach {
            areaValues.remove(areaKey(PropIds.TIRE_PRESSURE, it))
            areaValues.remove(areaKey(PropIds.TIRE_TEMPERATURE, it))
        }
    }

    private fun setTire(prop: Int, area: Int?, v: Float, allowZero: Boolean = false) {
        (area?.let { listOf(it) } ?: TIRE_AREAS).forEach { a ->
            if (v > 0f || allowZero) areaValues[areaKey(prop, a)] = v else areaValues.remove(areaKey(prop, a))
        }
    }

    fun tirePressure(area: Int): Float? = (areaValues[areaKey(PropIds.TIRE_PRESSURE, area)] as? Number)?.toFloat()

    val chargeMode: ChargeMode
        get() = when {
            !plugged -> ChargeMode.Off
            (readFloat(PropIds.CHARGE_WORK_VOLTAGE, 0) ?: 0f) > 300f -> ChargeMode.Dc
            else -> ChargeMode.Ac
        }

    /**
     * Moves the simulation [seconds] forward: driving adds km and uses battery (about
     * 14 kWh/100 km), charging adds battery at the charger's power. [speedUp] scales it.
     */
    fun step(seconds: Double, speedUp: Double = 1.0, chargeSpeedUp: Double = 1.0) {
        val dt = seconds * speedUp
        targetSpeed?.let { target ->
            val v0 = speed
            val next = if (target > v0) minOf(target, v0 + 8f * seconds.toFloat()) else maxOf(target, v0 - 10f * seconds.toFloat())
            setSpeed(next)
            if (next == target) targetSpeed = null
        }
        val v = speed
        if (v > 0f && gear != PropIds.GEAR_PARK) {
            val km = v * dt / 3600.0
            set(PropIds.ODOMETER, (odometer + km).toFloat())
            set(PropIds.TRIP_KM, ((readFloat(PropIds.TRIP_KM, 0) ?: 0f) + km).toFloat())
            setSoc((soc - km * KWH_PER_KM / BATTERY_KWH * 100).toFloat())
        }
        if (plugged && soc < 100f) {
            val kw = (readFloat(PropIds.CHARGE_WORK_CURRENT, 0) ?: 0f) * (readFloat(PropIds.CHARGE_WORK_VOLTAGE, 0) ?: 0f) / 1000.0
            setSoc((soc + kw * dt * chargeSpeedUp / 3600.0 / BATTERY_KWH * 100).toFloat())
            if (soc >= 100f) {
                set(PropIds.CHARGE_WORK_CURRENT, 0f)
            }
        }
    }

    /** Copies odometer, battery and charger state from another simulated car (after seeding). */
    fun continueFrom(other: DemoCarPropertySource) {
        set(PropIds.ODOMETER, other.odometer)
        setSoc(other.soc)
    }

    private var store: android.content.SharedPreferences? = null

    /** Keeps odometer and battery across app restarts (preview builds). */
    fun attachStore(prefs: android.content.SharedPreferences) {
        store = prefs
        if (prefs.contains(KEY_ODO)) {
            set(PropIds.ODOMETER, prefs.getFloat(KEY_ODO, odometer))
            setSoc(prefs.getFloat(KEY_SOC, soc))
        }
    }

    fun save() {
        store?.edit()?.putFloat(KEY_ODO, odometer)?.putFloat(KEY_SOC, soc)?.apply()
    }

    /** Real-time simulation for the live demo: one step a second; charging runs 20x faster. */
    fun startTicking() {
        if (ticking) return
        ticking = true
        Thread({
            while (true) {
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    return@Thread
                }
                step(1.0, chargeSpeedUp = 20.0)
                set(PropIds.EV_INSTANT_CHARGE_RATE, -simulatedPowerKw() * 1_000_000f)
                lastSpeed = speed
                if (++ticks % 10 == 0L) save()
            }
        }, "DA-DemoCar").apply { isDaemon = true }.start()
    }

    @Volatile private var ticking = false
    private var ticks = 0L

    private fun set(prop: Int, value: Any) {
        values[prop] = value
        listeners[prop]?.onChange(0, value)
    }

    enum class ChargeMode { Off, Ac, Dc }

    companion object {
        const val GEAR_N = 1
        const val GEAR_R = 2
        const val GEAR_D = 8
        const val BATTERY_KWH = 39.4
        const val KWH_PER_KM = 0.14
        const val RANGE_PER_PCT = 4f
        /** VehicleAreaWheel: FL, FR, RL, RR. */
        val TIRE_AREAS = listOf(0x1, 0x2, 0x4, 0x8)
        /** Side doors, hood, trunk. */
        val DOOR_AREAS = listOf(
            PropIds.AREA_DOOR_ROW1_LEFT, PropIds.AREA_DOOR_ROW1_RIGHT, PropIds.AREA_DOOR_ROW2_LEFT, PropIds.AREA_DOOR_ROW2_RIGHT,
            PropIds.AREA_DOOR_HOOD, PropIds.AREA_DOOR_REAR,
        )
        val LOCK_AREAS = DOOR_AREAS.take(4)
        /** Four side windows, then the sunroof. */
        val WINDOW_AREAS = listOf(
            PropIds.AREA_WINDOW_ROW1_LEFT, PropIds.AREA_WINDOW_ROW1_RIGHT, PropIds.AREA_WINDOW_ROW2_LEFT, PropIds.AREA_WINDOW_ROW2_RIGHT,
            PropIds.AREA_WINDOW_ROOF_TOP_1,
        )
        private const val KEY_ODO = "car_odo"
        private const val KEY_SOC = "car_soc"

        private val EXTRA = mapOf(
            291504388 to 0.42f, // PERF_STEERING_ANGLE-ish sample value
            291504905 to 39400f, // INFO_EV_BATTERY_CAPACITY (Wh)
            356517120 to 22.5f, // HVAC temperature set
            356517121 to 3, // HVAC fan speed
            557856774 to 0, // vendor flag
        )
    }
}
