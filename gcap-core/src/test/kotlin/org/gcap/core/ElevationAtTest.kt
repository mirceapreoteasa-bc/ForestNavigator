package org.gcap.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ElevationAtTest {

    /** A PointZ shapefile: 100-byte header then one 36-byte record per [points] entry (x, y, z). */
    private fun pointZShp(points: List<DoubleArray>): ByteArray {
        val buf = ByteBuffer.allocate(100 + points.size * 44)
        buf.order(ByteOrder.BIG_ENDIAN).putInt(9994)
        buf.position(100)
        for ((i, p) in points.withIndex()) {
            buf.order(ByteOrder.BIG_ENDIAN).putInt(i + 1).putInt(18)          // 36 bytes of content = 18 words
            buf.order(ByteOrder.LITTLE_ENDIAN).putInt(ShpFormat.TYPE_POINTZ)
            buf.putDouble(p[0]).putDouble(p[1]).putDouble(p[2]).putDouble(0.0)
        }
        return buf.array()
    }

    private fun dbf(fields: List<String>, rows: List<List<String>>) =
        ShpFormat.buildDbfFields(fields.map { it to 12 }, rows)

    @Test fun theHeightStoredInAPointZLayerIsRead() {
        val shp = pointZShp(listOf(doubleArrayOf(500000.0, 5450000.0, 1234.5), doubleArrayOf(500100.0, 5450100.0, 800.0)))
        assertEquals(1234.5, PointStore.zAt(shp, 0)!!, 0.0)
        assertEquals(800.0, PointStore.zAt(shp, 1)!!, 0.0)
        assertNull(PointStore.zAt(shp, 2))
    }

    @Test fun aTwoDimensionalLayerHasNoZ() {
        val shp = ShpFormat.buildPointShp(listOf(doubleArrayOf(500000.0, 5450000.0)))
        assertNull(PointStore.zAt(shp, 0))
    }

    @Test fun aZOfExactlyZeroMeansNotStated() {
        val shp = pointZShp(listOf(doubleArrayOf(1.0, 2.0, 0.0)))
        assertNull(PointStore.zAt(shp, 0))
    }

    @Test fun shapefileNoDataIsNotAHeight() {
        val shp = pointZShp(listOf(doubleArrayOf(1.0, 2.0, -1.0e39)))
        assertNull(PointStore.zAt(shp, 0))
    }

    @Test fun theElevationFieldIsUsedWhenThereIsNoZ() {
        val shp = ShpFormat.buildPointShp(listOf(doubleArrayOf(1.0, 2.0), doubleArrayOf(3.0, 4.0)))
        val d = dbf(listOf("NAME", "ELEVATION"), listOf(listOf("a", "950"), listOf("b", "1020")))
        assertEquals(1020.0, PointStore.elevationAt(shp, d, 1)!!, 0.0)
    }

    @Test fun theOtherNamesTheAirCallsUseAreRecognisedInAnyCase() {
        val shp = ShpFormat.buildPointShp(listOf(doubleArrayOf(1.0, 2.0)))
        assertEquals(640.0, PointStore.elevationAt(shp, dbf(listOf("Elevation"), listOf(listOf("640"))), 0)!!, 0.0)
        assertEquals(641.0, PointStore.elevationAt(shp, dbf(listOf("Z_meters"), listOf(listOf("641"))), 0)!!, 0.0)
    }

    @Test fun theGeometryZWinsOverTheField() {
        val shp = pointZShp(listOf(doubleArrayOf(1.0, 2.0, 700.0)))
        val d = dbf(listOf("ELEVATION"), listOf(listOf("999")))
        assertEquals(700.0, PointStore.elevationAt(shp, d, 0)!!, 0.0)
    }

    @Test fun noHeightAnywhereMeansNullNotZero() {
        val shp = ShpFormat.buildPointShp(listOf(doubleArrayOf(1.0, 2.0)))
        assertNull(PointStore.elevationAt(shp, dbf(listOf("NAME"), listOf(listOf("a"))), 0))
        assertNull(PointStore.elevationAt(shp, null, 0))
        assertNull(PointStore.elevationAt(null, null, 0))
        assertNull(PointStore.elevationAt(shp, dbf(listOf("ELEVATION"), listOf(listOf(""))), 0))
        assertNull(PointStore.elevationAt(shp, dbf(listOf("ELEVATION"), listOf(listOf("0"))), 0))
        assertNull(PointStore.elevationAt(shp, dbf(listOf("ELEVATION"), listOf(listOf("n/a"))), 0))
    }

    @Test fun anIndexOutsideTheLayerIsNull() {
        val shp = ShpFormat.buildPointShp(listOf(doubleArrayOf(1.0, 2.0)))
        assertNull(PointStore.elevationAt(shp, dbf(listOf("ELEVATION"), listOf(listOf("500"))), 5))
        assertNull(PointStore.elevationAt(shp, dbf(listOf("ELEVATION"), listOf(listOf("500"))), -1))
    }
}
