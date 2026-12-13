package org.forestnav.app.map

import org.gcap.core.nav.Utm
import org.junit.Assert.*
import org.junit.Test

class EpsgParsingTest {

    @Test
    fun zoneFromEpsgHandlesWgs84() {
        for (zone in 1..60) {
            assertEquals(zone, Utm.zoneFromEpsg(32600 + zone))
        }
    }

    @Test
    fun zoneFromEpsgHandlesSouthern() {
        for (zone in 1..60) {
            assertEquals(zone, Utm.zoneFromEpsg(32700 + zone))
        }
    }

    @Test
    fun zoneFromEpsgHandlesNad83() {
        for (zone in 1..60) {
            assertEquals(zone, Utm.zoneFromEpsg(26900 + zone))
        }
    }

    @Test
    fun zoneFromEpsgReturnsNullForNonUtm() {
        assertNull(Utm.zoneFromEpsg(4326))
        assertNull(Utm.zoneFromEpsg(3005))
        assertNull(Utm.zoneFromEpsg(3857))
    }

    @Test
    fun epsgCodeFromTextExtractsCode() {
        assertEquals(4326, Utm.epsgCodeFromText("EPSG:4326"))
        assertEquals(32610, Utm.epsgCodeFromText("EPSG 32610"))
        assertEquals(32610, Utm.epsgCodeFromText("AUTHORITY[\"EPSG\",\"32610\"]"))
        assertEquals(3005, Utm.epsgCodeFromText("EPSG:3005"))
        assertEquals(null, Utm.epsgCodeFromText(null))
        assertEquals(null, Utm.epsgCodeFromText("no epsg here"))
    }

    @Test
    fun classifyEpsgHandlesAllCodes() {
        assertEquals(Utm.LayerCrs(Utm.Crs.WGS84_DEGREES), Utm.classifyEpsg(4326))
        // 3005 → Albers not in ForestNavigator's Crs enum, so classifyEpsg returns null
        // (Albers is handled by keyword in classify())
        assertEquals(Utm.LayerCrs(Utm.Crs.MERCATOR), Utm.classifyEpsg(3857))
        assertEquals(Utm.LayerCrs(Utm.Crs.UTM_METERS, 10), Utm.classifyEpsg(32610))
        assertEquals(Utm.LayerCrs(Utm.Crs.UTM_METERS, 10, true), Utm.classifyEpsg(32710))
        assertEquals(Utm.LayerCrs(Utm.Crs.UTM_METERS, 10), Utm.classifyEpsg(26910))
    }

    @Test
    fun classifyHandlesEpsgInWkt() {
        val wgs84 = "GEOGCS[\"WGS 84\",AUTHORITY[\"EPSG\",\"4326\"]]"
        assertEquals(Utm.Crs.WGS84_DEGREES, Utm.classifyCrs(wgs84))
        val utm = "PROJCS[\"WGS 84 / UTM zone 10N\",AUTHORITY[\"EPSG\",\"32610\"]]"
        assertEquals(Utm.Crs.UTM_METERS, Utm.classifyCrs(utm))
    }

    @Test
    fun classifyHandlesEpsg3005() {
        val prj = "PROJCS[\"BC Albers\",AUTHORITY[\"EPSG\",\"3005\"]]"
        assertEquals(Utm.Crs.ALBERS, Utm.classifyCrs(prj))
    }
}