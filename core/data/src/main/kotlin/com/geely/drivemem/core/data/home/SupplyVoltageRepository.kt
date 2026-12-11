package com.geely.drivemem.core.data.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.common.Dispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sin

/**
 * Voltage of the 12 V supply the head unit runs on, in volts (null when unknown). Read-only:
 * Android's battery status broadcast, which the head unit fills from its supply, as the
 * GeelyOS launcher does for its "Ắc quy" chip.
 */
interface SupplyVoltageRepository {
    fun observe(): Flow<Double?>
}

@Singleton
internal class BatteryBroadcastVoltageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : SupplyVoltageRepository {

    override fun observe(): Flow<Double?> =
        if (DemoMode.enabled) demo() else broadcast()

    private fun broadcast(): Flow<Double?> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                trySend(volts(i))
            }
        }
        // Sticky: the current value arrives right away through the receiver.
        runCatching { context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
            .onFailure { trySend(null) }
        awaitClose { runCatching { context.unregisterReceiver(receiver) } }
    }.distinctUntilChanged().flowOn(io)

    /** Preview builds: a healthy alternator voltage that drifts a little. */
    private fun demo(): Flow<Double?> = flow {
        var t = 0.0
        while (true) {
            val set = DemoMode.supplyVolts
            // Set from adb: 0 or less hides the chip, as an unknown voltage does on the car.
            emit(if (set != null) set.takeIf { it > 0 } else Math.round((13.85 + 0.12 * sin(t)) * 10) / 10.0)
            t += 0.35
            delay(1_000)
        }
    }.distinctUntilChanged()

    internal companion object {
        /** EXTRA_VOLTAGE is in millivolts; some units report volts. Implausible values are dropped. */
        fun volts(i: Intent?): Double? {
            val raw = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: return null
            val v = when {
                raw <= 0 -> return null
                raw > 1000 -> raw / 1000.0
                else -> raw.toDouble()
            }
            return v.takeIf { it in 5.0..20.0 }
        }
    }
}
