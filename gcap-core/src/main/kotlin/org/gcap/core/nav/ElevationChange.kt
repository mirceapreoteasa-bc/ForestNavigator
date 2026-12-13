package org.gcap.core.nav

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "going up 40 m" / "going down 40 m" between where you are and where you are going.
 *
 * Phone GPS height is only good to about ±10-20 m, so a smaller difference than [LEVEL_BELOW_M] is not reported at all:
 * a message that flips between up and down while standing still is worse than none. Nothing is said either when
 * either height is unknown; a made-up height would be read as fact.
 */
object ElevationChange {
    const val LEVEL_BELOW_M = 25.0

    fun describe(currentZ: Double?, destinationZ: Double?, levelBelowM: Double = LEVEL_BELOW_M): String? {
        if (currentZ == null || destinationZ == null) return null
        if (!currentZ.isFinite() || !destinationZ.isFinite()) return null
        val diff = destinationZ - currentZ
        if (abs(diff) < levelBelowM) return null
        val metres = abs(diff).roundToInt()
        return if (diff > 0) "going up $metres m" else "going down $metres m"
    }
}
