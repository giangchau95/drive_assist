package com.geely.drivemem.core.engine

import android.content.Context
import android.content.SharedPreferences
import org.robolectric.RuntimeEnvironment
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.ImmediateCarDbWriter
import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.EntityBus
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.car.Telemetry
import com.geely.drivemem.core.engine.sensors.EnergyIntegrator
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.engine.sensors.NoBatteryPowerSource
import com.geely.drivemem.core.engine.sensors.TelemetryRollup
import com.geely.drivemem.core.engine.sensors.TelemetrySampler
import com.geely.drivemem.core.engine.state.CarState
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.engine.state.ParkSession
import com.geely.drivemem.core.engine.state.ParkingState
import com.geely.drivemem.core.engine.state.TripSession

/** The whole engine wired by hand over fakes, an in-memory car.db and Robolectric prefs. */
class EngineHarness private constructor(context: Context, previous: EngineHarness?) {
    constructor() : this(RuntimeEnvironment.getApplication(), null)

    val clock: FakeClock = previous?.clock ?: FakeClock()
    val thread: FakeCarThread = FakeCarThread(clock)
    val car: FakeCarPropertySource = previous?.car?.also { it.reset() } ?: FakeCarPropertySource()
    val bus = EntityBus()
    val db: CarDb = previous?.db ?: CarDb(context, name = null)
    val writer = ImmediateCarDbWriter
    val prefs: SharedPreferences = context.getSharedPreferences("drivemem", Context.MODE_PRIVATE)
    var altitude: Double? = null
    val gps = object : GpsReader {
        override fun altitudeM(): Double? = altitude
    }
    val carState = CarState()
    val energy = EnergyIntegrator(clock, carState)
    val telemetry = Telemetry(energy, NoBatteryPowerSource)
    val actor = CarActor(car, thread, bus, clock, telemetry)
    val charge = ChargeSession(actor, bus, db, writer, prefs, clock, carState)
    val sampler = TelemetrySampler(actor, bus, db, writer, clock, gps, NoBatteryPowerSource)
    val trip = TripSession(actor, bus, db, writer, prefs, clock, carState, energy, gps)
    val park = ParkSession(db, writer, clock, carState)
    val parking = ParkingState(actor, bus, prefs, clock, carState)
    val rollup = TelemetryRollup(db, writer, prefs, clock)
    val engine = DriveEngine(thread, actor, rollup, charge, sampler, trip, park, parking, energy)

    /** Simulates a process restart: new engine objects over the same database, prefs and car. */
    fun restart(): EngineHarness = EngineHarness(RuntimeEnvironment.getApplication(), this)

    init {
        if (previous == null) initCar()
    }

    private fun initCar() {
        // A parked car at 50 %, 12 345 km, not plugged in.
        car.set(PropIds.BATTERY_SOC, 50f, area = -1)
        car.set(PropIds.ODOMETER, 12_345f, area = -1)
        car.set(PropIds.GEAR, PropIds.GEAR_PARK, area = -1)
        car.set(PropIds.PLUG_CONNECTED, 0)
        car.set(PropIds.CHARGE_WORK_CURRENT, 0f, area = -1)
        car.set(PropIds.CHARGE_WORK_VOLTAGE, 0f, area = -1)
        car.set(PropIds.AC_AMBIENT_TEMP, 140) // (140 - 80) / 2 = 30 °C
    }

    /** Starts the engine and runs it for 30 s, so the 2 s polls are in their steady rhythm. */
    fun start() {
        engine.start()
        thread.runCurrent()
        thread.advanceBy(30_000)
    }

    fun plugIn(amps: Float, volts: Float) {
        car.set(PropIds.PLUG_CONNECTED, 1)
        car.set(PropIds.CHARGE_WORK_CURRENT, amps, area = -1)
        car.set(PropIds.CHARGE_WORK_VOLTAGE, volts, area = -1)
    }

    fun unplug() {
        car.set(PropIds.PLUG_CONNECTED, 0)
        car.set(PropIds.CHARGE_WORK_CURRENT, 0f, area = -1)
        car.set(PropIds.CHARGE_WORK_VOLTAGE, 0f, area = -1)
    }

    fun shift(gear: Int) {
        car.emit(PropIds.GEAR, gear)
        thread.runCurrent()
    }

    fun count(table: String): Int =
        db.db().rawQuery("SELECT COUNT(*) FROM $table", null).use { c -> c.moveToFirst(); c.getInt(0) }

    fun close() {
        db.close()
        prefs.edit().clear().commit()
    }
}
