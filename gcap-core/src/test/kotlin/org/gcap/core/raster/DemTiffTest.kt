package org.gcap.core.raster

import org.gcap.core.nav.Albers
import org.gcap.core.nav.DemElevation
import org.gcap.core.nav.Utm
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater

class DemTiffTest {

    /** Heights laid out so any pixel can be checked: 100 + col + 10 * row, with a negative band at row 0 col 0. */
    private fun height(c: Int, r: Int): Double = 100.0 + c + 10.0 * r

    private class Spec(
        val w: Int = 20,
        val h: Int = 12,
        val float: Boolean = false,
        val deflate: Boolean = false,
        val predictor: Int = 1,
        val le: Boolean = true,
        val tile: Int = 0,
        val rowsPerStrip: Int = 5,
        val left: Double = 500_000.0,
        val top: Double = 5_600_000.0,
        val cell: Double = 25.0,
        val epsg: Int? = 26910,
        val noData: String? = null,
        val pixelIsPoint: Boolean = false,
        val bands: Int = 1,
        val bits: Int = if (float) 32 else 16,
        val value: (Int, Int) -> Double,
    )

    /** A minimal GeoTIFF writer for the cases GDAL produces. */
    private fun tiff(s: Spec): ByteArray {
        val order = if (s.le) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
        val bps = s.bits / 8
        val bw = if (s.tile > 0) s.tile else s.w
        val bh = if (s.tile > 0) s.tile else s.rowsPerStrip
        val across = (s.w + bw - 1) / bw
        val down = (s.h + bh - 1) / bh
        val blocks = ArrayList<ByteArray>()
        for (br in 0 until down) for (bc in 0 until across) {
            val rows = if (s.tile > 0) bh else minOf(bh, s.h - br * bh)
            val buf = ByteBuffer.allocate(bw * rows * bps * s.bands).order(order)
            val ints = LongArray(bw * rows)
            for (r in 0 until rows) for (c in 0 until bw) {
                val col = bc * bw + c; val row = br * bh + r
                val v = if (col < s.w && row < s.h) s.value(col, row) else 0.0
                for (b in 0 until s.bands) {
                    if (s.float) buf.putFloat(v.toFloat()) else buf.putShort(v.toInt().toShort())
                }
                ints[r * bw + c] = v.toLong()
            }
            var bytes = buf.array()
            if (s.predictor == 2) {
                val bb = ByteBuffer.allocate(bytes.size).order(order)
                for (r in 0 until rows) for (c in 0 until bw) {
                    val cur = ints[r * bw + c]
                    val prev = if (c == 0) 0L else ints[r * bw + c - 1]
                    bb.putShort((cur - prev).toShort())
                }
                bytes = bb.array()
            }
            if (s.predictor == 3) {
                // GDAL: bytes of each float big-endian, split into planes, then differenced along the row
                val out = ByteArray(bytes.size)
                val be = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
                for (r in 0 until rows) {
                    val rowBase = r * bw * 4
                    for (c in 0 until bw) {
                        be.clear(); be.putFloat(ByteBuffer.wrap(bytes, rowBase + c * 4, 4).order(order).float)
                        for (k in 0 until 4) out[rowBase + k * bw + c] = be.array()[k]
                    }
                    for (i in bw * 4 - 1 downTo 1) out[rowBase + i] = (out[rowBase + i] - out[rowBase + i - 1]).toByte()
                }
                bytes = out
            }
            if (s.deflate) {
                val d = Deflater(); d.setInput(bytes); d.finish()
                val o = ByteArrayOutputStream(); val chunk = ByteArray(4096)
                while (!d.finished()) { val n = d.deflate(chunk); o.write(chunk, 0, n) }
                d.end(); bytes = o.toByteArray()
            }
            blocks += bytes
        }

        data class E(val tag: Int, val type: Int, val count: Int, val payload: ByteArray)
        fun shorts(vararg v: Int) = ByteBuffer.allocate(v.size * 2).order(order).apply { v.forEach { putShort(it.toShort()) } }.array()
        fun longs(vararg v: Long) = ByteBuffer.allocate(v.size * 4).order(order).apply { v.forEach { putInt(it.toInt()) } }.array()
        fun doubles(vararg v: Double) = ByteBuffer.allocate(v.size * 8).order(order).apply { v.forEach { putDouble(it) } }.array()

        val dataStart = 8L
        val offsets = ArrayList<Long>(); var at = dataStart
        for (b in blocks) { offsets += at; at += b.size }
        val ifdAt = at + (at and 1)
        val tie = if (s.pixelIsPoint) doubleArrayOf(0.0, 0.0, 0.0, s.left + s.cell / 2, s.top - s.cell / 2, 0.0)
            else doubleArrayOf(0.0, 0.0, 0.0, s.left, s.top, 0.0)
        val keys = ArrayList<Int>().apply {
            addAll(listOf(1, 1, 0, 0))
            add(1025); add(0); add(1); add(if (s.pixelIsPoint) 2 else 1)
            if (s.epsg != null) { add(3072); add(0); add(1); add(s.epsg) }
            this[3] = (size - 4) / 4
        }
        val entries = mutableListOf(
            E(256, 3, 1, shorts(s.w)), E(257, 3, 1, shorts(s.h)), E(258, 3, 1, shorts(s.bits)),
            E(259, 3, 1, shorts(if (s.deflate) 8 else 1)), E(277, 3, 1, shorts(s.bands)),
            E(317, 3, 1, shorts(s.predictor)), E(339, 3, 1, shorts(if (s.float) 3 else 2)),
            E(33550, 12, 3, doubles(s.cell, s.cell, 0.0)), E(33922, 12, 6, doubles(*tie)),
            E(34735, 3, keys.size, shorts(*keys.toIntArray())),
        )
        if (s.tile > 0) {
            entries += E(322, 3, 1, shorts(s.tile)); entries += E(323, 3, 1, shorts(s.tile))
            entries += E(324, 4, blocks.size, longs(*offsets.toLongArray()))
            entries += E(325, 4, blocks.size, longs(*blocks.map { it.size.toLong() }.toLongArray()))
        } else {
            entries += E(273, 4, blocks.size, longs(*offsets.toLongArray()))
            entries += E(278, 3, 1, shorts(s.rowsPerStrip))
            entries += E(279, 4, blocks.size, longs(*blocks.map { it.size.toLong() }.toLongArray()))
        }
        s.noData?.let { entries += E(42113, 2, it.length + 1, (it + "\u0000").toByteArray()) }
        entries.sortBy { it.tag }

        val ifdSize = 2 + entries.size * 12 + 4
        var extraAt = ifdAt + ifdSize
        val out = ByteBuffer.allocate((extraAt + entries.sumOf { it.payload.size + 1 } + 16).toInt()).order(order)
        out.put(if (s.le) 'I'.code.toByte() else 'M'.code.toByte()); out.put(out.get(0))
        out.putShort(42); out.putInt(ifdAt.toInt())
        for (b in blocks) out.put(b)
        out.position(ifdAt.toInt())
        out.putShort(entries.size.toShort())
        val extras = ArrayList<Pair<Long, ByteArray>>()
        for (e in entries) {
            out.putShort(e.tag.toShort()); out.putShort(e.type.toShort()); out.putInt(e.count)
            if (e.payload.size <= 4) {
                val p = e.payload.copyOf(4); out.put(p)
            } else {
                out.putInt(extraAt.toInt()); extras += extraAt to e.payload
                extraAt += e.payload.size + (e.payload.size and 1)
            }
        }
        out.putInt(0)
        for ((pos, p) in extras) { out.position(pos.toInt()); out.put(p) }
        return out.array().copyOf(extraAt.toInt())
    }

