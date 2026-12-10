package com.geely.drivemem.core.common

/** Wall clock in epoch milliseconds. Injected so time-based rules can be tested. */
fun interface Clock {
    fun nowMs(): Long

    companion object {
        val System = Clock { java.lang.System.currentTimeMillis() }
    }
}
