package org.gcap.core.nav

import kotlin.math.atan
import kotlin.math.sin
import kotlin.math.tan

/**
 * Turning a phone's compass reading into a bearing on the map.
 *
 * The phone measures from magnetic north; the map is a UTM grid. Two corrections separate them: the magnetic
 * declination (about 16 degrees east around Vancouver, which is the bulk of it) and the grid convergence, the angle
 * between true north and grid north (under a degree inside a zone at these latitudes). GPS course is already a grid
 * bearing, because it is worked out from UTM positions, so after this the compass and the course agree.
 */
object CompassMath {

    /**
     * Android's `SensorManager.getOrientation` azimuth, in radians, as a clockwise bearing in degrees. It is already
     * clockwise (east is +pi/2); negating it, as an earlier version did, mirrored the map left for right.
     */
    fun azimuthToBearing(azimuthRad: Double): Double = MapTransform.normaliseBearing(Math.toDegrees(azimuthRad))

    /**
     * Grid convergence in degrees: how far grid north lies clockwise of true north. Positive east of the zone's
     * central meridian in the northern hemisphere.
     */
    fun gridConvergenceDeg(latDeg: Double, lonDeg: Double, zone: Int): Double {
        val centralMeridian = zone * 6.0 - 183.0
        val dLon = Math.toRadians(lonDeg - centralMeridian)
        return Math.toDegrees(atan(tan(dLon) * sin(Math.toRadians(latDeg))))
    }

    /** A magnetic bearing as a grid bearing. [declinationDeg] is positive when magnetic north is east of true north. */
    fun magneticToGrid(magneticDeg: Double, declinationDeg: Double, convergenceDeg: Double): Double =
        MapTransform.normaliseBearing(magneticDeg + declinationDeg - convergenceDeg)
}