    private fun open(s: Spec): DemTiff {
        val o = DemTiff.open(ArrayByteSource(tiff(s)))
        assertTrue(o is DemTiff.Opened.Ok, (o as? DemTiff.Opened.Refused)?.reason)
        return (o as DemTiff.Opened.Ok).dem
    }

    /** Centre of pixel (c, r) in the DEM's CRS for the default layout. */
    private fun centre(c: Int, r: Int, s: Spec) = (s.left + (c + 0.5) * s.cell) to (s.top - (r + 0.5) * s.cell)

    private fun checkAll(s: Spec) {
        val dem = open(s)
        for (r in 0 until s.h) for (c in 0 until s.w) {
            val (x, y) = centre(c, r, s)
            assertEquals(s.value(c, r), dem.heightAt(x, y)!!, 1e-3, "pixel $c,$r")
        }
    }

    @Test fun plainSixteenBitStrips() = checkAll(Spec(value = ::height))

    @Test fun deflateWithTheIntegerPredictorAndNegativeHeights() =
        checkAll(Spec(deflate = true, predictor = 2, value = { c, r -> height(c, r) - 150.0 }))

    @Test fun tiledFloatWithTheFloatingPointPredictorBigEndian() =
        checkAll(Spec(float = true, deflate = true, predictor = 3, le = false, tile = 16, value = { c, r -> height(c, r) + 0.25 }))

