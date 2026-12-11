package com.geely.drivemem.ui.demo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.engine.demo.DemoCarPropertySource
import com.geely.drivemem.core.engine.car.PropIds
import java.util.Locale

/**
 * Preview builds only: a fake VHAL you drive from a computer with adb, so the emulator can play
 * any car state. Registered at runtime by the Application when BuildConfig.DEMO is on; release
 * builds never register it (and R8 drops the class). Examples are in docs/preview-adb.md.
 *
 *   adb shell am broadcast -a com.geely.drivemem.DEMO_CAR --es gear D --ef speed 60
 *
 * Extras (any type: --es, --ei, --ef, --ez all work):
 *   gear P|R|N|D · speed km/h · soc % · range km · odo km · ac on|off · outside °C
 *   charge off|ac|dc · chargeKw kW · volts 12V battery (0 hides it, "auto" = simulated)
 *   tire bar|kPa (all wheels) · tireFL/tireFR/tireRL/tireRR one wheel · tireTemp °C (all)
 *   tires off (car without TPMS) | on (back to 2.5 bar)
 *   power kW (fixed battery power, negative = regen; "auto" = simulated from speed)
 *   doorFL/doorFR/doorRL/doorRR/hood/trunk open|close · doors open|close (all four)
 *   winFL/winFR/winRL/winRR/sunroof 0..100 % · windows 0..100 (all four)
 *   locked true|false · brake on|off · lights off|on|drl · body off (car without body data)
 *   prop <id> + value <number|true|false> · dump (prints every value)
 */
internal class DemoAdbControl(private val car: DemoCarPropertySource) : BroadcastReceiver() {

    fun register(context: Context) {
        context.registerReceiver(this, IntentFilter(ACTION))
        Log.i(TAG, "adb car control ready: adb shell am broadcast -a $ACTION --es gear D --ef speed 60")
    }

