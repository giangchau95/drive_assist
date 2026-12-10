package com.geely.drivemem.core.prefs.di

import com.geely.drivemem.core.prefs.SharedPreferencesUserPrefs
import com.geely.drivemem.core.prefs.UserPrefs
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface PrefsModule {
    @Binds
    fun bindsUserPrefs(impl: SharedPreferencesUserPrefs): UserPrefs
}
