package com.geely.drivemem.core.model.energy

/** One telemetry_sample row as charging math needs it (null = NULL column). */
data class ChargeSample(val tsMs: Long, val chargeA: Float?, val chargeV: Float?, val batteryPct: Int?)

/** Result of [ChargeReplay.replay]. */
data class ChargeReplayResult(val wh: Double, val samples: Int, val maxChargeV: Double, val socEnd: Int)

/** Charge energy integration over stored samples. Port of ChargeSession.replayTelemetry. */
object ChargeReplay {
    /** Energy fed after the battery has shown 100 % for this long is not counted. */
    const val FULL_TAIL_MS = 600_000L

    fun replay(
        rows: List<ChargeSample>,
        whAccum: Double,
        sampleCount: Int,
        maxChargeV: Double,
        socEnd: Int,
        dropFullTail: Boolean = true,
    ): ChargeReplayResult {
        var maxV = maxChargeV
        var soc = socEnd
        var samples = 0
        var wh = 0.0
        var fullSince = -1L
        var previousTs = -1L
        for (row in rows) {
            val ts = row.tsMs
            if (row.batteryPct != null) {
                soc = row.batteryPct
                if (soc < 100) fullSince = -1 else if (fullSince < 0) fullSince = ts
            }
            val inFullTail = dropFullTail && fullSince >= 0 && ts - fullSince > FULL_TAIL_MS
            val v = row.chargeV
            val a = row.chargeA
            if (v != null && v > 0f && (maxV.isNaN() || v > maxV)) maxV = v.toDouble()
            if (a != null && v != null && a > 0f && previousTs > 0 && !inFullTail) {
                val hours = (ts - previousTs) / 3_600_000.0
                if (hours > 0.0 && hours < 1.0) {
                    wh += (a * v).toDouble() * hours
                    samples++
                }
            }
            previousTs = ts
        }
        return ChargeReplayResult(maxOf(whAccum, wh), maxOf(sampleCount, samples), maxV, soc)
    }

    /** Wh that the old code counted after the battery had been full for [FULL_TAIL_MS] (car.db v25 repair). */
    fun frozenFullTailWh(rows: List<ChargeSample>): Double =
        replay(rows, 0.0, 0, Double.NaN, -1, dropFullTail = false).wh -
            replay(rows, 0.0, 0, Double.NaN, -1, dropFullTail = true).wh
}
