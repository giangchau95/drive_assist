package com.geely.drivemem.core.engine

import com.geely.drivemem.core.engine.car.CarPropertySource
import com.geely.drivemem.core.engine.car.RawProperty
import com.geely.drivemem.core.engine.car.CarThread
import com.geely.drivemem.core.engine.car.EngineClock

/** Virtual clock: wall and monotonic time move together. */
class FakeClock(var wall: Long = 1_765_000_000_000L, var mono: Long = 1_000_000L) : EngineClock {
    override fun wallMs() = wall
    override fun elapsedMs() = mono
    fun advance(ms: Long) {
        wall += ms
        mono += ms
    }
}

/** Single-threaded queue with virtual time; tasks run only when the test drives it. */
class FakeCarThread(private val clock: FakeClock) : CarThread {
    private data class Task(val at: Long, val seq: Long, val task: Runnable)

    private val queue = mutableListOf<Task>()
    private var seq = 0L

    override fun post(task: Runnable) = postDelayed(task, 0)

    override fun postDelayed(task: Runnable, delayMs: Long) {
        queue += Task(clock.mono + delayMs, seq++, task)
    }

    override fun cancel(task: Runnable) {
        queue.removeAll { it.task === task }
    }

    /** Runs everything due now (including tasks those tasks post for now). */
    fun runCurrent() {
        while (true) {
            val next = queue.filter { it.at <= clock.mono }.minWithOrNull(compareBy({ it.at }, { it.seq })) ?: return
            queue.remove(next)
            next.task.run()
        }
    }

    /** Moves time forward in steps, running tasks as they come due. */
    fun advanceBy(ms: Long) {
        val end = clock.mono + ms
        runCurrent()
        while (true) {
            val next = queue.filter { it.at <= end }.minWithOrNull(compareBy({ it.at }, { it.seq })) ?: break
            clock.advance(next.at - clock.mono)
            runCurrent()
        }
        clock.advance(end - clock.mono)
        runCurrent()
    }
}

/** Settable vehicle properties keyed by (prop, area); area -1 answers every area. */
class FakeCarPropertySource : CarPropertySource {
    val values = mutableMapOf<Pair<Int, Int>, Any>()
    val listeners = mutableMapOf<Int, CarPropertySource.PropertyListener>()
    var connected = true

    fun set(prop: Int, value: Any, area: Int = 0) {
        values[prop to area] = value
    }

    private fun get(prop: Int, area: Int): Any? = values[prop to area] ?: values[prop to -1]

    override var isReady: Boolean = false
        private set

    override fun connect(): Boolean {
        isReady = connected
        return connected
    }

    override fun readInt(prop: Int, area: Int): Int? = (get(prop, area) as? Number)?.toInt()
    override fun readFloat(prop: Int, area: Int): Float? = (get(prop, area) as? Number)?.toFloat()
    override fun readBoolean(prop: Int, area: Int): Boolean? = get(prop, area) as? Boolean

    override fun listAll(): List<RawProperty> = values.entries
        .sortedWith(compareBy({ it.key.first }, { it.key.second }))
        .map { (k, v) -> RawProperty(k.first, maxOf(0, k.second), v.javaClass.simpleName, v) }

    override fun watch(prop: Int, listener: CarPropertySource.PropertyListener): Boolean {
        listeners[prop] = listener
        return true
    }

    /** Process restart: the new process must connect and watch again. */
    fun reset() {
        listeners.clear()
        isReady = false
    }

    /** Fires a change event like the car service would. */
    fun emit(prop: Int, value: Any, area: Int = 0) {
        set(prop, value, area)
        listeners[prop]?.onChange(area, value)
    }
}
