package com.geely.drivemem.core.engine.car

/** Last known value of one engine key (CarActor.Reading in the smali build). */
data class Reading(val status: Status, val value: Any?, val error: String?) {
    enum class Status { NOT_AVAILABLE, LOADING, OK, ERROR }

    val isOk: Boolean get() = status == Status.OK

    companion object {
        val NOT_AVAILABLE = Reading(Status.NOT_AVAILABLE, null, null)
        val LOADING = Reading(Status.LOADING, null, null)
        fun ok(value: Any?) = Reading(Status.OK, value, null)
        fun error(message: String) = Reading(Status.ERROR, null, message)
    }
}

/** car.is_charging is stored as Int 1/0. */
fun Reading.asCharging(): Boolean? = if (isOk && value is Int) value == 1 else null

/** Value as Number when OK, else null. */
fun Reading.number(): Number? = if (isOk) value as? Number else null
