package org.gcap.core.nav

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import kotlin.math.abs

class SouthernHemisphereUtmTest {

    @Test
    fun wgs84ToUtmSouthernHemisphere() {
        val (e, n) = Utm.wgs84ToUtmZone(-33.8688, 151.2093, 56)
        assertTrue(abs(e - 334000.0) < 1000, "Easting should be ~334000")
        assertTrue(n > 6_000_000.0 && n < 7_000_000.0, "Northing should be ~6,250,000 (southern, +10M)")
    }

    @Test
    fun utmToLatLonSouthernHemisphere() {
        val (lat, lon) = Utm.utmToLatLon(334000.0, 6250000.0, 56, southern = true)
        assertTrue(abs(lat - (-33.9)) < 0.5, "Lat should be ~-33.9")
        assertTrue(abs(lon - 151.2) < 0.5, "Lon should be ~151.2")
    }

    @Test
    fun roundTripSouthernHemisphere() {
        val lat = -33.8688
        val lon = 151.2093
        val zone = Utm.meridianZone(lon)
        val (e, n) = Utm.wgs84ToUtmZone(lat, lon, zone)
        val (rlat, rlon) = Utm.utmToLatLon(e, n, zone, southern = true)
        assertTrue(abs(rlat - lat) < 1e-6, "Lat round-trip")
        assertTrue(abs(rlon - lon) < 1e-6, "Lon round-trip")
    }

    @Test
    fun roundTripNearEquatorSouthern() {
        val lat = -1.0
        val lon = 100.0
        val zone = Utm.meridianZone(lon)
        val (e, n) = Utm.wgs84ToUtmZone(lat, lon, zone)
        val (rlat, rlon) = Utm.utmToLatLon(e, n, zone, southern = true)
        assertTrue(abs(rlat - lat) < 1e-6, "Lat round-trip near equator")
        assertTrue(abs(rlon - lon) < 1e-6, "Lon round-trip near equator")
    }

    @Test
    fun roundTripNorthernStillWorks() {
        val lat = 49.0
        val lon = -123.0
        val zone = Utm.meridianZone(lon)
        val (e, n) = Utm.wgs84ToUtmZone(lat, lon, zone)
        val (rlat, rlon) = Utm.utmToLatLon(e, n, zone, southern = false)
        assertTrue(abs(rlat - lat) < 1e-6, "Lat round-trip northern")
        assertTrue(abs(rlon - lon) < 1e-6, "Lon round-trip northern")
    }

    @Test
    fun backwardCompatDefaultSouthern() {
        // Default southern=false should work for northern hemisphere
        val (lat, lon) = Utm.utmToLatLon(500000.0, 5600000.0, 10)
        assertTrue(abs(lat - 50.55) < 1.0, "Lat should be ~50")
    }

    @Test
    fun isSouthernFromPrjZoneName() {
        val prjS = "PROJCS[\"WGS_1984_UTM_Zone_56S\",GEOGCS[\"GCS_WGS_1984\"]]"
        assertTrue(Utm.isSouthernHemisphere(prjS))
        val prjN = "PROJCS[\"WGS_1984_UTM_Zone_10N\",GEOGCS[\"GCS_WGS_1984\"]]"
        assertTrue(!Utm.isSouthernHemisphere(prjN))
    }

    @Test
    fun isSouthernFromFalseNorthing() {
        val prj = "PROJCS[\"WGS_1984_UTM_Zone_56S\",PARAMETER[\"False_Northing\",10000000.0]]"
        assertTrue(Utm.isSouthernHemisphere(prj))
    }

    @Test
    fun classifySouthernFromEpsg() {
        val lc = Utm.classifyEpsg(32756)
        assertEquals(Utm.Crs.UTM_METERS, lc?.kind)
        assertEquals(56, lc?.utmZone)
        assertEquals(true, lc?.southern)
    }

    @Test
    fun classifyNorthernFromEpsg() {
        val lc = Utm.classifyEpsg(32610)
        assertEquals(Utm.Crs.UTM_METERS, lc?.kind)
        assertEquals(10, lc?.utmZone)
        assertEquals(false, lc?.southern)
    }
}