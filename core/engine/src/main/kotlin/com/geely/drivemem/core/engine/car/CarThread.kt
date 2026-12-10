package com.geely.drivemem.core.engine.car

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock

/**
 * The single thread that owns all engine state ("car-actor" in the smali build). Every session
 * callback runs here, so session fields need no locks.
 */
interface CarThread {
    fun post(task: Runnable)
    fun postDelayed(task: Runnable, delayMs: Long)
    fun cancel(task: Runnable)
}

class HandlerCarThread : CarThread {
    private val handler: Handler by lazy {
        val thread = HandlerThread("car-actor").apply { start() }
        Handler(thread.looper)
    }

    val looper: Looper get() = handler.looper

    override fun post(task: Runnable) {
        handler.post(task)
    }

    override fun postDelayed(task: Runnable, delayMs: Long) {
        handler.postDelayed(task, delayMs)
    }

    override fun cancel(task: Runnable) {
        handler.removeCallbacks(task)
    }
}

/** Wall clock for stored timestamps and monotonic clock for intervals. */
interface EngineClock {
    fun wallMs(): Long
    fun elapsedMs(): Long

    companion object System : EngineClock {
        override fun wallMs(): Long = java.lang.System.currentTimeMillis()
        override fun elapsedMs(): Long = SystemClock.elapsedRealtime()
    }
}
