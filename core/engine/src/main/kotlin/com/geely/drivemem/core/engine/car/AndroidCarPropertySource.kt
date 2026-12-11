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

    /** getProperty(String.class, prop, area).getValue() by reflection (getter only). */
    override fun readString(prop: Int, area: Int): String? = try {
        val m = cpm
        val v = m?.javaClass?.getMethod("getProperty", Class::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            ?.invoke(m, String::class.java, prop, area)
        v?.javaClass?.getMethod("getValue")?.invoke(v) as? String
    } catch (_: Throwable) {
        null
    }

    private inline fun <T> read(block: CarPropertyManager.() -> T): T? = try {
        cpm?.block()
    } catch (_: Throwable) {
        null
    }

    /**
     * Reflection on purpose: CarPropertyConfig and getProperty differ between car library versions,
     * and only getters are called. Never calls any set* method.
     */
    override fun listAll(): List<RawProperty> {
        val manager = cpm ?: return emptyList()
        val configs = try {
            manager.javaClass.getMethod("getPropertyList").invoke(manager) as? List<*>
        } catch (t: Throwable) {
            Log.w(TAG, "getPropertyList: $t")
            null
        } ?: return emptyList()
        val out = ArrayList<RawProperty>()
        for (config in configs) {
            if (config == null) continue
            val id = (call(config, "getPropertyId") as? Int) ?: continue
            val type = call(config, "getPropertyType") as? Class<*>
            val areas = when (val a = call(config, "getAreaIds")) {
                is IntArray -> a.toList()
                is Array<*> -> a.mapNotNull { it as? Int }
                else -> emptyList()
            }.ifEmpty { listOf(0) }
            for (area in areas) {
                out += readRaw(manager, id, area, type)
            }
        }
        return out
    }

    private fun readRaw(manager: CarPropertyManager, id: Int, area: Int, type: Class<*>?): RawProperty {
        val typeName = type?.simpleName
        return try {
            val value = if (type != null) {
                manager.javaClass.getMethod("getProperty", Class::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                    .invoke(manager, type, id, area)
            } else {
                manager.javaClass.getMethod("getProperty", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                    .invoke(manager, id, area)
            }
            val raw = (value as? CarPropertyValue<*>)?.value ?: value
            RawProperty(id, area, typeName, raw)
        } catch (t: Throwable) {
            val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            RawProperty(id, area, typeName, null, cause.javaClass.simpleName)
        }
    }

    private fun call(target: Any, method: String): Any? = try {
        target.javaClass.getMethod(method).invoke(target)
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
