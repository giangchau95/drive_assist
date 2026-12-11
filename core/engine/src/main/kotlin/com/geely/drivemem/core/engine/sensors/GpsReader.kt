package com.geely.drivemem.core.engine.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** Latest position fix: from TelemetryService's live updates, else the last known one. */
interface GpsReader {
    /** Altitude in metres of the current fix, or null without a usable fix. */
    fun altitudeM(): Double?

    /** Latitude and longitude of the current fix, or null without a usable fix. */
    fun latLon(): Pair<Double, Double>? = null
}

@Singleton
class AndroidGpsReader @Inject constructor(
    @ApplicationContext private val context: Context,
) : GpsReader {
    /** Set by TelemetryService's LocationListener. */
    @Volatile var live: Location? = null

    @SuppressLint("MissingPermission")
    override fun altitudeM(): Double? = try {
        val location = live ?: lastKnown() ?: return null
        if (abs(location.latitude) >= 1e-4 || abs(location.longitude) >= 1e-4) location.altitude else null
    } catch (t: Throwable) {
        Log.w(TAG, "gps read error: $t")
        null
    }

    override fun latLon(): Pair<Double, Double>? = try {
        val location = live ?: lastKnown()
        if (location != null && (abs(location.latitude) >= 1e-4 || abs(location.longitude) >= 1e-4)) {
            location.latitude to location.longitude
        } else {
            null
        }
    } catch (_: Throwable) {
        null
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                manager.getLastKnownLocation(provider)?.let { return it }
            } catch (e: SecurityException) {
                Log.w(TAG, "gps without permission: $e")
                return null
            } catch (_: Throwable) {
            }
        }
        return null
    }

    companion object {
        private const val TAG = "DriveMem"
    }
}
