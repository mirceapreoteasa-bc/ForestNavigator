package org.gcap.core.raster

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class GeoTiffPyramidTest {

    private fun load(name: String): ByteArray =
        GeoTiffPyramidTest::class.java.getResourceAsStream("/raster/$name")
            ?.readBytes() ?: error("missing test raster $name")

    @Test
    fun openSingleIfdTiff() {
        val pyramid = GeoTiffPyramid.open(ArrayByteSource(load("rgb_4x4.tif")))
        assertNotNull(pyramid)
        pyramid!!
        assertEquals(1, pyramid.levelCount)
        assertEquals(4, pyramid.width)
        assertEquals(4, pyramid.height)
    }

    @Test
    fun selectOverviewSingleLevel() {
        val pyramid = GeoTiffPyramid.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val level = pyramid.selectOverview(10.0)
        assertEquals(0, level)
        assertEquals(0, pyramid.activeLevelIndex())
    }

    @Test
    fun resetToFullRes() {
        val pyramid = GeoTiffPyramid.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        pyramid.selectOverview(10.0)
        pyramid.resetToFullRes()
        assertEquals(0, pyramid.activeLevelIndex())
    }

    @Test
    fun viewportPixels() {
        val pyramid = GeoTiffPyramid.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val vp = pyramid.viewportPixels(9.5, 16.5, 13.5, 20.5)
        assertNotNull(vp)
        assertEquals(4, vp.size)
    }

    @Test
    fun decodeWindow() {
        val pyramid = GeoTiffPyramid.open(ArrayByteSource(load("rgb_4x4.tif")))!!
        val window = pyramid.decodeWindow(0, 0, 1, 1)
        assertNotNull(window)
    }

    // GDAL output: 512 x 512 at 5 m, tiled, Deflate, internal overviews 2/4/8 and an internal mask with overviews of
    // its own. Quadrants: red NW, green NE, blue SW, white SE.
    private fun quad(name: String) = GeoTiffPyramid.open(ArrayByteSource(load(name)))!!

    @Test
    fun overviewsAreFoundAndMasksAreSkipped() {
        for (name in listOf("quad_ovr_le.tif", "quad_ovr_be.tif")) {
            val p = quad(name)
            assertEquals(listOf(512, 256, 128, 64), p.levels.map { it.width }, name)
            assertTrue(p.levels.all { it.samplesPerPixel == 3 }, name)
        }
    }

    @Test
    fun overviewsCoverTheSameGroundWithLargerPixels() {
        for (name in listOf("quad_ovr_le.tif", "quad_ovr_be.tif")) {
            val p = quad(name)
            val base = p.levels[0].worldBounds()!!
            for (l in p.levels) {
                assertTrue(l.georeferenced, name)
                assertArrayEquals(base, l.worldBounds()!!, 1e-6, name)
                assertEquals(26910, l.epsgCode, name)
            }
            assertEquals(40.0, p.levels[3].pixelScaleX, 1e-9, name)
        }
    }

    @Test
    fun levelForPicksTheCoarsestLevelStillSharpEnough() {
        val p = quad("quad_ovr_le.tif")
        assertEquals(512, p.levelFor(1.0).width)
        assertEquals(512, p.levelFor(9.9).width)
        assertEquals(256, p.levelFor(10.0).width)
        assertEquals(128, p.levelFor(25.0).width)
        assertEquals(64, p.levelFor(1000.0).width)
    }

    @Test
    fun anOverviewDrawsTheSamePicture() {
        val p = quad("quad_ovr_le.tif")
        for (l in p.levels) {
            // 64 x 64 sits inside one padded 128 x 128 tile: read with the image's width as the stride, every row
            // after the first came out shifted
            val px = IntArray(4)
            assertTrue(l.decodeWindow(doubleArrayOf(500000.0, 5447440.0, 502560.0, 5450000.0), 2, 2, px))
            assertEquals(220, px[0] shr 16 and 0xFF, "NW red at ${l.width}")
            assertEquals(200, px[1] shr 8 and 0xFF, "NE green at ${l.width}")
            assertEquals(210, px[2] and 0xFF, "SW blue at ${l.width}")
            assertEquals(0xFFFFFF, px[3] and 0xFFFFFF, "SE white at ${l.width}")
        }
    }
}
