package com.geely.drivemem.core.data.di

import com.geely.drivemem.core.data.apps.AppsRepository
import com.geely.drivemem.core.data.dashboard.DashboardRepository
import com.geely.drivemem.core.data.dashboard.DefaultDashboardRepository
import com.geely.drivemem.core.data.vhal.DefaultVhalInspectorRepository
import com.geely.drivemem.core.data.vhal.VhalInspectorRepository
import com.geely.drivemem.core.data.weather.DefaultWeatherRepository
import com.geely.drivemem.core.data.weather.DeviceTimeZone
import com.geely.drivemem.core.data.weather.SystemDeviceTimeZone
import com.geely.drivemem.core.data.weather.FileWeatherStore
import com.geely.drivemem.core.data.weather.WeatherRepository
import com.geely.drivemem.core.data.weather.WeatherStore
import com.geely.drivemem.core.data.apps.BroadcastStoreClient
import com.geely.drivemem.core.data.apps.DefaultAppsRepository
import com.geely.drivemem.core.data.apps.StoreClient
import com.geely.drivemem.core.data.ota.BroadcastModeHelperClient
import com.geely.drivemem.core.data.ota.InstalledVersionSource
import com.geely.drivemem.core.data.ota.ModeHelperClient
import com.geely.drivemem.core.data.ota.OtaUpdateRepository
import com.geely.drivemem.core.data.ota.PackageManagerVersionSource
import com.geely.drivemem.core.data.ota.UpdateRepository
import com.geely.drivemem.core.data.trends.DefaultTrendsRepository
import com.geely.drivemem.core.data.trends.TrendsRepository
import com.geely.drivemem.core.data.charging.ChargingRepository
import com.geely.drivemem.core.data.charging.DefaultChargingRepository
import com.geely.drivemem.core.data.daily.DailyRepository
import com.geely.drivemem.core.data.daily.DefaultDailyRepository
import com.geely.drivemem.core.data.home.PackageManagerShortcutsRepository
import com.geely.drivemem.core.data.home.ShortcutsRepository
import com.geely.drivemem.core.data.home.SystemVolumeRepository
import com.geely.drivemem.core.data.home.BatteryBroadcastVoltageRepository
import com.geely.drivemem.core.data.home.SupplyVoltageRepository
import com.geely.drivemem.core.data.home.TpmsRepository
import com.geely.drivemem.core.data.home.VhalTpmsRepository
import com.geely.drivemem.core.data.home.HomeSettingsRepository
import com.geely.drivemem.core.data.home.SharedPreferencesHomeSettingsRepository
import com.geely.drivemem.core.data.home.VolumeRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface DataModule {
    @Binds fun bindsUpdateRepository(impl: OtaUpdateRepository): UpdateRepository
    @Binds fun bindsModeHelperClient(impl: BroadcastModeHelperClient): ModeHelperClient
    @Binds fun bindsTrendsRepository(impl: DefaultTrendsRepository): TrendsRepository
    @Binds fun bindsChargingRepository(impl: DefaultChargingRepository): ChargingRepository
    @Binds fun bindsAppsRepository(impl: DefaultAppsRepository): AppsRepository
    @Binds fun bindsStoreClient(impl: BroadcastStoreClient): StoreClient
    @Binds fun bindsWeatherRepository(impl: DefaultWeatherRepository): WeatherRepository
    @Binds fun bindsWeatherStore(impl: FileWeatherStore): WeatherStore
    @Binds fun bindsDeviceTimeZone(impl: SystemDeviceTimeZone): DeviceTimeZone
    @Binds fun bindsDashboardRepository(impl: DefaultDashboardRepository): DashboardRepository
    @Binds fun bindsVhalInspectorRepository(impl: DefaultVhalInspectorRepository): VhalInspectorRepository
    @Binds fun bindsPackageInspectorRepository(impl: com.geely.drivemem.core.data.vhal.DefaultPackageInspectorRepository): com.geely.drivemem.core.data.vhal.PackageInspectorRepository
    @Binds fun bindsDailyRepository(impl: DefaultDailyRepository): DailyRepository
    @Binds fun bindsVolumeRepository(impl: SystemVolumeRepository): VolumeRepository

    @Binds fun bindsSupplyVoltageRepository(impl: BatteryBroadcastVoltageRepository): SupplyVoltageRepository

    @Binds fun bindsTripMeterRepository(impl: com.geely.drivemem.core.data.home.PrefsTripMeterRepository): com.geely.drivemem.core.data.home.TripMeterRepository

    @Binds fun bindsVehicleStatusRepository(impl: com.geely.drivemem.core.data.home.VhalVehicleStatusRepository): com.geely.drivemem.core.data.home.VehicleStatusRepository

    @Binds fun bindsHomeModeRepository(impl: com.geely.drivemem.core.data.home.PackageManagerHomeModeRepository): com.geely.drivemem.core.data.home.HomeModeRepository
    @Binds fun bindsTpmsRepository(impl: VhalTpmsRepository): TpmsRepository
    @Binds fun bindsHomeSettingsRepository(impl: SharedPreferencesHomeSettingsRepository): HomeSettingsRepository
    @Binds fun bindsShortcutsRepository(impl: PackageManagerShortcutsRepository): ShortcutsRepository
    @Binds fun bindsInstalledVersionSource(impl: PackageManagerVersionSource): InstalledVersionSource
}
