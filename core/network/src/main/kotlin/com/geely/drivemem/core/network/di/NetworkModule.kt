package com.geely.drivemem.core.network.di

import com.geely.drivemem.core.network.CatalogNetworkDataSource
import com.geely.drivemem.core.network.HttpCatalogNetworkDataSource
import com.geely.drivemem.core.network.HttpOtaNetworkDataSource
import com.geely.drivemem.core.network.HttpWeatherNetworkDataSource
import com.geely.drivemem.core.network.WeatherNetworkDataSource
import com.geely.drivemem.core.network.OtaNetworkDataSource
import dagger.Binds
import dagger.Provides
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.network.DemoWeatherNetworkDataSource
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
}

@Module
@InstallIn(SingletonComponent::class)
internal object WeatherNetworkModule {
    /** Preview builds get offline sample weather (see DemoMode). */
    @Provides
    fun providesWeatherNetworkDataSource(
        http: dagger.Lazy<HttpWeatherNetworkDataSource>,
        demo: dagger.Lazy<DemoWeatherNetworkDataSource>,
    ): WeatherNetworkDataSource = if (DemoMode.enabled) demo.get() else http.get()
}
