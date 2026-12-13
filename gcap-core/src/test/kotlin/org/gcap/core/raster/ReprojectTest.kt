package org.gcap.core.raster

import org.gcap.core.nav.Utm
import org.gcap.core.nav.Albers
import org.gcap.core.nav.Mercator
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import kotlin.math.abs

class ReprojectTest {

    private fun load(name: String): ByteArray =
        ReprojectTest::class.java.getResourceAsStream("/raster/$name")
            ?.readBytes() ?: error("missing test raster $name")

    @Test
    fun utmToSourceCrsIdentity() {
        val g = GeoTiff.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val src = Reproject.Source(raster = g, crs = Utm.Crs.UTM_METERS)
        val result = Reproject.utmToSourceCrs(500000.0, 5600000.0, 10, src)
        assertNotNull(result)
    }

    @Test
    fun utmToSourceCrsWgs84() {
        val g = GeoTiff.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val src = Reproject.Source(raster = g, crs = Utm.Crs.WGS84_DEGREES)
        val result = Reproject.utmToSourceCrs(500000.0, 5600000.0, 10, src)
        assertNotNull(result)
        result!!
        // Should be lon/lat (roughly -123, 50.5)
        assertTrue(result.first in -180.0..180.0, "x (lon) in range")
        assertTrue(result.second in -90.0..90.0, "y (lat) in range")
    }

    @Test
    fun utmToSourceCrsMercator() {
        val g = GeoTiff.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val src = Reproject.Source(raster = g, crs = Utm.Crs.MERCATOR)
        val result = Reproject.utmToSourceCrs(500000.0, 5600000.0, 10, src)
        assertNotNull(result)
        result!!
        assertTrue(abs(result.first) > 1e5, "x should be large (mercator)")
    }

    @Test
    fun reprojectReturnsNullForInvalidDims() {
        val g = GeoTiff.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val src = Reproject.Source(raster = g, crs = Utm.Crs.UTM_METERS)
        assertNull(Reproject.reproject(src, 10, 0.0, 0.0, 1.0, 1.0, 0, 0))
        assertNull(Reproject.reproject(src, 10, 0.0, 0.0, 1.0, 1.0, -1, 4))
    }

    @Test
    fun sourceWindowBasic() {
        val g = GeoTiff.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val src = Reproject.Source(raster = g, crs = Utm.Crs.UTM_METERS)
        val window = Reproject.sourceWindow(src, 10, 0.0, 0.0, 10.0, 10.0)
        // May or may not be null depending on raster bounds, but shouldn't crash
    }
}