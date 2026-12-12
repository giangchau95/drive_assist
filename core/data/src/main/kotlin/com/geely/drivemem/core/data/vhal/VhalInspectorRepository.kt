package com.geely.drivemem.core.data.vhal

import android.content.Context
import com.geely.drivemem.core.common.Clock
import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.RawProperty
import com.geely.drivemem.core.model.vhal.VhalProperty
import com.geely.drivemem.core.model.vhal.VhalReport
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import javax.inject.Inject

/** HAL Inspector: every vehicle property the car service lists, read once. Never writes. */
interface VhalInspectorRepository {
    suspend fun scan(): VhalReport

    /** Writes the report as JSON in the app's external files folder; returns the path. */
    suspend fun export(report: VhalReport): String
}

internal class DefaultVhalInspectorRepository @Inject constructor(
    private val car: CarPropertySource,
    private val clock: Clock,
    @ApplicationContext private val context: Context,
) : VhalInspectorRepository {

    override suspend fun scan(): VhalReport = withContext(Dispatchers.IO) {
        val connected = car.isReady || car.connect()
        val props = if (connected) car.listAll().map(VhalNames::describe) else emptyList()
        VhalReport(props.sortedWith(compareBy({ it.name == null }, { it.name }, { it.id }, { it.areaId })), clock.nowMs(), connected)
    }

    override suspend fun export(report: VhalReport): String = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val file = File(dir, "EX2_HAL_Report.json")
        val json = buildJsonObject {
            put("scannedAtMs", report.scannedAtMs)
            put("device", android.os.Build.MODEL)
            put("android", android.os.Build.VERSION.RELEASE)
            put(
                "properties",
                buildJsonArray {
                    report.properties.forEach { p ->
                        add(
                            buildJsonObject {
                                put("id", p.hexId)
                                put("area", p.areaId)
                                put("name", p.name)
                                put("type", p.type)
                                put("value", p.value)
                                put("error", p.error)
                            },
                        )
                    }
                },
            )
        }
        file.writeText(json.toString())
        file.absolutePath
    }
}

/** Names for the ids Drive Assist knows: AOSP VehiclePropertyIds plus the ones the engine reads. */
object VhalNames {
    private val names: Map<Int, String> = mapOf(
        0x11100101 to "INFO_VIN",
        0x11100102 to "INFO_MAKE",
        0x11100103 to "INFO_MODEL",
        0x11400104 to "INFO_MODEL_YEAR",
        0x11600105 to "INFO_FUEL_CAPACITY",
        0x11600106 to "INFO_EV_BATTERY_CAPACITY",
        0x11410107 to "INFO_EV_CONNECTOR_TYPE",
        0x11600204 to "PERF_ODOMETER",
        0x11600207 to "PERF_VEHICLE_SPEED",
        0x11600208 to "PERF_VEHICLE_SPEED_DISPLAY",
        0x11600308 to "RANGE_REMAINING",
        0x11600309 to "EV_BATTERY_LEVEL",
        0x1120030A to "EV_CHARGE_PORT_OPEN",
        0x1120030B to "EV_CHARGE_PORT_CONNECTED",
        0x1160030C to "EV_BATTERY_INSTANTANEOUS_CHARGE_RATE",
        0x11400400 to "GEAR_SELECTION",
        0x11400401 to "CURRENT_GEAR",
        0x11200402 to "PARKING_BRAKE_ON",
        0x11200404 to "NIGHT_MODE",
        0x11400408 to "TURN_SIGNAL_STATE",
        0x11400409 to "IGNITION_STATE",
        0x1120040A to "ABS_ACTIVE",
        0x1120040B to "TRACTION_CONTROL_ACTIVE",
        0x11600703 to "ENV_OUTSIDE_TEMPERATURE",
        0x15200500 to "HVAC_FAN_SPEED",
        0x15200505 to "HVAC_AC_ON",
        0x15600503 to "HVAC_TEMPERATURE_SET",
        0x15200510 to "HVAC_POWER_ON",
        0x11200E00 to "HEADLIGHTS_STATE",
        0x11400E01 to "HIGH_BEAM_LIGHTS_STATE",
        0x11400F02 to "DISTANCE_DISPLAY_UNITS",
        0x17600309 to "TIRE_PRESSURE",
        0x1760030A to "CRITICALLY_LOW_TIRE_PRESSURE",
    )

    /** Ids the Drive Assist engine reads (PropIds), named after what they mean. */
    private val engine: Map<Int, String> = mapOf(
        com.geely.drivemem.core.engine.car.PropIds.BATTERY_SOC to "DA: battery SoC",
        com.geely.drivemem.core.engine.car.PropIds.ODOMETER to "DA: odometer",
        com.geely.drivemem.core.engine.car.PropIds.RANGE to "DA: range",
        com.geely.drivemem.core.engine.car.PropIds.PERF_VEHICLE_SPEED to "DA: speed",
        com.geely.drivemem.core.engine.car.PropIds.GEAR to "DA: gear",
        com.geely.drivemem.core.engine.car.PropIds.HVAC_POWER_ON to "DA: A/C on",
        com.geely.drivemem.core.engine.car.PropIds.TRIP_KM to "DA: trip km",
        com.geely.drivemem.core.engine.car.PropIds.CHARGE_WORK_CURRENT to "DA: charge current",
        com.geely.drivemem.core.engine.car.PropIds.CHARGE_WORK_VOLTAGE to "DA: charge voltage",
        com.geely.drivemem.core.engine.car.PropIds.PLUG_CONNECTED to "DA: plug connected",
        com.geely.drivemem.core.engine.car.PropIds.PARK_MODE to "DA: park mode",
        com.geely.drivemem.core.engine.car.PropIds.AC_AMBIENT_TEMP to "DA: outside temp (raw)",
        com.geely.drivemem.core.engine.car.PropIds.BATTERY_12V_VOLTAGE to "DA: 12V battery (V)",
        com.geely.drivemem.core.engine.car.PropIds.DOOR_OPEN_VENDOR to "DA: door open (per area)",
        com.geely.drivemem.core.engine.car.PropIds.TIRE_TEMPERATURE to "DA: tyre temp (placeholder id)",
    )

    fun name(id: Int): String? = names[id] ?: engine[id]

    fun describe(raw: RawProperty) = VhalProperty(
        id = raw.id,
        areaId = raw.areaId,
        name = name(raw.id),
        type = raw.type,
        value = raw.value?.let(::format),
        error = raw.error,
    )

    fun format(value: Any): String = when (value) {
        is Float -> if (value == Math.round(value).toFloat()) Math.round(value).toString() else "%.3f".format(java.util.Locale.US, value)
        is Double -> "%.3f".format(java.util.Locale.US, value)
        is IntArray -> value.joinToString(prefix = "[", postfix = "]")
        is FloatArray -> value.joinToString(prefix = "[", postfix = "]")
        is LongArray -> value.joinToString(prefix = "[", postfix = "]")
        is ByteArray -> value.joinToString(" ", prefix = "[", postfix = "]") { "%02X".format(it) }
        is Array<*> -> value.joinToString(prefix = "[", postfix = "]")
        else -> value.toString()
    }
}
