package com.geely.drivemem.core.engine.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parked / driving, as decided by [TripSession] from the gear. Starts as parked, like the smali
 * build. Listeners are called on the car thread in the order they were added.
 */
@Singleton
class CarState @Inject constructor() {
    fun interface Listener {
        fun onParked(parked: Boolean)
    }

    private val listeners = CopyOnWriteArrayList<Listener>()

    private val _parked = MutableStateFlow(true)
    val parked: StateFlow<Boolean> = _parked.asStateFlow()

    val isParked: Boolean get() = _parked.value

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    internal fun reportParked(parked: Boolean) {
        if (parked == isParked) return
        _parked.value = parked
        for (listener in listeners) {
            try {
                listener.onParked(parked)
            } catch (_: Throwable) {
            }
        }
    }

    internal fun setParkedForTesting(parked: Boolean) {
        _parked.value = parked
    }
}
