package com.geely.drivemem.core.network.di

import com.geely.drivemem.core.network.CatalogNetworkDataSource
import com.geely.drivemem.core.network.HttpCatalogNetworkDataSource
import com.geely.drivemem.core.network.HttpOtaNetworkDataSource
import com.geely.drivemem.core.network.HttpWeatherNetworkDataSource
import com.geely.drivemem.core.network.WeatherNetworkDataSource
import com.geely.drivemem.core.network.OtaNetworkDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface NetworkModule {
    @Binds
    fun bindsOtaNetworkDataSource(impl: HttpOtaNetworkDataSource): OtaNetworkDataSource

    @Binds
    fun bindsCatalogNetworkDataSource(impl: HttpCatalogNetworkDataSource): CatalogNetworkDataSource

    @Binds
    fun bindsWeatherNetworkDataSource(impl: HttpWeatherNetworkDataSource): WeatherNetworkDataSource
}
