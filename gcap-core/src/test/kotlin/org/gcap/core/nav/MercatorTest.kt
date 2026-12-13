package org.gcap.core.nav

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import kotlin.math.abs

class MercatorTest {

    @Test
    fun roundTripEquator() {
        val lat = 0.0; val lon = 0.0
        val (x, y) = Mercator.fromWgs84(lat, lon)
        val (rlat, rlon) = Mercator.toWgs84(x, y)
        assertTrue(abs(rlat - lat) < 1e-9)
        assertTrue(abs(rlon - lon) < 1e-9)
    }

    @Test
    fun roundTripMidLatitude() {
        val lat = 49.0; val lon = -123.0
        val (x, y) = Mercator.fromWgs84(lat, lon)
        val (rlat, rlon) = Mercator.toWgs84(x, y)
        assertTrue(abs(rlat - lat) < 1e-9)
        assertTrue(abs(rlon - lon) < 1e-9)
    }

    @Test
    fun roundTripHighLatitude() {
        val lat = 80.0; val lon = 10.0
        val (x, y) = Mercator.fromWgs84(lat, lon)
        val (rlat, rlon) = Mercator.toWgs84(x, y)
        assertTrue(abs(rlat - lat) < 1e-9)
        assertTrue(abs(rlon - lon) < 1e-9)
    }

    @Test
    fun roundTripNegativeLatitude() {
        val lat = -33.87; val lon = 151.21
        val (x, y) = Mercator.fromWgs84(lat, lon)
        val (rlat, rlon) = Mercator.toWgs84(x, y)
        assertTrue(abs(rlat - lat) < 1e-9)
        assertTrue(abs(rlon - lon) < 1e-9)
    }

    @Test
    fun clampsLatitudeAtMax() {
        val (x, y) = Mercator.fromWgs84(90.0, 0.0)
        val (rlat, rlon) = Mercator.toWgs84(x, y)
        assertTrue(rlat <= Mercator.MAX_LAT + 1e-9)
    }

    @Test
    fun clampsLatitudeAtMin() {
        val (x, y) = Mercator.fromWgs84(-90.0, 0.0)
        val (rlat, rlon) = Mercator.toWgs84(x, y)
        assertTrue(rlat >= -Mercator.MAX_LAT - 1e-9)
    }

    @Test
    fun classifyEpsg3857ReturnsMercator() {
        assertEquals(Utm.Crs.MERCATOR, Utm.classifyEpsg(3857)?.kind)
    }

    @Test
    fun classifyMercatorFromPrjText() {
        val prj = "PROJCS[\"WGS_1984_Web_Mercator_Auxiliary_Sphere\",PROJECTION[\"Mercator_Auxiliary_Sphere\"]]"
        assertEquals(Utm.Crs.MERCATOR, Utm.classifyCrs(prj))
    }

    @Test
    fun transverseMercatorNotClassifiedAsMercator() {
        val prj = "PROJCS[\"NAD_1983_UTM_Zone_10N\",PROJECTION[\"Transverse_Mercator\"]]"
        assertEquals(Utm.Crs.UTM_METERS, Utm.classifyCrs(prj))
    }
}