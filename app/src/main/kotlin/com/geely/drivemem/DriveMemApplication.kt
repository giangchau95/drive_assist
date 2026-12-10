package com.geely.drivemem

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Same class name as the smali Application. The engine start-up sequence (CarActor, DbMigration,
 * sessions, ...) is added here in the engine milestone, in the same order as the smali onCreate.
 */
@HiltAndroidApp
class DriveMemApplication : Application()
