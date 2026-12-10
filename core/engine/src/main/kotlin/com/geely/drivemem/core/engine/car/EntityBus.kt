package com.geely.drivemem.core.engine.car

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/** In-process pub/sub keyed by strings such as "telemetry.tick" or "charge.completed". */
@Singleton
class EntityBus @Inject constructor() {
    fun interface Listener {
        fun onChange(key: String, reading: Reading)
    }

    private val subs = ConcurrentHashMap<String, CopyOnWriteArrayList<Listener>>()

    fun subscribe(key: String, listener: Listener) {
        subs.getOrPut(key) { CopyOnWriteArrayList() }.addIfAbsent(listener)
    }

    fun unsubscribe(key: String, listener: Listener) {
        subs[key]?.remove(listener)
    }

    fun publish(key: String, reading: Reading) {
        subs[key]?.forEach { listener ->
            try {
                listener.onChange(key, reading)
            } catch (t: Throwable) {
                Log.w(TAG, "entitybus: $key: $t")
            }
        }
    }

    companion object {
        const val TAG = "DriveMem"
    }
}
