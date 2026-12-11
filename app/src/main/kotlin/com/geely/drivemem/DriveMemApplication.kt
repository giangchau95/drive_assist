package com.geely.drivemem

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.engine.DriveEngine
import com.geely.drivemem.core.engine.demo.DemoCarPropertySource
import com.geely.drivemem.core.engine.demo.DemoHistorySeeder
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Same class name as the smali Application. Starts the statistics engine in every process start
 * (launcher, boot broadcast, watchdog alarm), like the smali onCreate did.
 *
 * Preview builds (BuildConfig.DEMO) run on an emulator: a simulated car, a month of seeded
 * history and offline weather. Release builds never take that path.
 */
private const val KEY_LAST_CRASH = "home_last_crash"
private const val KEY_HOME_RESET = "home_reset_after_crash"
private const val HOME_CRASH_WINDOW_MS = 120_000L

@HiltAndroidApp
class DriveMemApplication : Application() {
    @Inject lateinit var engine: DriveEngine
    @Inject lateinit var demoCar: dagger.Lazy<DemoCarPropertySource>
    @Inject lateinit var carDb: dagger.Lazy<CarDb>

    override fun onCreate() {
        installHomeCrashGuard()
        DemoMode.enabled = BuildConfig.DEMO
        super.onCreate()
        if (DemoMode.enabled) startDemo() else engine.start()
    }

    /**
     * While Drive Assist is the Home screen, a crash would bring it straight back on every Home
     * press. Two crashes within two minutes hand Home back to the original launcher.
     */
    private fun installHomeCrashGuard() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                if (com.geely.drivemem.core.data.home.HomeModeComponents.isAliasEnabled(this)) {
                    val prefs = getSharedPreferences("home_prefs", Context.MODE_PRIVATE)
                    val now = System.currentTimeMillis()
                    val last = prefs.getLong(KEY_LAST_CRASH, 0L)
                    if (now - last < HOME_CRASH_WINDOW_MS) {
                        com.geely.drivemem.core.data.home.HomeModeComponents.restoreOriginalHome(this)
                        prefs.edit().putLong(KEY_LAST_CRASH, 0L).putBoolean(KEY_HOME_RESET, true).commit()
                        Log.w("DA-Home", "crashed twice as Home: handed Home back to the original launcher")
                    } else {
                        prefs.edit().putLong(KEY_LAST_CRASH, now).commit()
                    }
                }
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun startDemo() {
        val car = demoCar.get()
        com.geely.drivemem.ui.demo.DemoAdbControl(car).register(this)
        val store = getSharedPreferences("demo_prefs", Context.MODE_PRIVATE)
        val seeder = DemoHistorySeeder(this, carDb.get())
        if (seeder.alreadySeeded()) {
            car.attachStore(store)
            engine.start()
            return
        }
        DemoMode.seeding = true
        Thread({
            runCatching {
                seeder.seed()
                car.continueFrom(seeder.car)
            }.onFailure { Log.w("DA-Demo", "seeding failed", it) }
            car.attachStore(store)
            car.save()
            DemoMode.seeding = false
            Handler(Looper.getMainLooper()).post { engine.start() }
        }, "DA-DemoSeed").start()
    }
}
