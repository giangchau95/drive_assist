package com.geely.drivemem.di

import com.geely.drivemem.core.model.VehicleState
import com.geely.drivemem.core.vehicle.FakeVehicleStateRepository
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Debug (emulator): pretend the car is parked and not charging so the OTA flow can be exercised. */
@Module
@InstallIn(SingletonComponent::class)
object VehicleModule {
    @Provides
    @Singleton
    fun providesVehicleState(): VehicleStateRepository =
        FakeVehicleStateRepository(VehicleState(parked = true, chargeActive = false))
}
