package com.geely.drivemem.core.engine.state

import android.content.ContentValues
import android.util.Log
import com.geely.drivemem.core.database.CarDb
import com.geely.drivemem.core.database.CarDbWriter
import com.geely.drivemem.core.engine.car.EngineClock
import javax.inject.Inject
import javax.inject.Singleton

/** One park_session row per stay in P (written when the car leaves P). Port of state/ParkSession. */
@Singleton
class ParkSession @Inject constructor(
    private val db: CarDb,
    private val writer: CarDbWriter,
    private val clock: EngineClock,
    private val carState: CarState,
) {
    private var subscribed = false
    private var startMs = 0L
    private var startSampleId = -1L

    fun start() {
        if (subscribed) return
        subscribed = true
        carState.addListener(::onParkedChange)
    }

    fun onParkedChange(parked: Boolean) {
        if (parked) {
            startMs = clock.wallMs()
            startSampleId = db.latestSampleId()
            return
        }
        if (startSampleId < 0) return
        val values = ContentValues().apply {
            put("start_ms", startMs)
            put("end_ms", clock.wallMs())
            put("start_sample_id", startSampleId)
            put("end_sample_id", db.latestSampleId())
        }
        writer.write {
            try {
                db.db().insert("park_session", null, values)
            } catch (t: Throwable) {
                Log.w("DriveMem", "parksession: $t")
            }
        }
    }
}
