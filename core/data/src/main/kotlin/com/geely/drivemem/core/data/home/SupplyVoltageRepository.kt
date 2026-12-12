package com.geely.drivemem.core.data.home

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.PropIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sin

/**
 * Voltage of the car's 12 V battery, in volts (null when unknown). Read-only: the ECARX vendor
 * property [PropIds.BATTERY_12V_VOLTAGE] first, polled every few seconds; when the car does not
 * answer it, Android's sticky battery status broadcast (most head units leave it empty).
 */
interface SupplyVoltageRepository {
    fun observe(): Flow<Double?>
}

@Singleton
internal class BatteryBroadcastVoltageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
    private val car: CarPropertySource,
) : SupplyVoltageRepository {

    override fun observe(): Flow<Double?> =
        if (DemoMode.enabled) demo() else poll()

    private fun poll(): Flow<Double?> = flow {
        while (true) {
            emit(vendorVolts() ?: broadcastVolts())
            delay(POLL_MS)
        }
    }.distinctUntilChanged().flowOn(io)

    private fun vendorVolts(): Double? {
        if (!car.isReady && !car.connect()) return null
        return plausible(car.readFloat(PropIds.BATTERY_12V_VOLTAGE, 0)?.toDouble())
    }

    /** Sticky ACTION_BATTERY_CHANGED, read without keeping a receiver. */
    private fun broadcastVolts(): Double? = runCatching {
        volts(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
    }.getOrNull()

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
        const val POLL_MS = 5_000L

        /** Two decimals; NaN and values outside 5..20 V are dropped. */
        fun plausible(v: Double?): Double? =
            v?.takeIf { !it.isNaN() && it in 5.0..20.0 }?.let { Math.round(it * 100) / 100.0 }

        /** EXTRA_VOLTAGE is in millivolts; some units report volts. Implausible values are dropped. */
        fun volts(i: Intent?): Double? {
            val raw = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: return null
            val v = when {
                raw <= 0 -> return null
                raw > 1000 -> raw / 1000.0
                else -> raw.toDouble()
            }
            return plausible(v)
        }
    }
}
