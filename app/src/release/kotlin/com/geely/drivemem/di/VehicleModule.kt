package com.geely.drivemem.di

import com.geely.drivemem.core.vehicle.UnknownVehicleStateRepository
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Release: no engine yet, so Park/charging are unknown and install/uninstall stay blocked. */
@Module
@InstallIn(SingletonComponent::class)
object VehicleModule {
    @Provides
    @Singleton
    fun providesVehicleState(): VehicleStateRepository = UnknownVehicleStateRepository()
}
