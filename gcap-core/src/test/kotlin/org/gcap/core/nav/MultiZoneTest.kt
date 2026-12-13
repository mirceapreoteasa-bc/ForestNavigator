package org.gcap.core.nav

import org.gcap.core.verify.CrsVerdict
import org.gcap.core.verify.detectCrsConflicts
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import kotlin.math.abs

class MultiZoneTest {

    @Test
    fun zone9to10RoundTrip() {
        val lat = 49.0
        val lon9 = -128.0  // Zone 9
        val lon10 = -124.0 // Zone 10
        val zone9 = Utm.meridianZone(lon9)
        val zone10 = Utm.meridianZone(lon10)
        assertEquals(9, zone9)
        assertEquals(10, zone10)

        // Zone 9 → WGS84 → Zone 10 → WGS84 → Zone 9
        val (e9, n9) = Utm.wgs84ToUtmZone(lat, lon9, zone9)
        val (lat2, lon2) = Utm.utmToLatLon(e9, n9, zone9)
        val (e10, n10) = Utm.wgs84ToUtmZone(lat2, lon2, zone10)
        val (lat3, lon3) = Utm.utmToLatLon(e10, n10, zone10)
        val (e9b, n9b) = Utm.wgs84ToUtmZone(lat3, lon3, zone9)
        assertTrue(abs(e9b - e9) < 1.0, "Zone 9→10→9 easting round-trip")
        assertTrue(abs(n9b - n9) < 1.0, "Zone 9→10→9 northing round-trip")
    }

    @Test
    fun zone10to11RoundTrip() {
        val lat = 50.0
        val lon10 = -122.0 // Zone 10
        val lon11 = -118.0 // Zone 11
        val zone10 = Utm.meridianZone(lon10)
        val zone11 = Utm.meridianZone(lon11)
        assertEquals(10, zone10)
        assertEquals(11, zone11)

        val (e10, n10) = Utm.wgs84ToUtmZone(lat, lon10, zone10)
        val (rlat10, rlon10) = Utm.utmToLatLon(e10, n10, zone10)
        assertTrue(abs(rlat10 - lat) < 1e-6 && abs(rlon10 - lon10) < 1e-6, "Zone 10 round-trip")

        val (e11, n11) = Utm.wgs84ToUtmZone(lat, lon11, zone11)
        val (rlat11, rlon11) = Utm.utmToLatLon(e11, n11, zone11)
        assertTrue(abs(rlat11 - lat) < 1e-6 && abs(rlon11 - lon11) < 1e-6, "Zone 11 round-trip")
    }

    @Test
    fun adjacentZones9and10ProduceInfo() {
        val layers = listOf(
            "zone9.shp" to CrsVerdict("UTM", 9),
            "zone10.shp" to CrsVerdict("UTM", 10),
        )
        val conflicts = detectCrsConflicts(layers)
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].isInfo, "Should be informational")
        assertTrue(conflicts[0].message.startsWith("INFO:"))
    }

    @Test
    fun adjacentZones10and11ProduceInfo() {
        val layers = listOf(
            "z10.shp" to CrsVerdict("UTM", 10),
            "z11.shp" to CrsVerdict("UTM", 11),
        )
        val conflicts = detectCrsConflicts(layers)
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].isInfo, "Should be informational")
    }

    @Test
    fun nonAdjacentZonesProduceHardConflict() {
        val layers = listOf(
            "z9.shp" to CrsVerdict("UTM", 9),
            "z11.shp" to CrsVerdict("UTM", 11),
        )
        val conflicts = detectCrsConflicts(layers)
        assertEquals(1, conflicts.size)
        assertTrue(!conflicts[0].isInfo, "Should be hard conflict")
    }

    @Test
    fun sameZoneNoConflict() {
        val layers = listOf(
            "a.shp" to CrsVerdict("UTM", 10),
            "b.shp" to CrsVerdict("UTM", 10),
        )
        val conflicts = detectCrsConflicts(layers)
        assertTrue(conflicts.isEmpty())
    }
}