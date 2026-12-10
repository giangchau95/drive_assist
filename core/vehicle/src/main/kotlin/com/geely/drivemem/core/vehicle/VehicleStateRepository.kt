package com.geely.drivemem.core.vehicle

import com.geely.drivemem.core.model.VehicleState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Park / charging state for the UI. The real implementation (CarActor + sessions over VHAL)
 * arrives with the engine milestone; until then the app binds [UnknownVehicleStateRepository].
 */
interface VehicleStateRepository {
    val state: StateFlow<VehicleState>
}

/** Nothing is known: every action that needs Park is blocked. Safe default for builds without the engine. */
class UnknownVehicleStateRepository : VehicleStateRepository {
    override val state: StateFlow<VehicleState> = MutableStateFlow(VehicleState.Unknown).asStateFlow()
}

/** Settable state for debug builds, previews and tests. */
class FakeVehicleStateRepository(initial: VehicleState) : VehicleStateRepository {
    private val mutable = MutableStateFlow(initial)
    override val state: StateFlow<VehicleState> = mutable.asStateFlow()

    fun set(value: VehicleState) {
        mutable.value = value
    }
}
