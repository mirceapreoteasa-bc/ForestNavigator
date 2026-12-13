package org.gcap.core.nav

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class Ntv2Test {

    private fun buildSyntheticGsb(littleEndian: Boolean = true): ByteArray {
        val order = if (littleEndian) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
        val buf = ByteBuffer.allocate(10000).order(order)

        buf.putInt(1)
        buf.putInt(0)
        buf.position(16)
        val gsType = "SECONDS ".toByteArray(Charsets.US_ASCII)
        buf.put(gsType)
        buf.position(176)

        val subName = "TESTGRID".toByteArray(Charsets.US_ASCII)
        val parent = "NONE    ".toByteArray(Charsets.US_ASCII)
        buf.put(subName)
        buf.put(parent)
        val created = "20240101".toByteArray(Charsets.US_ASCII)
        val updated = "20240101".toByteArray(Charsets.US_ASCII)
        buf.put(created)
        buf.put(updated)
        buf.putDouble(49.0)
        buf.putDouble(51.0)
        buf.putDouble(-123.0)
        buf.putDouble(-125.0)
        buf.putDouble(1.0)
        buf.putDouble(1.0)
        buf.putDouble(9.0)

        val subHeaderEnd = 176 + 176
        while (buf.position() < subHeaderEnd) buf.put(0.toByte())

        for (i in 0 until 9) {
            buf.putFloat(10.0f)
            buf.putFloat(5.0f)
            buf.putFloat(0.1f)
            buf.putFloat(0.1f)
        }

        val totalSize = buf.position()
        val result = ByteArray(totalSize)
        buf.flip()
        buf.get(result)
        return result
    }

    @Test
    fun loadLittleEndian() {
        val grid = Ntv2.load(buildSyntheticGsb(true))
        assertNotNull(grid)
        grid!!
        assertEquals(1, grid.numOgr)
        assertEquals("SECONDS", grid.gsType)
        assertEquals(1, grid.subGrids.size)
        assertEquals("TESTGRID", grid.subGrids[0].name)
        assertEquals(9, grid.subGrids[0].gsCount)
    }

    @Test
    fun loadBigEndian() {
        val grid = Ntv2.load(buildSyntheticGsb(false))
        assertNotNull(grid)
        grid!!
        assertEquals(1, grid.numOgr)
        assertEquals(9, grid.subGrids[0].gsCount)
    }

    @Test
    fun shiftAtGridNodes() {
        val grid = Ntv2.load(buildSyntheticGsb(true))!!
        val (dLon, dLat) = Ntv2.shift(grid, -124.0, 50.0)!!
        assertEquals(10.0 / 3600.0, dLon, 1e-9)
        assertEquals(5.0 / 3600.0, dLat, 1e-9)
    }

    @Test
    fun shiftAtMidpoint() {
        val grid = Ntv2.load(buildSyntheticGsb(true))!!
        val (dLon, dLat) = Ntv2.shift(grid, -124.5, 50.5)!!
        assertEquals(10.0 / 3600.0, dLon, 1e-9)
        assertEquals(5.0 / 3600.0, dLat, 1e-9)
    }

    @Test
    fun shiftOutOfBounds() {
        val grid = Ntv2.load(buildSyntheticGsb(true))!!
        assertNull(Ntv2.shift(grid, -130.0, 60.0))
    }

    @Test
    fun loadNullOnCorrupt() {
        assertNull(Ntv2.load(ByteArray(100) { 0 }))
    }

    @Test
    fun loadNullOnEmpty() {
        assertNull(Ntv2.load(ByteArray(0)))
    }

    @Test
    fun transformWithGrid() {
        val grid = Ntv2.load(buildSyntheticGsb(true))!!
        val (lon, lat) = Ntv2.transform(-124.0, 50.0, Ntv2.Datum.NAD27, Ntv2.Datum.NAD83, grid)
        assertTrue(abs(lon - (-124.0 + 10.0/3600.0)) < 1e-9, "lon shifted")
        assertTrue(abs(lat - (50.0 + 5.0/3600.0)) < 1e-9, "lat shifted")
    }

    @Test
    fun transformWithoutGrid() {
        val (lon, lat) = Ntv2.transform(-124.0, 50.0, Ntv2.Datum.NAD27, Ntv2.Datum.NAD83, null)
        assertEquals(-124.0, lon, 1e-9)
        assertEquals(50.0, lat, 1e-9)
    }

    @Test
    fun transformSameDatum() {
        val grid = Ntv2.load(buildSyntheticGsb(true))!!
        val (lon, lat) = Ntv2.transform(-124.0, 50.0, Ntv2.Datum.NAD83, Ntv2.Datum.NAD83, grid)
        assertEquals(-124.0, lon, 1e-9)
        assertEquals(50.0, lat, 1e-9)
    }

    @Test
    fun detectDatumNad27() {
        val prj = "PROJCS[\"NAD_1927_UTM_Zone_10N\",DATUM[\"D_North_American_1927\"]]"
        assertEquals(Ntv2.Datum.NAD27, Ntv2.detectDatum(prj))
    }

    @Test
    fun detectDatumNad83() {
        val prj = "PROJCS[\"NAD_1983_UTM_Zone_10N\",DATUM[\"D_North_American_1983\"]]"
        assertEquals(Ntv2.Datum.NAD83, Ntv2.detectDatum(prj))
    }

    @Test
    fun detectDatumWgs84() {
        val prj = "PROJCS[\"WGS_1984_UTM_Zone_10N\",DATUM[\"D_WGS_1984\"]]"
        assertEquals(Ntv2.Datum.WGS84, Ntv2.detectDatum(prj))
    }

    @Test
    fun detectDatumNull() {
        assertEquals(Ntv2.Datum.UNKNOWN, Ntv2.detectDatum(null))
    }
}