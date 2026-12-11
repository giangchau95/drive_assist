package com.geely.drivemem.core.database

import android.os.Handler
import android.os.HandlerThread

/**
 * Serial queue for car.db writes, so the car thread never waits on disk.
 * The smali build used one "cardb" HandlerThread for the same job.
 */
fun interface CarDbWriter {
    fun write(block: () -> Unit)
}

class HandlerCarDbWriter : CarDbWriter {
    private val handler: Handler by lazy {
        val thread = HandlerThread("cardb").apply { start() }
        Handler(thread.looper)
    }

    override fun write(block: () -> Unit) {
        handler.post(block)
    }
}

/** Runs writes inline: tests. */
object ImmediateCarDbWriter : CarDbWriter {
    override fun write(block: () -> Unit) = block()
}
