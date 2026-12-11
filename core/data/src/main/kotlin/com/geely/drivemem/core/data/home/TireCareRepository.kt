package com.geely.drivemem.core.data.home

import android.content.Context
import android.content.SharedPreferences
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.model.home.HomeLayout
import com.geely.drivemem.core.model.home.TireCareSettings
import com.geely.drivemem.core.model.home.TireReading
import com.geely.drivemem.core.model.home.Wheel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tyre pressures (TPMS) read from VHAL, read-only. Emits null when the car reports no pressure
 * for any wheel: the Home card then leaves the tyre part out, as the header does for the 12 V chip.
 */
interface TpmsRepository {
    fun observe(intervalMs: Long = 5_000): Flow<List<TireReading>?>
}

@Singleton
internal class VhalTpmsRepository @Inject constructor(
    private val car: CarPropertySource,
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : TpmsRepository {

    override fun observe(intervalMs: Long): Flow<List<TireReading>?> = flow {
        while (true) {
            emit(read())
            delay(intervalMs)
        }
    }.distinctUntilChanged().flowOn(io)

    private fun read(): List<TireReading>? {
        if (!car.isReady && !car.connect()) return null
        return TpmsMapping.readings(Wheel.entries.associateWith { w ->
            car.readFloat(PropIds.TIRE_PRESSURE, w.area) to car.readFloat(PropIds.TIRE_TEMPERATURE, w.area)
        })
    }
}

/** Raw VHAL floats to readings (pure, unit-tested). */
object TpmsMapping {
    /** Pressures outside 0..600 kPa and temperatures outside -40..150 °C are dropped as noise. */
    fun readings(raw: Map<Wheel, Pair<Float?, Float?>>): List<TireReading>? {
        val list = Wheel.entries.map { w ->
            val (p, t) = raw[w] ?: (null to null)
            TireReading(
                wheel = w,
                kpa = p?.toDouble()?.takeIf { it > 0 && it < 600 },
                tempC = t?.toDouble()?.takeIf { it > -40 && it < 150 },
            )
        }
        return list.takeIf { r -> r.any { it.kpa != null } }
    }
}

/** User settings of Home: tyre / service reminders and the card order. Kept in its own prefs file. */
interface HomeSettingsRepository {
    val tireCare: StateFlow<TireCareSettings>
    fun setTireCare(value: TireCareSettings)

    val layout: StateFlow<HomeLayout>
    fun setLayout(value: HomeLayout)
}

@Singleton
internal class SharedPreferencesHomeSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
) : HomeSettingsRepository {

    /** New file for a new feature; the smali build never had it. */
    private val prefs: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _tireCare = MutableStateFlow(readTireCare())
    override val tireCare: StateFlow<TireCareSettings> = _tireCare.asStateFlow()

    private val _layout = MutableStateFlow(readLayout())
    override val layout: StateFlow<HomeLayout> = _layout.asStateFlow()

    override fun setTireCare(value: TireCareSettings) {
        prefs.edit()
            .putFloat(K_LOW_BAR, value.lowBar.toFloat())
            .putInt(K_INTERVAL_KM, value.serviceIntervalKm)
            .putInt(K_INTERVAL_MONTHS, value.serviceIntervalMonths)
            .apply {
                value.lastServiceOdoKm?.let { putFloat(K_LAST_ODO, it.toFloat()) } ?: remove(K_LAST_ODO)
                value.lastServiceMs?.let { putLong(K_LAST_MS, it) } ?: remove(K_LAST_MS)
            }
            .apply()
        _tireCare.value = value
    }

    override fun setLayout(value: HomeLayout) {
        prefs.edit()
            .putString(K_ORDER_TOP, value.top.joinToString(",") { it.key })
            .putString(K_ORDER_STATS, value.stats.joinToString(",") { it.key })
            .apply()
        _layout.value = value
    }

    private fun readTireCare() = TireCareSettings(
        lowBar = prefs.getFloat(K_LOW_BAR, TireCareSettings.DEFAULT_LOW_BAR.toFloat()).toDouble(),
        serviceIntervalKm = prefs.getInt(K_INTERVAL_KM, TireCareSettings.DEFAULT_INTERVAL_KM),
        serviceIntervalMonths = prefs.getInt(K_INTERVAL_MONTHS, TireCareSettings.DEFAULT_INTERVAL_MONTHS),
        lastServiceOdoKm = if (prefs.contains(K_LAST_ODO)) prefs.getFloat(K_LAST_ODO, 0f).toDouble() else null,
        lastServiceMs = if (prefs.contains(K_LAST_MS)) prefs.getLong(K_LAST_MS, 0L) else null,
    )

    private fun readLayout() = HomeLayout(
        top = HomeLayout.parseRow(prefs.getString(K_ORDER_TOP, null), HomeLayout.DEFAULT_TOP),
        stats = HomeLayout.parseRow(prefs.getString(K_ORDER_STATS, null), HomeLayout.DEFAULT_STATS),
    )

    private companion object {
        const val FILE = "home_prefs"
        const val K_LOW_BAR = "tire_low_bar"
        const val K_INTERVAL_KM = "service_interval_km"
        const val K_INTERVAL_MONTHS = "service_interval_months"
        const val K_LAST_ODO = "service_last_odo"
        const val K_LAST_MS = "service_last_ms"
        const val K_ORDER_TOP = "card_order_top"
        const val K_ORDER_STATS = "card_order_stats"
    }
}
