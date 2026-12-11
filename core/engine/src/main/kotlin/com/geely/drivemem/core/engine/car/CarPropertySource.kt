package com.geely.drivemem.core.engine.car

/** Read-only access to the head unit's vehicle properties. Every read returns null on failure. */
interface CarPropertySource {
    /** Connects to the car service if needed. True when reads can be attempted. */
    fun connect(): Boolean
    val isReady: Boolean

    fun readInt(prop: Int, area: Int): Int?
    fun readFloat(prop: Int, area: Int): Float?
    fun readBoolean(prop: Int, area: Int): Boolean?
    fun readString(prop: Int, area: Int): String? = null

    /**
     * Every property the car service lists, with its current value per area (HAL Inspector).
     * Read-only: uses getPropertyList / getProperty only. Empty when the service is not reachable.
     */
    fun listAll(): List<RawProperty> = emptyList()

    /** Subscribes to change events of [prop]. False if the subscription failed. */
    fun watch(prop: Int, listener: PropertyListener): Boolean

    interface PropertyListener {
        fun onChange(areaId: Int, value: Any?)
        fun onError(propId: Int, areaId: Int)
    }
}

/** car.park_mode raw value, area 0. */
fun CarPropertySource.readParkMode(): Int? = readInt(PropIds.PARK_MODE, 0)

/** Outside temperature in °C: raw (int - 80) / 2, kept only within -60..90. */
fun CarPropertySource.readOutsideTempC(): Float? {
    val raw = readInt(PropIds.AC_AMBIENT_TEMP, 0) ?: return null
    val c = (raw - 80) / 2.0f
    return if (c >= -60f && c <= 90f) c else null
}

/** One (property, area) as the car service reports it; [value] is null when the read failed. */
data class RawProperty(
    val id: Int,
    val areaId: Int,
    val type: String?,
    val value: Any?,
    val error: String? = null,
)
