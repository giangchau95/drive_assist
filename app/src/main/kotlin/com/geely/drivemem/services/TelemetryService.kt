package com.geely.drivemem.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import com.geely.drivemem.core.engine.Beat
import com.geely.drivemem.core.engine.DriveEngine
import com.geely.drivemem.core.engine.sensors.AndroidGpsReader
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Keeps the process alive in the background (foreground service, silent notification), feeds
 * live GPS fixes to the engine and writes a heartbeat every 30 s for the watchdog.
 * Same class name, channel and notification id as the smali build.
 */
@AndroidEntryPoint
class TelemetryService : Service() {
    @Inject lateinit var engine: DriveEngine
    @Inject lateinit var gps: AndroidGpsReader
    @Inject lateinit var beat: Beat

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var gpsListener: LocationListener? = null
    @Volatile private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            beat.mark(Beat.TELE)
            handler?.postDelayed(this, BEAT_MS)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        // Preview builds: the Application starts the engine once the demo history is written.
        if (!com.geely.drivemem.core.common.DemoMode.seeding) engine.start()
        if (!running) {
            running = true
            val t = HandlerThread(Beat.TELE).apply { start() }
            thread = t
            handler = Handler(t.looper)
            registerGps(t)
            handler?.post(tick)
        }
        return START_STICKY
    }

    @Suppress("MissingPermission")
    private fun registerGps(t: HandlerThread) {
        try {
            val manager = getSystemService(LOCATION_SERVICE) as LocationManager
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    gps.live = location
                }

                @Deprecated("Needed on Android 9")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            gpsListener = listener
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2_000L, 0f, listener, t.looper)
            try {
                manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5_000L, 0f, listener, t.looper)
            } catch (_: Throwable) {
            }
        } catch (t: Throwable) {
            Log.w(TAG, "GPS register error: $t")
        }
    }

    private fun startAsForeground() {
        try {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Drive Assist", NotificationManager.IMPORTANCE_MIN))
            val notification = Notification.Builder(this, CHANNEL)
                .setContentTitle("Drive Assist")
                .setContentText("Recording statistics")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .build()
            startForeground(NOTIFICATION_ID, notification)
        } catch (t: Throwable) {
            Log.e(TAG, "startForeground FAILED: $t", t)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        beat.clear(Beat.TELE)
        gpsListener?.let {
            try {
                (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(it)
            } catch (_: Throwable) {
            }
        }
        gpsListener = null
        thread?.quitSafely()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DriveMem"
        private const val CHANNEL = "drivemem_tele"
        private const val NOTIFICATION_ID = 42
        private const val BEAT_MS = 30_000L
    }
}
