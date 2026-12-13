package org.forestnav.app.map

import org.gcap.core.raster.RasterCrs
import org.junit.Assert.*
import org.junit.Test

class RasterCrsTest {

    @Test
    fun webMercatorFromMetadata() {
        val md = mapOf("srs" to "EPSG:3857")
        val crs = RasterCrs.classify("tiff", md, null, 10)
        assertEquals(RasterCrs.WEB_MERCATOR, crs)
        assertTrue(RasterCrs.isSupported(crs))
    }

    @Test
    fun utmMatchWhenZoneMatches() {
        val md = mapOf("srs" to "EPSG:32610")
        val crs = RasterCrs.classify("tiff", md, null, 10)
        assertEquals(RasterCrs.UTM_MATCH, crs)
        assertTrue(RasterCrs.isSupported(crs))
    }

    @Test
    fun utmMismatchWhenZoneDiffers() {
        val md = mapOf("srs" to "EPSG:32609")
        val crs = RasterCrs.classify("tiff", md, null, 10)
        assertEquals(RasterCrs.UTM_MISMATCH, crs)
        assertTrue(!RasterCrs.isSupported(crs))
    }

    @Test
    fun utmMatchFromPrjSidecar() {
        val prj = "PROJCS[\"WGS_1984_UTM_Zone_10N\",AUTHORITY[\"EPSG\",\"32610\"]]"
        val crs = RasterCrs.classify("tiff", emptyMap(), prj, 10)
        assertEquals(RasterCrs.UTM_MATCH, crs)
    }

    @Test
    fun utmMismatchFromPrjSidecar() {
        val prj = "PROJCS[\"WGS_1984_UTM_Zone_9N\",AUTHORITY[\"EPSG\",\"32609\"]]"
        val crs = RasterCrs.classify("tiff", emptyMap(), prj, 10)
        assertEquals(RasterCrs.UTM_MISMATCH, crs)
    }

    @Test
    fun webMercatorFromPrjSidecar() {
        val prj = "PROJCS[\"WGS_1984_Web_Mercator\",AUTHORITY[\"EPSG\",\"3857\"]]"
        val crs = RasterCrs.classify("tiff", emptyMap(), prj, 10)
        assertEquals(RasterCrs.WEB_MERCATOR, crs)
    }

    @Test
    fun unknownWhenNoCrs() {
        val crs = RasterCrs.classify("tiff", emptyMap(), null, 10)
        assertEquals(RasterCrs.UNKNOWN, crs)
    }

    @Test
    fun missingPrjHandledGracefully() {
        val crs = RasterCrs.classify("tiff", emptyMap(), null, 10)
        assertEquals(RasterCrs.UNKNOWN, crs)
    }

    @Test
    fun utmMismatchFromNad83Epsg() {
        val md = mapOf("srs" to "EPSG:26909")
        val crs = RasterCrs.classify("tiff", md, null, 10)
        assertEquals(RasterCrs.UTM_MISMATCH, crs)
    }

    @Test
    fun utmMatchFromNad83Epsg() {
        val md = mapOf("srs" to "EPSG:26910")
        val crs = RasterCrs.classify("tiff", md, null, 10)
        assertEquals(RasterCrs.UTM_MATCH, crs)
    }
}