    override fun onReceive(context: Context, intent: Intent) {
        val x = intent.extras ?: Bundle()
        val done = mutableListOf<String>()
        val errors = mutableListOf<String>()
        fun num(key: String): Float? = x.get(key)?.toString()?.trim()?.toFloatOrNull()
            ?: x.get(key)?.let { errors += "$key=${it}?"; null }

        // Charging and gear first: both may reset the speed.
        x.get("charge")?.toString()?.lowercase(Locale.US)?.let { v ->
            when (v) {
                "off", "0", "false", "unplug" -> car.setCharging(DemoCarPropertySource.ChargeMode.Off)
                "ac" -> car.setCharging(DemoCarPropertySource.ChargeMode.Ac)
                "dc" -> car.setCharging(DemoCarPropertySource.ChargeMode.Dc)
                else -> { errors += "charge=$v?"; return@let }
            }
            done += "charge=$v"
        }
        num("chargeKw")?.let { car.setChargePower(it); done += "chargeKw=$it" }
        x.get("gear")?.toString()?.uppercase(Locale.US)?.let { v ->
            val g = when (v) {
                "P" -> PropIds.GEAR_PARK
                "R" -> DemoCarPropertySource.GEAR_R
                "N" -> DemoCarPropertySource.GEAR_N
                "D" -> DemoCarPropertySource.GEAR_D
                else -> null
            }
            if (g == null) errors += "gear=$v?" else {
                if (g != PropIds.GEAR_PARK && car.plugged) car.setCharging(DemoCarPropertySource.ChargeMode.Off)
                car.setGear(g)
                done += "gear=$v"
            }
        }
        num("speed")?.let { v ->
            if (v > 0 && car.gear == PropIds.GEAR_PARK) errors += "speed needs gear D/R first" else {
                // Eased over a few seconds so the Power card shows acceleration and regen.
                car.targetSpeed = v
                done += "speed=$v"
            }
        }
        num("soc")?.let { car.setSoc(it); done += "soc=$it" }
        num("range")?.let { car.setRange(it); done += "range=$it" }
        num("odo")?.let { car.setOdometer(it); done += "odo=$it" }
        num("outside")?.let { car.setOutsideTempC(it); done += "outside=$it" }
        x.get("ac")?.toString()?.lowercase(Locale.US)?.let { v ->
            val on = v in setOf("on", "1", "true")
            car.setAc(on)
            done += "ac=${if (on) "on" else "off"}"
        }
        x.get("volts")?.toString()?.let { v ->
            DemoMode.supplyVolts = if (v.equals("auto", true)) null else v.toDoubleOrNull()
            done += "volts=$v"
        }
        x.get("tires")?.toString()?.lowercase(Locale.US)?.let { v ->
            when (v) {
                "off", "0", "false", "none" -> car.clearTires()
                "on", "1", "true", "reset" -> { car.setTirePressure(null, 250f); car.setTireTemp(null, 28f) }
                else -> { errors += "tires=$v?"; return@let }
            }
            done += "tires=$v"
        }
        num("tire")?.let { car.setTirePressure(null, kpa(it)); done += "tire=$it" }
        TIRE_EXTRAS.forEach { (key, area) -> num(key)?.let { car.setTirePressure(area, kpa(it)); done += "$key=$it" } }
        num("tireTemp")?.let { car.setTireTemp(null, it); done += "tireTemp=$it" }
        x.get("power")?.toString()?.let { v ->
            if (v.equals("auto", true)) { car.powerOverrideKw = null; done += "power=auto" }
            else v.toFloatOrNull()?.let { car.powerOverrideKw = it; done += "power=$it" } ?: run { errors += "power=$v?" }
        }
        fun flag(key: String): Boolean? = x.get(key)?.toString()?.lowercase(Locale.US)?.let { v ->
            when (v) {
                "open", "on", "true", "1", "yes" -> true
                "close", "closed", "off", "false", "0", "no" -> false
                else -> { errors += "$key=$v?"; null }
            }
        }
        x.get("body")?.toString()?.lowercase(Locale.US)?.let { v ->
            when (v) {
                "off", "none", "0", "false" -> car.clearBody()
                else -> {
                    DemoCarPropertySource.DOOR_AREAS.forEach { car.setDoorOpen(it, false) }
                    DemoCarPropertySource.WINDOW_AREAS.forEach { car.setWindow(it, 0) }
                    car.setLocked(true)
                }
            }
            done += "body=$v"
        }
        flag("doors")?.let { car.setDoorOpen(null, it); done += "doors=$it" }
        DOOR_EXTRAS.forEach { (key, area) -> flag(key)?.let { car.setDoorOpen(area, it); done += "$key=${if (it) "open" else "close"}" } }
        num("windows")?.let { car.setWindow(null, it.toInt()); done += "windows=${it.toInt()}" }
        WINDOW_EXTRAS.forEach { (key, area) -> num(key)?.let { car.setWindow(area, it.toInt()); done += "$key=${it.toInt()}" } }
        flag("locked")?.let { car.setLocked(it); done += "locked=$it" }
        flag("brake")?.let { car.setParkingBrake(it); done += "brake=$it" }
        x.get("lights")?.toString()?.lowercase(Locale.US)?.let { v ->
            val s = when (v) { "off", "0" -> 0; "on", "1" -> 1; "drl", "2", "daytime" -> 2; else -> null }
            if (s == null) errors += "lights=$v?" else { car.setHeadlights(s); done += "lights=$v" }
        }
        x.get("prop")?.toString()?.toIntOrNull()?.let { id ->
            val raw = x.get("value")?.toString()
            val value: Any? = when {
                raw == null -> null
                raw.equals("true", true) || raw.equals("false", true) -> raw.toBoolean()
                raw.toIntOrNull() != null -> raw.toInt()
                raw.toFloatOrNull() != null -> raw.toFloat()
                else -> null
            }
            if (value == null) errors += "prop $id needs --es value <number|true|false>" else {
                car.setProperty(id, value)
                done += "prop $id=$value"
            }
        }
        car.save()

        val state = String.format(
            Locale.US,
            "gear=%s speed=%.0f→%s kW=%.1f soc=%.0f charge=%s ac=%s odo=%.1f tires=%s",
            gearName(car.gear), car.speed, car.targetSpeed?.let { String.format(Locale.US, "%.0f", it) } ?: "-",
            -(car.readFloat(PropIds.EV_INSTANT_CHARGE_RATE, 0) ?: 0f) / 1_000_000f, car.soc, car.chargeMode, if (car.acOn) "on" else "off", car.odometer,
            DemoCarPropertySource.TIRE_AREAS.joinToString("/") { a -> car.tirePressure(a)?.let { String.format(Locale.US, "%.0f", it) } ?: "-" },
        )
        val text = buildString {
            append(if (done.isEmpty() && errors.isEmpty()) "no change" else done.joinToString(" "))
            if (errors.isNotEmpty()) append(" · ERROR ").append(errors.joinToString(" "))
            append(" → ").append(state)
            if (x.containsKey("dump")) {
                append('\n')
                car.listAll().forEach { append(it.id).append(" = ").append(it.value).append('\n') }
            }
        }
        Log.i(TAG, text)
        resultData = text
        Toast.makeText(context, "adb: " + text.substringBefore('\n'), Toast.LENGTH_SHORT).show()
    }

    private fun gearName(g: Int) = when (g) {
        PropIds.GEAR_PARK -> "P"
        DemoCarPropertySource.GEAR_R -> "R"
        DemoCarPropertySource.GEAR_N -> "N"
        DemoCarPropertySource.GEAR_D -> "D"
        else -> g.toString()
    }

    /** Below 10 the value is read as bar, otherwise as kPa (what VHAL uses). */
    private fun kpa(v: Float): Float = if (v in 0.01f..10f) v * 100f else v

    companion object {
        private val TIRE_EXTRAS = listOf("tireFL" to 0x1, "tireFR" to 0x2, "tireRL" to 0x4, "tireRR" to 0x8)
        private val DOOR_EXTRAS = listOf("doorFL", "doorFR", "doorRL", "doorRR", "hood", "trunk").zip(DemoCarPropertySource.DOOR_AREAS)
        private val WINDOW_EXTRAS = listOf("winFL", "winFR", "winRL", "winRR", "sunroof").zip(DemoCarPropertySource.WINDOW_AREAS)
        const val ACTION = "com.geely.drivemem.DEMO_CAR"
        private const val TAG = "DA-DemoAdb"
    }
}
