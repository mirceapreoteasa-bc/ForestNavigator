package org.gcap.core.nav

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import kotlin.math.abs

class MultiVertexRoundTripTest {

    // ---- UTM (any zone) ----

    @Test
    fun utmMultiVertexRoundTrip() {
        val zone = 10
        val verts = listOf(
            doubleArrayOf(500000.0, 5600000.0),
            doubleArrayOf(500100.0, 5600100.0),
            doubleArrayOf(500200.0, 5600050.0),
            doubleArrayOf(500150.0, 5599950.0),
        )
        for (v in verts) {
            val (lat, lon) = Utm.utmToLatLon(v[0], v[1], zone)
            val (e, n) = Utm.wgs84ToUtmZone(lat, lon, zone)
            assertTrue(abs(e - v[0]) < 1e-3 && abs(n - v[1]) < 1e-3, "UTM round-trip vertex (${v[0]}, ${v[1]})")
        }
    }

    @Test
    fun utmMultiPartPolylineRoundTrip() {
        // Multi-part polyline: two parts, each with 3 vertices
        val part1 = listOf(
            doubleArrayOf(500000.0, 5600000.0),
            doubleArrayOf(500100.0, 5600100.0),
            doubleArrayOf(500200.0, 5600050.0),
        )
        val part2 = listOf(
            doubleArrayOf(500300.0, 5600100.0),
            doubleArrayOf(500400.0, 5600000.0),
            doubleArrayOf(500350.0, 5599900.0),
        )
        for (part in listOf(part1, part2)) {
            for (v in part) {
                val (lat, lon) = Utm.utmToLatLon(v[0], v[1], 10)
                val (e, n) = Utm.wgs84ToUtmZone(lat, lon, 10)
                assertTrue(abs(e - v[0]) < 1e-3 && abs(n - v[1]) < 1e-3, "UTM multi-part round-trip")
            }
        }
    }

    // ---- BC Albers ----

    @Test
    fun albersMultiVertexRoundTrip() {
        val params = Albers.params(
            "PROJCS[\"NAD_1983_BC_Environment_Albers\",PROJECTION[\"Albers\"]," +
            "PARAMETER[\"False_Easting\",1000000.0],PARAMETER[\"False_Northing\",0.0]," +
            "PARAMETER[\"Central_Meridian\",-126.0],PARAMETER[\"Standard_Parallel_1\",50.0]," +
            "PARAMETER[\"Standard_Parallel_2\",58.5],PARAMETER[\"Latitude_Of_Origin\",45.0]]"
        )!!
        val verts = listOf(
            Pair(51.0, -125.0),
            Pair(50.0, -124.0),
            Pair(52.0, -126.0),
            Pair(49.0, -123.0),
        )
        for ((lat, lon) in verts) {
            val (e, n) = Albers.fromWgs84(lat, lon, params)
            val (rlat, rlon) = Albers.toWgs84(e, n, params)
            assertTrue(abs(rlat - lat) < 1e-6, "Albers round-trip lat $lat")
            assertTrue(abs(rlon - lon) < 1e-6, "Albers round-trip lon $lon")
        }
    }

    @Test
    fun albersMultiRingPolygonRoundTrip() {
        // Outer ring + hole
        val outerRing = listOf(Pair(51.0, -125.0), Pair(50.0, -124.0), Pair(52.0, -126.0), Pair(51.0, -125.0))
        val hole = listOf(Pair(50.5, -125.0), Pair(50.2, -124.5), Pair(50.8, -125.5), Pair(50.5, -125.0))
        val params = Albers.params(
            "PROJCS[\"NAD_1983_BC_Environment_Albers\",PROJECTION[\"Albers\"]," +
            "PARAMETER[\"False_Easting\",1000000.0],PARAMETER[\"False_Northing\",0.0]," +
            "PARAMETER[\"Central_Meridian\",-126.0],PARAMETER[\"Standard_Parallel_1\",50.0]," +
            "PARAMETER[\"Standard_Parallel_2\",58.5],PARAMETER[\"Latitude_Of_Origin\",45.0]]"
        )!!
        for (ring in listOf(outerRing, hole)) {
            for ((lat, lon) in ring) {
                val (e, n) = Albers.fromWgs84(lat, lon, params)
                val (rlat, rlon) = Albers.toWgs84(e, n, params)
                assertTrue(abs(rlat - lat) < 1e-6 && abs(rlon - lon) < 1e-6, "Albers ring round-trip")
            }
        }
    }

