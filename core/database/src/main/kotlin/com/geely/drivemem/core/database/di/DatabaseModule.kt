package com.geely.drivemem.core.database.di

import android.content.Context
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.CarDbWriter
import com.geely.drivemem.core.database.HandlerCarDbWriter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun providesCarDb(@ApplicationContext context: Context): CarDb = CarDb(context)

    @Provides
    @Singleton
    fun providesCarDbWriter(): CarDbWriter = HandlerCarDbWriter()
}
