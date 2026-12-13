package org.forestnav.app.map

import org.gcap.core.nav.Utm
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class TrackZoneBoundaryTest {

    @Test
    fun trackAcrossZone9to10Boundary() {
        // Simulate a track crossing from Zone 9 to Zone 10 at -126°
        // All fixes should be projected to working zone 10
        val workingZone = 10
        val recorder = TrackRecorder(zone = workingZone, maxJumpM = 500000.0)

        // Zone 9 point: -128° lon
        val lat1 = 49.0
        val lon1 = -128.0
        val (e1, n1) = Utm.wgs84ToUtmZone(lat1, lon1, workingZone)
        recorder.start()
        recorder.addFix(e1, n1, 1000L)

        // Zone 10 point: -124° lon
        val lat2 = 49.0
        val lon2 = -124.0
        val (e2, n2) = Utm.wgs84ToUtmZone(lat2, lon2, workingZone)
        recorder.addFix(e2, n2, 12000L)

        assertEquals(2, recorder.count)
        // Both points should be in working zone 10
        val pts = recorder.points
        // Verify no coordinate jumps (distance should be reasonable)
        val dist = TrackRecorder.distance(pts[0], pts[1][0], pts[1][1])
        assertTrue("Distance should be reasonable (not a jump)", dist < 500000.0)
    }

    @Test
    fun trackAcrossZone10to11Boundary() {
        val workingZone = 10
        val recorder = TrackRecorder(zone = workingZone, maxJumpM = 500000.0)

        val lat1 = 50.0
        val lon1 = -122.0
        val (e1, n1) = Utm.wgs84ToUtmZone(lat1, lon1, workingZone)
        recorder.start()
        recorder.addFix(e1, n1, 1000L)

        val lat2 = 50.0
        val lon2 = -118.0
        val (e2, n2) = Utm.wgs84ToUtmZone(lat2, lon2, workingZone)
        recorder.addFix(e2, n2, 12000L)

        assertEquals(2, recorder.count)
        val pts = recorder.points
        val dist = TrackRecorder.distance(pts[0], pts[1][0], pts[1][1])
        assertTrue("Distance should be reasonable", dist < 500000.0)
    }

    @Test
    fun trackGpxExportSouthernHemisphere() {
        val zone = 56
        val recorder = TrackRecorder(zone = zone, southern = true)
        val (e1, n1) = Utm.wgs84ToUtmZone(-33.87, 151.21, zone)
        recorder.start()
        recorder.addFix(e1, n1, 1000L)
        val (e2, n2) = Utm.wgs84ToUtmZone(-33.9, 151.25, zone)
        recorder.addFix(e2, n2, 12000L)

        val gpx = recorder.gpx("test_track")
        val gpxStr = String(gpx)
        assertTrue("GPX should contain trkpt", gpxStr.contains("trkpt"))
        // Should produce negative latitude (southern hemisphere)
        assertTrue("GPX should have negative lat", gpxStr.contains("lat=\"-"))
    }

    @Test
    fun trackLengthAccumulation() {
        val workingZone = 10
        val recorder = TrackRecorder(zone = workingZone, minDistanceM = 1.0, intervalSec = 1, maxJumpM = 10000.0)
        val pts = listOf(
            Pair(49.0, -123.0),
            Pair(49.01, -123.0),
            Pair(49.02, -123.0),
        )
        recorder.start()
        var ms = 1000L
        for ((lat, lon) in pts) {
            val (e, n) = Utm.wgs84ToUtmZone(lat, lon, workingZone)
            recorder.addFix(e, n, ms)
            ms += 2000L
        }
        assertTrue("Length should be positive", recorder.lengthM() > 0)
        assertEquals(3, recorder.count)
    }
}