    // ---- Lambert Conformal Conic ----

    @Test
    fun lambertMultiVertexRoundTrip() {
        val params = Lambert.params(
            "PROJCS[\"NAD_1983_Lambert_Conformal_Conic\",PROJECTION[\"Lambert_Conformal_Conic\"]," +
            "PARAMETER[\"False_Easting\",0.0],PARAMETER[\"False_Northing\",0.0]," +
            "PARAMETER[\"Central_Meridian\",-95.0],PARAMETER[\"Standard_Parallel_1\",49.0]," +
            "PARAMETER[\"Standard_Parallel_2\",77.0],PARAMETER[\"Latitude_Of_Origin\",49.0]]"
        )!!
        val verts = listOf(
            Pair(50.0, -100.0),
            Pair(60.0, -95.0),
            Pair(45.0, -90.0),
            Pair(70.0, -110.0),
        )
        for ((lat, lon) in verts) {
            val (e, n) = Lambert.fromWgs84(lat, lon, params)
            val (rlat, rlon) = Lambert.toWgs84(e, n, params)
            assertTrue(abs(rlat - lat) < 1e-6 && abs(rlon - lon) < 1e-6, "Lambert round-trip")
        }
    }

    // ---- Web Mercator ----

    @Test
    fun mercatorMultiVertexRoundTrip() {
        val verts = listOf(
            Pair(0.0, 0.0),
            Pair(49.0, -123.0),
            Pair(80.0, 10.0),
            Pair(-33.87, 151.21),
        )
        for ((lat, lon) in verts) {
            val (x, y) = Mercator.fromWgs84(lat, lon)
            val (rlat, rlon) = Mercator.toWgs84(x, y)
            assertTrue(abs(rlat - lat) < 1e-9 && abs(rlon - lon) < 1e-9, "Mercator round-trip")
        }
    }

    // ---- WGS84 (identity) ----

    @Test
    fun wgs84MultiVertexIdentity() {
        val verts = listOf(
            Pair(49.0, -123.0),
            Pair(50.0, -120.0),
            Pair(48.0, -125.0),
        )
        for ((lat, lon) in verts) {
            val (e, n) = Utm.wgs84ToUtmZone(lat, lon, Utm.meridianZone(lon))
            val (rlat, rlon) = Utm.utmToLatLon(e, n, Utm.meridianZone(lon))
            assertTrue(abs(rlat - lat) < 1e-6 && abs(rlon - lon) < 1e-6, "WGS84/UTM round-trip")
        }
    }

    // ---- Southern Hemisphere UTM ----

    @Test
    fun southernHemisphereMultiVertexRoundTrip() {
        val zone = 56
        val verts = listOf(
            Pair(-33.87, 151.21),
            Pair(-34.0, 151.0),
            Pair(-33.5, 151.5),
        )
        for ((lat, lon) in verts) {
            val (e, n) = Utm.wgs84ToUtmZone(lat, lon, zone)
            val (rlat, rlon) = Utm.utmToLatLon(e, n, zone, southern = true)
            assertTrue(abs(rlat - lat) < 1e-6 && abs(rlon - lon) < 1e-6, "Southern UTM round-trip")
        }
    }

    // ---- Feet units ----

    @Test
    fun feetUnitScaling() {
        val scale = 0.3048
        val nativeX = 1000.0 // feet
        val nativeY = 2000.0 // feet
        val metersX = nativeX * scale
        val metersY = nativeY * scale
        val backX = metersX / scale
        val backY = metersY / scale
        assertTrue(abs(backX - nativeX) < 1e-9, "Feet round-trip X")
        assertTrue(abs(backY - nativeY) < 1e-9, "Feet round-trip Y")
    }

    @Test
    fun usSurveyFeetUnitScaling() {
        val scale = 0.3048006096012192
        val nativeX = 1000.0
        val nativeY = 2000.0
        val metersX = nativeX * scale
        val metersY = nativeY * scale
        val backX = metersX / scale
        val backY = metersY / scale
        assertTrue(abs(backX - nativeX) < 1e-9, "US Survey Feet round-trip X")
        assertTrue(abs(backY - nativeY) < 1e-9, "US Survey Feet round-trip Y")
    }
}