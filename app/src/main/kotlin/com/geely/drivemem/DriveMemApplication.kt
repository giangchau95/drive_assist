package com.geely.drivemem

import android.app.Application
import com.geely.drivemem.core.engine.DriveEngine
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Same class name as the smali Application. Starts the statistics engine in every process start
 * (launcher, boot broadcast, watchdog alarm), like the smali onCreate did.
 */
@HiltAndroidApp
class DriveMemApplication : Application() {
    @Inject lateinit var engine: DriveEngine

    override fun onCreate() {
        super.onCreate()
        engine.start()
    }
}
