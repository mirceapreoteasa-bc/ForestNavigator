package org.gcap.core.verify

import org.gcap.core.raster.RasterCrs
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class CrsConflictTest {

    private fun verdict(label: String, zone: Int = 0, geographic: Boolean = false, recognised: Boolean = true) =
        CrsVerdict(label, zone, recognised, geographic)

    @Test
    fun noConflictWhenAllLayersSameCrs() {
        val layers = listOf(
            "layer1.shp" to verdict("UTM", 10),
            "layer2.shp" to verdict("UTM", 10),
        )
        val conflicts = detectCrsConflicts(layers)
        assertTrue(conflicts.isEmpty(), "Expected no conflicts")
    }

    @Test
    fun conflictWhenDifferentUtmZones() {
        val layers = listOf(
            "layer1.shp" to verdict("UTM", 10),
            "layer2.shp" to verdict("UTM", 9),
        )
        val conflicts = detectCrsConflicts(layers)
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].message.contains("UTM Zone 10"))
        assertTrue(conflicts[0].message.contains("UTM Zone 9"))
    }

    @Test
    fun adjacentZonesProduceInfo() {
        val layers = listOf(
            "layer1.shp" to verdict("UTM", 10),
            "layer2.shp" to verdict("UTM", 9),
        )
        val conflicts = detectCrsConflicts(layers)
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].isInfo, "Should be informational")
        assertTrue(conflicts[0].message.startsWith("INFO:"))
    }

    @Test
    fun nonAdjacentZonesProduceHardConflict() {
        val layers = listOf(
            "layer1.shp" to verdict("UTM", 10),
            "layer2.shp" to verdict("UTM", 8),
        )
        val conflicts = detectCrsConflicts(layers)
        assertEquals(1, conflicts.size)
        assertTrue(!conflicts[0].isInfo, "Should be hard conflict")
        assertTrue(conflicts[0].message.contains("2 zones apart"))
    }

    @Test
    fun conflictWhenDifferentCrsKinds() {
        val layers = listOf(
            "utm.shp" to verdict("UTM", 10),
            "albers.shp" to verdict("Albers"),
        )
        val conflicts = detectCrsConflicts(layers)
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].message.contains("UTM Zone 10"))
        assertTrue(conflicts[0].message.contains("Albers"))
    }

    @Test
    fun rasterUtmMismatchTriggersConflict() {
        val layers = listOf("utm.shp" to verdict("UTM", 10))
        val conflicts = detectCrsConflicts(layers, RasterCrs.UTM_MISMATCH, "basemap.tif")
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].message.contains("different UTM zone"))
    }

    @Test
    fun rasterUnknownTriggersConflict() {
        val layers = listOf("utm.shp" to verdict("UTM", 10))
        val conflicts = detectCrsConflicts(layers, RasterCrs.UNKNOWN, "basemap.tif")
        assertEquals(1, conflicts.size)
        assertTrue(conflicts[0].message.contains("unrecognized CRS"))
    }

    @Test
    fun rasterWebMercatorNoConflict() {
        val layers = listOf("utm.shp" to verdict("UTM", 10))
        val conflicts = detectCrsConflicts(layers, RasterCrs.WEB_MERCATOR, "basemap.tif")
        assertTrue(conflicts.isEmpty(), "Web Mercator raster should not conflict")
    }

    @Test
    fun rasterUtmMatchNoConflict() {
        val layers = listOf("utm.shp" to verdict("UTM", 10))
        val conflicts = detectCrsConflicts(layers, RasterCrs.UTM_MATCH, "basemap.tif")
        assertTrue(conflicts.isEmpty(), "UTM match raster should not conflict")
    }

    @Test
    fun noConflictWithSingleLayer() {
        val layers = listOf("single.shp" to verdict("UTM", 10))
        val conflicts = detectCrsConflicts(layers)
        assertTrue(conflicts.isEmpty())
    }

    @Test
    fun unrecognizedLayersExcluded() {
        val layers = listOf(
            "good.shp" to verdict("UTM", 10, recognised = true),
            "bad.shp" to verdict("?", 0, recognised = false),
        )
        val conflicts = detectCrsConflicts(layers)
        assertTrue(conflicts.isEmpty(), "Unrecognized layers should not conflict")
    }
}