    @Test fun tiledFloatLittleEndianUncompressed() =
        checkAll(Spec(float = true, tile = 16, value = { c, r -> height(c, r) * 1.5 }))

    @Test fun aPointBetweenPixelCentresIsInterpolated() {
        val s = Spec(value = ::height)
        val dem = open(s)
        val (x0, y0) = centre(3, 4, s)
        assertEquals(height(3, 4) + 0.5, dem.heightAt(x0 + s.cell / 2, y0)!!, 1e-6)
        assertEquals(height(3, 4) + 5.0, dem.heightAt(x0, y0 - s.cell / 2)!!, 1e-6)
    }

    @Test fun pixelIsPointPlacesTheTiePointOnTheCentre() {
        val s = Spec(pixelIsPoint = true, value = ::height)
        checkAll(s)
    }

    @Test fun noDataIsLeftOutAndOffTheRasterIsNull() {
        val s = Spec(noData = "-9999", value = { c, r -> if (c == 5 && r == 5) -9999.0 else height(c, r) })
        val dem = open(s)
        val (x, y) = centre(5, 5, s)
        assertNull(dem.pixel(5, 5))
        // half way to the right neighbour: only the neighbour is valid
        assertEquals(height(6, 5), dem.heightAt(x + s.cell / 2, y)!!, 1e-6)
        assertNull(dem.heightAt(s.left - 1.0, s.top - 10.0))
        assertNull(dem.heightAt(s.left + 10.0, s.top + 1.0))
    }

    @Test fun anImageIsNotTakenForHeights() {
        val three = DemTiff.open(ArrayByteSource(tiff(Spec(bands = 3, value = ::height))))
        assertTrue(three is DemTiff.Opened.Refused)
        val notTiff = DemTiff.open(ArrayByteSource(ByteArray(64)))
        assertTrue(notTiff is DemTiff.Opened.Refused)
    }

    @Test fun heightsAreFoundFromTheMapZoneWhateverTheDemZone() {
        val s = Spec(value = ::height)
        val loaded = DemElevation.load("dem", ArrayByteSource(tiff(s)), null)
        assertTrue(loaded is DemElevation.Loaded.Ok, (loaded as? DemElevation.Loaded.Refused)?.reason)
        val el = (loaded as DemElevation.Loaded.Ok).elevation
        val (x, y) = centre(7, 3, s)
        assertEquals(height(7, 3), el.at(x, y, 10)!!, 1e-6)
        // the same ground asked in zone 11 coordinates
        val (lat, lon) = Utm.utmToLatLon(x, y, 10)
        val (e11, n11) = Utm.wgs84ToUtmZone(lat, lon, 11)
        assertEquals(height(7, 3), el.at(e11, n11, 11)!!, 0.05)
        assertNull(el.at(x + 10_000.0, y, 10))
    }

    @Test fun anAlbersDemWithOnlyItsEpsgCodeUsesBcAlbers() {
        val (lat, lon) = 50.6 to -121.3
        val (ax, ay) = Albers.fromWgs84(lat, lon, DemElevation.BC_ALBERS)
        val s = Spec(epsg = 3005, left = ax - 250.0, top = ay + 250.0, value = ::height)
        val loaded = DemElevation.load("dem", ArrayByteSource(tiff(s)), null) as DemElevation.Loaded.Ok
        val (e, n) = Utm.wgs84ToUtmZone(lat, lon, 10)
        // 250 m from the corner is the centre of pixel 9.5: between columns 9 and 10, rows 9 and 10
        assertEquals((height(9, 9) + height(10, 10)) / 2, loaded.elevation.at(e, n, 10)!!, 0.5)
    }

    @Test fun aDemWithNoCrsIsRefusedNotGuessed() {
        val loaded = DemElevation.load("dem", ArrayByteSource(tiff(Spec(epsg = null, value = ::height))), null)
        assertTrue(loaded is DemElevation.Loaded.Refused)
    }

    @Test fun demFilesAreRecognisedByName() {
        for (n in listOf("dem.tif", "CDEM_10m.tif", "trim_dtm.tiff", "Elevation_25m.tif", "block_dem.tif")) {
            assertTrue(DemElevation.looksLikeDem(n), n)
        }
        for (n in listOf("ortho.tif", "democrat.tif", "dem.shp", "basemap.tif")) assertFalse(DemElevation.looksLikeDem(n), n)
        assertNotNull(DemElevation.BC_ALBERS)
    }
}
