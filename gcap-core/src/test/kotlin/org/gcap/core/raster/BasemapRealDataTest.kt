package org.gcap.core.raster

import org.gcap.core.nav.DemElevation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import javax.imageio.ImageIO

/**
 * The Lower Mainland MTB-topo basemap (5 m, JPEG YCbCr, 256 px tiles, six internal overviews) and its 25 m DEM,
 * read the way the phone reads them. Prints how much of the file each step reads and how long it takes, and writes
 * the decoded windows beside the basemap for a look. Skipped when the build folder is not on this machine.
 */
class BasemapRealDataTest {

    private val dir = File(System.getenv("FORNAV_BASEMAP") ?: File(System.getProperty("user.home"), "ForestNavigator/basemap_build").path)
    private val tiff = File(dir, "lower_mainland_mtb_5m.tif")
    private val demFile = File(dir, "lower_mainland_dem_25m.tif")

    private val jvmJpeg = JpegDecoder { bytes, _ ->
        val img = ImageIO.read(ByteArrayInputStream(bytes)) ?: return@JpegDecoder null
        val rgb = IntArray(img.width * img.height * 3)
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val p = img.getRGB(x, y)
            val i = (y * img.width + x) * 3
            rgb[i] = (p shr 16) and 0xFF; rgb[i + 1] = (p shr 8) and 0xFF; rgb[i + 2] = p and 0xFF
        }
        JpegImage(img.width, img.height, rgb)
    }

    private class Counting(f: File) : ByteSource {
        private val raf = RandomAccessFile(f, "r")
        var bytes = 0L; var reads = 0
        override fun size(): Long = raf.length()
        override fun read(offset: Long, length: Int): ByteArray {
            reads++; bytes += length
            raf.seek(offset)
            val n = minOf(length.toLong(), raf.length() - offset).toInt().coerceAtLeast(0)
            return ByteArray(n).also { raf.readFully(it) }
        }
    }

    private fun save(px: IntArray, w: Int, h: Int, name: String) {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        img.setRGB(0, 0, w, h, px, 0, w)
        ImageIO.write(img, "png", File(dir, name))
    }

    @Test
    fun basemapOpensAndDrawsQuicklyAtEveryZoom() {
        assumeTrue(tiff.exists(), "basemap not built")
        val src = Counting(tiff)
        var t = System.nanoTime()
        val p = GeoTiffPyramid.open(src, jvmJpeg)
        assertNotNull(p)
        p!!
        println("open: ${(System.nanoTime() - t) / 1_000_000} ms, ${src.reads} reads, ${src.bytes / 1024} KB")
        assertEquals(listOf(39800, 19900, 9950, 4975, 2488, 1244, 622), p.levels.map { it.width })
        assertNull(p.levels[0].unsupported())
        assertTrue(src.bytes < 2_000_000, "opening must not read the tile tables over and over")
        val b = p.levels[0].worldBounds()!!
        for (l in p.levels) assertTrue(l.worldBounds()!!.zip(b.toList()).all { (x, y) -> kotlin.math.abs(x - y) < 1e-3 })

        // A BV5200 map pane (720 x 790) at three scales: the whole area, 1:100 000 over Burnaby, 1:17 500 on Fromme.
        val w = 720; val h = 790
        val cases = listOf(
            Triple("whole", doubleArrayOf(b[0], b[1], b[0] + (b[3] - b[1]) * w / h, b[3]), "check_whole.png"),
            Triple("1:100000", doubleArrayOf(495000.0, 5450000.0, 495000.0 + w * 7.94, 5450000.0 + h * 7.94), "check_100k.png"),
            Triple("1:17500", doubleArrayOf(496500.0, 5468000.0, 496500.0 + w * 1.39, 5468000.0 + h * 1.39), "check_17k.png"),
        )
        for ((label, world, out) in cases) {
            val before = src.bytes
            t = System.nanoTime()
            val level = p.levelFor((world[2] - world[0]) / w)
            val px = IntArray(w * h)
            assertTrue(level.decodeWindow(world, w, h, px), label)
            val ms = (System.nanoTime() - t) / 1_000_000
            println("$label: level ${level.width} px wide, ${ms} ms, ${(src.bytes - before) / 1024} KB read")
            assertTrue(px.count { it != 0 } > w * h * 9 / 10, "$label: most of the window drawn")
            save(px, w, h, out)
        }
    }

    @Test
    fun demGivesGroundHeights() {
        assumeTrue(demFile.exists(), "DEM not built")
        val prj = File(dir, "lower_mainland_dem_25m.prj").takeIf { it.exists() }?.readText()
        val e = when (val l = DemElevation.load(demFile.name, Counting(demFile), prj)) {
            is DemElevation.Loaded.Ok -> l.elevation
            is DemElevation.Loaded.Refused -> error(l.reason)
        }
        println(e.describe())
        // On Grouse Mountain's south slope GDAL reads 1032 m from the same file; the Fraser at New Westminster; Indian Arm
        val grouse = e.at(494265.0, 5469350.0, 10)
        val fraser = e.at(510500.0, 5451200.0, 10)
        val arm = e.at(505000.0, 5463500.0, 10)
        println("Grouse $grouse m, Fraser $fraser m, Indian Arm $arm m")
        assertNotNull(grouse)
        assertEquals(1032.0, grouse!!, 5.0, "Grouse slope")
        assertTrue(fraser!! < 10.0, "Fraser $fraser")
        assertTrue(arm!! < 5.0, "Indian Arm $arm")
        assertNull(e.at(300000.0, 5450000.0, 10), "off the DEM")
    }
}
