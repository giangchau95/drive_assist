package com.geely.drivemem.core.engine.car

import android.car.Car
import android.car.hardware.CarPropertyValue
import android.car.hardware.property.CarPropertyManager
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log

/**
 * [CarPropertySource] over the head unit's android.car service (CarAccess in the smali build,
 * reads only: this stats build never writes vehicle properties).
 */
class AndroidCarPropertySource(private val context: Context) : CarPropertySource {
    @Volatile private var car: Car? = null
    @Volatile private var cpm: CarPropertyManager? = null

    override val isReady: Boolean get() = cpm != null

    override fun connect(): Boolean {
        if (cpm != null) return true
        disconnect()
        return try {
            val newCar = Car.createCar(
                context,
                object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
                    override fun onServiceDisconnected(name: ComponentName?) {
                        Log.i(TAG, "car disconnected — invalidating cpm")
                        cpm = null
                    }
                },
            )
            car = newCar
            newCar.connect()
            var tries = 0
            while (tries < 60 && !newCar.isConnected) {
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                }
                tries++
            }
            if (!newCar.isConnected) {
                Log.w(TAG, "car did not connect")
                return false
            }
            cpm = newCar.getCarManager(Car.PROPERTY_SERVICE) as? CarPropertyManager
            cpm != null
        } catch (t: Throwable) {
            Log.w(TAG, "connect failed: $t", t)
            false
        }
    }

    private fun disconnect() {
        try {
            car?.disconnect()
        } catch (_: Throwable) {
        }
        car = null
        cpm = null
    }

    override fun readInt(prop: Int, area: Int): Int? = read { getIntProperty(prop, area) }
    override fun readFloat(prop: Int, area: Int): Float? = read { getFloatProperty(prop, area) }
    override fun readBoolean(prop: Int, area: Int): Boolean? = read { getBooleanProperty(prop, area) }

    private inline fun <T> read(block: CarPropertyManager.() -> T): T? = try {
        cpm?.block()
    } catch (_: Throwable) {
        null
    }

    override fun watch(prop: Int, listener: CarPropertySource.PropertyListener): Boolean {
        val manager = cpm ?: return false
        return try {
            manager.registerCallback(
                object : CarPropertyManager.CarPropertyEventCallback {
                    override fun onChangeEvent(value: CarPropertyValue<*>) {
                        listener.onChange(value.areaId, value.value)
                    }

                    override fun onErrorEvent(propId: Int, zone: Int) {
                        listener.onError(propId, zone)
                    }
                },
                prop,
                0f,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "watch $prop: $t")
            false
        }
    }

    companion object {
        private const val TAG = "DriveMem"
    }
}
