package org.gcap.core.nav

import kotlin.math.abs
import kotlin.math.roundToInt

/** How far to turn, to the right (+) or the left (-), to go from the way you are moving to the way you want to go. */
object BearingAdjust {

    /** Signed turn in degrees, -180..180; positive is clockwise (right). */
    fun delta(movementDeg: Double, destinationDeg: Double): Double {
        var d = (destinationDeg - movementDeg) % 360.0
        if (d > 180.0) d -= 360.0
        if (d <= -180.0) d += 360.0
        return d
    }

    /**
     * "Adjust bearing: +12°" (turn right) or "-12°" (turn left), or null when either bearing is unknown.
     * [fromCompass] marks a heading taken from the phone's compass, because it is only as good as the compass.
     */
    fun describe(movementDeg: Double?, destinationDeg: Double?, fromCompass: Boolean = false): String? {
        if (movementDeg == null || destinationDeg == null) return null
        if (!movementDeg.isFinite() || !destinationDeg.isFinite()) return null
        val d = delta(movementDeg, destinationDeg).roundToInt()
        val text = when {
            d > 0 -> "+$d°"
            d < 0 -> "-${abs(d)}°"
            else -> "0°"
        }
        return "Adjust bearing: $text" + if (fromCompass) " (compass)" else ""
    }
}
