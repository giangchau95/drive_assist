package com.geely.drivemem.core.engine.di

import javax.inject.Qualifier

/** The "drivemem" SharedPreferences file (open trip/charge state, parking baseline, beats, ...). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainPrefs
