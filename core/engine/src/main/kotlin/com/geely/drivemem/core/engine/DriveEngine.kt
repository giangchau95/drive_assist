package com.geely.drivemem.core.engine

import com.geely.drivemem.core.engine.car.CarActor
import com.geely.drivemem.core.engine.car.CarThread
import com.geely.drivemem.core.engine.sensors.EnergyIntegrator
import com.geely.drivemem.core.engine.sensors.TelemetryRollup
import com.geely.drivemem.core.engine.sensors.TelemetrySampler
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.engine.state.ParkSession
import com.geely.drivemem.core.engine.state.ParkingState
import com.geely.drivemem.core.engine.state.TripSession
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts the statistics engine once per process, in the order of the smali
 * DriveMemApplication.onCreate. Sessions subscribe on the car thread before the first tick,
 * so no tick is missed and session state is only ever touched from that thread.
 */
@Singleton
class DriveEngine @Inject constructor(
    private val thread: CarThread,
    private val actor: CarActor,
    private val rollup: TelemetryRollup,
    private val charge: ChargeSession,
    private val sampler: TelemetrySampler,
    private val trip: TripSession,
    private val park: ParkSession,
    private val parking: ParkingState,
    private val energy: EnergyIntegrator,
) {
    @Volatile private var started = false

    @Synchronized
    fun start() {
        if (started) return
        started = true
        energy.isCharging = { charge.isCharging }
        thread.post {
            rollup.runIfDue()
            charge.start()
            sampler.start()
            trip.start()
            park.start()
            parking.start()
            energy.start()
        }
        actor.start()
    }
}
