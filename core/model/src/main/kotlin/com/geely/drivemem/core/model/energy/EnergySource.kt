package com.geely.drivemem.core.model.energy

/** Where an energy figure came from. Names are stored in daily_stat.energy_source: never rename. */
enum class EnergySource {
    MEASURED,
    MIXED,
    ESTIMATED,
    NO_DATA,
    ;

    companion object {
        fun resolve(measuredSamples: Long, estimatedSamples: Long): EnergySource = when {
            measuredSamples <= 0 && estimatedSamples <= 0 -> NO_DATA
            estimatedSamples <= 0 -> MEASURED
            measuredSamples <= 0 -> ESTIMATED
            else -> MIXED
        }

        fun combine(sources: List<EnergySource>): EnergySource {
            val mixed = sources.any { it == MIXED }
            val measured = sources.any { it == MEASURED }
            val estimated = sources.any { it == ESTIMATED }
            return when {
                mixed || (measured && estimated) -> MIXED
                measured -> MEASURED
                estimated -> ESTIMATED
                else -> NO_DATA
            }
        }
    }
}
