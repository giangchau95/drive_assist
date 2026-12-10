package com.geely.drivemem.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.geely.drivemem.core.engine.Beat
import com.geely.drivemem.services.TelemetryService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Starts the TelemetryService after boot / app update and re-arms a 10 min watchdog alarm that
 * restarts it if its heartbeat went stale. Same class name, action and request code as the
 * smali build, so an alarm armed by the old app lands here after the update.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject lateinit var beat: Beat

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        scheduleWatchdog(context)
        try {
            ensureAll(context, beat)
        } catch (t: Throwable) {
            Log.w(TAG, "ensure: $t")
        }
    }

    companion object {
        private const val TAG = "DriveMem"
        const val ACTION_WATCHDOG = "com.geely.drivemem.WATCHDOG"
        private const val WATCHDOG_MS = 600_000L
        private const val STALE_TELE_MS = 300_000L
        private const val REQUEST_CODE = 1001
        private val ACTIONS = setOf(
            ACTION_WATCHDOG,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
        )

        fun scheduleWatchdog(context: Context) {
            try {
                val intent = Intent(context, BootReceiver::class.java).setAction(ACTION_WATCHDOG)
                val pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT)
                (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + WATCHDOG_MS,
                    pending,
                )
            } catch (t: Throwable) {
                Log.w(TAG, "watchdog schedule: $t")
            }
        }

        /** Starts the service; restarts it first if its heartbeat is stale (at most every 30 min). */
        fun ensureAll(context: Context, beat: Beat) {
            try {
                val intent = Intent(context, TelemetryService::class.java)
                if (beat.isStale(Beat.TELE, STALE_TELE_MS) && beat.mayRestart(Beat.TELE)) {
                    try {
                        context.stopService(intent)
                    } catch (_: Throwable) {
                    }
                    beat.clear(Beat.TELE)
                }
                context.startForegroundService(intent)
            } catch (t: Throwable) {
                Log.w(TAG, "ensure tele: $t")
            }
        }
    }
}
