package com.geely.drivemem.core.engine

import com.geely.drivemem.core.common.ApplicationScope
import com.geely.drivemem.core.engine.state.CarState
import com.geely.drivemem.core.engine.state.ChargeSession
import com.geely.drivemem.core.model.VehicleState
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Park / charge state from the running engine (same rules the smali OTA gate used). */
@Singleton
class EngineVehicleStateRepository @Inject constructor(
    carState: CarState,
    charge: ChargeSession,
    @ApplicationScope scope: CoroutineScope,
) : VehicleStateRepository {
    override val state: StateFlow<VehicleState> =
        combine(carState.parked, charge.live) { parked, live ->
            VehicleState(parked = parked, chargeActive = live != null || charge.isCharging)
        }.stateIn(
            scope,
            SharingStarted.Eagerly,
            VehicleState(parked = carState.isParked, chargeActive = charge.isSessionActive),
        )
}
