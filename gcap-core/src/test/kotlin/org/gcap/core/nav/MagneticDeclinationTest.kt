package org.gcap.core.nav

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import kotlin.math.abs

class MagneticDeclinationTest {

    @Test
    fun trueToMagneticEast() {
        // BC: +16° E declination. True 90° → Magnetic 74°
        val mag = Geodesy.trueToMagnetic(90.0, 16.0)
        assertEquals(74.0, mag, 1e-9)
    }

    @Test
    fun magneticToTrueEast() {
        val true_ = Geodesy.magneticToTrue(74.0, 16.0)
        assertEquals(90.0, true_, 1e-9)
    }

    @Test
    fun trueToMagneticWest() {
        // West declination: -10°. True 90° → Magnetic 100°
        val mag = Geodesy.trueToMagnetic(90.0, -10.0)
        assertEquals(100.0, mag, 1e-9)
    }

    @Test
    fun magneticToTrueWest() {
        val true_ = Geodesy.magneticToTrue(100.0, -10.0)
        assertEquals(90.0, true_, 1e-9)
    }

    @Test
    fun wrapAround0to360() {
        // True 5° with +16° E → Magnetic -11° → 349°
        val mag = Geodesy.trueToMagnetic(5.0, 16.0)
        assertEquals(349.0, mag, 1e-9)
        // Round-trip
        val true_ = Geodesy.magneticToTrue(mag, 16.0)
        assertEquals(5.0, true_, 1e-9)
    }

    @Test
    fun wrapAround360to0() {
        // True 355° with +16° E → Magnetic 339°
        val mag = Geodesy.trueToMagnetic(355.0, 16.0)
        assertEquals(339.0, mag, 1e-9)
        val true_ = Geodesy.magneticToTrue(mag, 16.0)
        assertEquals(355.0, true_, 1e-9)
    }

    @Test
    fun zeroDeclination() {
        val mag = Geodesy.trueToMagnetic(45.0, 0.0)
        assertEquals(45.0, mag, 1e-9)
        val true_ = Geodesy.magneticToTrue(45.0, 0.0)
        assertEquals(45.0, true_, 1e-9)
    }

    @Test
    fun bcDeclinationEstimate() {
        // BC: ~+16° E
        val dec = Geodesy.estimateDeclination(49.0, -123.0)
        // Rough estimate should be in the ballpark
        assertTrue(dec > 0, "Declination should be positive for BC")
    }

    @Test
    fun roundTripMultiple() {
        for (bearing in listOf(0.0, 45.0, 90.0, 180.0, 270.0, 359.0)) {
            for (dec in listOf(-20.0, -10.0, 0.0, 10.0, 16.0, 20.0)) {
                val mag = Geodesy.trueToMagnetic(bearing, dec)
                val true_ = Geodesy.magneticToTrue(mag, dec)
                assertEquals(bearing, true_, 1e-9, "Round-trip failed for bearing=$bearing dec=$dec")
            }
        }
    }
}