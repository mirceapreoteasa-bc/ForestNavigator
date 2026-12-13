package org.gcap.core.verify

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class RasterAlignmentTest {

    private fun bounds(minX: Double, minY: Double, maxX: Double, maxY: Double) =
        Bounds(minX, minY, maxX, maxY)

    @Test
    fun fullOverlap() {
        val raster = bounds(0.0, 0.0, 100.0, 100.0)
        val vectors = bounds(10.0, 10.0, 90.0, 90.0)
        val result = checkRasterVectorAlignment(raster, vectors)
        assertEquals(AlignmentResult.Status.FULL_OVERLAP, result.status)
        assertTrue(result.overlapFraction > 0.99)
    }

    @Test
    fun partialOverlap() {
        val raster = bounds(0.0, 0.0, 50.0, 100.0)
        val vectors = bounds(0.0, 0.0, 100.0, 100.0)
        val result = checkRasterVectorAlignment(raster, vectors)
        assertEquals(AlignmentResult.Status.PARTIAL_OVERLAP, result.status)
        assertTrue(result.overlapFraction > 0.4 && result.overlapFraction < 0.6)
    }

    @Test
    fun noOverlap() {
        val raster = bounds(0.0, 0.0, 50.0, 50.0)
        val vectors = bounds(100.0, 100.0, 200.0, 200.0)
        val result = checkRasterVectorAlignment(raster, vectors)
        assertEquals(AlignmentResult.Status.NO_OVERLAP, result.status)
        assertEquals(0.0, result.overlapFraction, 1e-9)
    }

    @Test
    fun noRaster() {
        val vectors = bounds(0.0, 0.0, 100.0, 100.0)
        val result = checkRasterVectorAlignment(null, vectors)
        assertEquals(AlignmentResult.Status.NO_RASTER, result.status)
    }

    @Test
    fun noVectors() {
        val raster = bounds(0.0, 0.0, 100.0, 100.0)
        val result = checkRasterVectorAlignment(raster, null)
        assertEquals(AlignmentResult.Status.NO_VECTORS, result.status)
    }

    @Test
    fun rasterContainsVectorsExactly() {
        val raster = bounds(0.0, 0.0, 100.0, 100.0)
        val vectors = bounds(0.0, 0.0, 100.0, 100.0)
        val result = checkRasterVectorAlignment(raster, vectors)
        assertEquals(AlignmentResult.Status.FULL_OVERLAP, result.status)
    }

    @Test
    fun emptyVectors() {
        val raster = bounds(0.0, 0.0, 100.0, 100.0)
        val vectors = bounds(0.0, 0.0, 0.0, 0.0)
        val result = checkRasterVectorAlignment(raster, vectors)
        assertEquals(AlignmentResult.Status.NO_VECTORS, result.status)
    }
}