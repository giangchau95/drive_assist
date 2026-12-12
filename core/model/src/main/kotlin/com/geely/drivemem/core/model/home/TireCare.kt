package com.geely.drivemem.core.model.home

/** The four wheels, with their VHAL area ids (VehicleAreaWheel). */
enum class Wheel(val area: Int) {
    FrontLeft(0x1),
    FrontRight(0x2),
    RearLeft(0x4),
    RearRight(0x8),
}

/** One tyre as the car reports it: pressure in kPa, temperature in °C; null when not reported. */
data class TireReading(val wheel: Wheel, val kpa: Double?, val tempC: Double? = null) {
    val bar: Double? get() = kpa?.let { it / 100.0 }
}

/** What the user sets for the Tyres & service card. Stored in prefs. */
data class TireCareSettings(
    /** Below this pressure a tyre counts as low (bar). */
    val lowBar: Double = DEFAULT_LOW_BAR,
    /** Service every this many km (0 = no km goal). */
    val serviceIntervalKm: Int = DEFAULT_INTERVAL_KM,
    /** Service every this many months (0 = no time goal). */
    val serviceIntervalMonths: Int = DEFAULT_INTERVAL_MONTHS,
    /** Odometer at the last service; null when never set. */
    val lastServiceOdoKm: Double? = null,
    /** Wall time of the last service; null when never set. */
    val lastServiceMs: Long? = null,
) {
    companion object {
        const val DEFAULT_LOW_BAR = 2.2
        const val DEFAULT_INTERVAL_KM = 10_000
        const val DEFAULT_INTERVAL_MONTHS = 12
    }
}

/** Where the next service stands. Pure, so it can be unit-tested. */
data class ServiceStatus(
    /** Km left to the km goal (negative = overdue); null when it cannot be told. */
    val kmLeft: Double?,
    /** Days left to the time goal (negative = overdue); null when it cannot be told. */
    val daysLeft: Long?,
) {
    enum class Level { NotSet, Ok, Soon, Due }

    val level: Level
        get() = when {
            kmLeft == null && daysLeft == null -> Level.NotSet
            (kmLeft != null && kmLeft <= 0) || (daysLeft != null && daysLeft <= 0) -> Level.Due
            (kmLeft != null && kmLeft <= SOON_KM) || (daysLeft != null && daysLeft <= SOON_DAYS) -> Level.Soon
            else -> Level.Ok
        }

    companion object {
        const val SOON_KM = 500.0
        const val SOON_DAYS = 14L
        private const val DAY_MS = 86_400_000L

        fun of(s: TireCareSettings, odoKm: Double?, nowMs: Long): ServiceStatus {
            val kmLeft = if (s.serviceIntervalKm > 0 && s.lastServiceOdoKm != null && odoKm != null) {
                s.lastServiceOdoKm + s.serviceIntervalKm - odoKm
            } else null
            val daysLeft = if (s.serviceIntervalMonths > 0 && s.lastServiceMs != null && s.lastServiceMs > 0) {
                val due = java.util.Calendar.getInstance().apply {
                    timeInMillis = s.lastServiceMs
                    add(java.util.Calendar.MONTH, s.serviceIntervalMonths)
                }.timeInMillis
                Math.floorDiv(due - nowMs, DAY_MS)
            } else null
            return ServiceStatus(kmLeft, daysLeft)
        }
    }
}

/** Cards of the Home screen that can be moved. Keys are stored in prefs: never rename them. */
enum class HomeCard(val key: String) {
    Weather("weather"),
    DriveBattery("drive"),
    Volume("volume"),
    Today("today"),
    Month("month"),
    /** Tyres & service: no longer on Home (the person dropped it); key kept so old prefs parse. */
    Tires("tires"),
    FullCharge("full"),
    /** Power: removed from Home (the car's standard ids hold stub values). */
    Power("power"),
    /** Doors card (1.8.11 only, removed at the person's request); key kept so old prefs parse. */
    Status("status"),
    LastTrip("trip"),
    /** Trip A / Trip B meters (replaces Last trip on Home since 1.8.12). */
    TripMeter("tripab");

    companion object {
        fun fromKey(k: String): HomeCard? = entries.firstOrNull { it.key == k }
    }
}

/** Order of the two card rows of Home. Each card stays in its own row (the rows differ in height). */
data class HomeLayout(
    val top: List<HomeCard> = DEFAULT_TOP,
    val stats: List<HomeCard> = DEFAULT_STATS,
) {
    /** Moves [card] by [delta] places inside its row (clamped). */
    fun move(card: HomeCard, delta: Int): HomeLayout {
        fun List<HomeCard>.shift(): List<HomeCard> {
            val i = indexOf(card)
            if (i < 0) return this
            val j = (i + delta).coerceIn(0, size - 1)
            if (i == j) return this
            return toMutableList().apply { add(j, removeAt(i)) }
        }
        return copy(top = top.shift(), stats = stats.shift())
    }

    companion object {
        /** Weather moved to a header chip (1.8.12); its key stays so old prefs parse. */
        val DEFAULT_TOP = listOf(HomeCard.DriveBattery, HomeCard.Volume)
        val DEFAULT_STATS = listOf(HomeCard.Today, HomeCard.Month, HomeCard.TripMeter, HomeCard.FullCharge)

        /**
         * Stored keys back to a row: unknown keys dropped; a missing card (new in this version) goes
         * right after the card it follows in the default order, or first.
         */
        fun parseRow(stored: String?, defaults: List<HomeCard>): List<HomeCard> {
            val row = stored.orEmpty().split(',').mapNotNull { HomeCard.fromKey(it.trim()) }.filter { it in defaults }.distinct().toMutableList()
            defaults.forEachIndexed { i, card ->
                if (card in row) return@forEachIndexed
                val before = defaults.take(i).lastOrNull { it in row }
                row.add(if (before == null) 0 else row.indexOf(before) + 1, card)
            }
            return row
        }
    }
}
