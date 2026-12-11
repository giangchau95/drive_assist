package com.geely.drivemem.core.engine.di

import android.content.Context
import android.content.SharedPreferences
import com.geely.drivemem.core.engine.EngineVehicleStateRepository
import com.geely.drivemem.core.engine.car.AndroidCarPropertySource
import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.CarThread
import com.geely.drivemem.core.engine.car.EngineClock
import com.geely.drivemem.core.engine.car.HandlerCarThread
import com.geely.drivemem.core.engine.sensors.AndroidGpsReader
import com.geely.drivemem.core.engine.sensors.BatteryPowerSource
import com.geely.drivemem.core.engine.sensors.GpsReader
import com.geely.drivemem.core.engine.sensors.NoBatteryPowerSource
import com.geely.drivemem.core.prefs.PrefsFiles
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.engine.demo.DemoCarPropertySource
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object EngineModule {
    @Provides
    @Singleton
    fun providesCarThread(): CarThread = HandlerCarThread()

    @Provides
    fun providesEngineClock(): EngineClock = EngineClock.System

    @Provides
    @Singleton
    fun providesCarPropertySource(@ApplicationContext context: Context, demo: DemoCarPropertySource): CarPropertySource =
        if (DemoMode.enabled) demo.also { it.startTicking() } else AndroidCarPropertySource(context)

    /** The simulated car of preview builds (unused, and never ticking, in release builds). */
    @Provides
    @Singleton
    fun providesDemoCar(): DemoCarPropertySource = DemoCarPropertySource()

    @Provides
    fun providesBatteryPowerSource(): BatteryPowerSource = NoBatteryPowerSource

    @Provides
    @MainPrefs
    fun providesMainPrefs(@ApplicationContext context: Context): SharedPreferences =
        context.getSharedPreferences(PrefsFiles.MAIN, Context.MODE_PRIVATE)
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class EngineBindsModule {
    @Binds
    abstract fun bindsGpsReader(impl: AndroidGpsReader): GpsReader

    @Binds
    abstract fun bindsVehicleState(impl: EngineVehicleStateRepository): VehicleStateRepository
}
