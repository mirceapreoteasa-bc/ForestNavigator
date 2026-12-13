package org.gcap.core.nav

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class WktPrjTest {

    @Test
    fun toWktUtmNorth() {
        val wkt = Utm.toWkt(Utm.Crs.UTM_METERS, 10, false, 1.0)
        assertTrue(wkt.contains("UTM_Zone_10N"))
        assertTrue(wkt.contains("False_Northing\",0.0") || wkt.contains("False_Northing\",0"))
        assertEquals(Utm.Crs.UTM_METERS, Utm.classifyCrs(wkt))
        assertEquals(10, Utm.classify(wkt).utmZone)
    }

    @Test
    fun toWktUtmSouth() {
        val wkt = Utm.toWkt(Utm.Crs.UTM_METERS, 56, true, 1.0)
        assertTrue(wkt.contains("UTM_Zone_56S"))
        assertEquals(Utm.Crs.UTM_METERS, Utm.classifyCrs(wkt))
        assertEquals(56, Utm.classify(wkt).utmZone)
        assertTrue(Utm.classify(wkt).southern)
    }

    @Test
    fun toWktUtmFeet() {
        val wkt = Utm.toWkt(Utm.Crs.UTM_METERS, 10, false, 0.3048)
        assertTrue(wkt.contains("Foot\",0.3048") || wkt.contains("Foot\",0.3048"))
        assertEquals(0.3048, Utm.detectLinearScale(wkt), 1e-9)
        assertEquals(Utm.Crs.UTM_METERS, Utm.classifyCrs(wkt))
    }

    @Test
    fun toWktWgs84() {
        val wkt = Utm.toWkt(Utm.Crs.WGS84_DEGREES)
        assertTrue(wkt.contains("GCS_WGS_1984"))
        assertEquals(Utm.Crs.WGS84_DEGREES, Utm.classifyCrs(wkt))
    }

    @Test
    fun toWktAlbers() {
        val wkt = Utm.toWkt(Utm.Crs.ALBERS)
        assertTrue(wkt.contains("Albers"))
        assertEquals(Utm.Crs.ALBERS, Utm.classifyCrs(wkt))
    }

    @Test
    fun toWktMercator() {
        val wkt = Utm.toWkt(Utm.Crs.MERCATOR)
        assertTrue(wkt.contains("Mercator"))
        assertEquals(Utm.Crs.MERCATOR, Utm.classifyCrs(wkt))
    }

    @Test
    fun toWktLambert() {
        val wkt = Utm.toWkt(Utm.Crs.LAMBERT)
        assertTrue(wkt.contains("Lambert"))
        assertEquals(Utm.Crs.LAMBERT, Utm.classifyCrs(wkt))
    }

    @Test
    fun toWktLambertPreservesOriginal() {
        val original = "PROJCS[\"Custom Lambert\",PROJECTION[\"Lambert_Conformal_Conic\"]]"
        val wkt = Utm.toWkt(Utm.Crs.LAMBERT, originalPrj = original)
        assertEquals(original, wkt)
    }
}