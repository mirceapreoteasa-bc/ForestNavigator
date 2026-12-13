package org.gcap.core.raster

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A GeoTIFF with multi-IFD overview (pyramid) support.
 *
 * Wraps a list of [GeoTiff] instances (one per IFD level) and provides
 * automatic overview selection for memory-efficient rendering at different zoom levels.
 *
 * Level 0 is always the full-resolution image. Higher levels are overviews
 * (reduced resolution) detected via NewSubfileType bit 0.
 */
class GeoTiffPyramid(
    val levels: List<GeoTiff>,
) {
    private var activeIndex: Int = 0

    val levelCount: Int get() = levels.size
    val activeLevel: GeoTiff get() = levels[activeIndex.coerceIn(0, levels.size - 1)]

    val width: Int get() = activeLevel.width
    val height: Int get() = activeLevel.height
    val samplesPerPixel: Int get() = activeLevel.samplesPerPixel
    val compression: Int get() = activeLevel.compression
    val georeferenced: Boolean get() = activeLevel.georeferenced
    val pixelScaleX: Double get() = activeLevel.pixelScaleX
    val pixelScaleY: Double get() = activeLevel.pixelScaleY
    val originE: Double get() = activeLevel.originE
    val originN: Double get() = activeLevel.originN
    val epsgCode: Int? get() = activeLevel.epsgCode

    fun worldBounds(): DoubleArray? = activeLevel.worldBounds()
    fun pixelToCrs(col: Int, row: Int): Pair<Double, Double> = activeLevel.pixelToCrs(col, row)
    fun crsToPixel(x: Double, y: Double): Pair<Int, Int> = activeLevel.crsToPixel(x, y)
    fun viewportPixels(minX: Double, minY: Double, maxX: Double, maxY: Double): IntArray =
        activeLevel.viewportPixels(minX, minY, maxX, maxY)
    fun decodeWindow(minCol: Int, minRow: Int, maxCol: Int, maxRow: Int): ByteArray? =
        activeLevel.decodeWindow(minCol, minRow, maxCol, maxRow)
    fun decodeWindow(world: DoubleArray, dstW: Int, dstH: Int, dst: IntArray): Boolean =
        activeLevel.decodeWindow(world, dstW, dstH, dst)
    fun unsupported(): Unsupported? = activeLevel.unsupported()

    fun selectOverview(targetMetersPerPixel: Double): Int {
        if (levels.size <= 1) {
            activeIndex = 0
            return 0
        }
        var best = 0
        for (i in 1 until levels.size) {
            val level = levels[i]
            val levelRes = kotlin.math.abs(level.pixelScaleX)
            if (levelRes <= targetMetersPerPixel) best = i else break
        }
        activeIndex = best
        return best
    }

    /**
     * The coarsest level still at least as sharp as [metresPerPixel] on screen, read without changing the active
     * level, so the drawing thread can ask while another thread reads the pyramid.
     */
    fun levelFor(metresPerPixel: Double): GeoTiff {
        var best = levels[0]
        for (l in levels) if (kotlin.math.abs(l.pixelScaleX) <= metresPerPixel) best = l
        return best
    }

    fun resetToFullRes() {
        activeIndex = 0
    }

    fun activeLevelIndex(): Int = activeIndex

    companion object {
        private const val MAX_LEVELS = 16

        fun open(source: ByteSource, jpeg: JpegDecoder? = null): GeoTiffPyramid? {
            val head = source.read(0, 8)
            if (head.size < 8) return null
            val le = when {
                head[0] == 'I'.code.toByte() && head[1] == 'I'.code.toByte() -> true
                head[0] == 'M'.code.toByte() && head[1] == 'M'.code.toByte() -> false
                else -> return null
            }
            val magic = u16(head, 2, le)
            if (magic != 42) return null
            val firstIfd = u32(head, 4, le).toInt()
            if (firstIfd <= 0) return null

            val levels = mutableListOf<GeoTiff>()
            var ifdOffset = firstIfd
            val visited = mutableSetOf<Int>()
            while (ifdOffset > 0 && ifdOffset < source.size() && ifdOffset !in visited && levels.size < MAX_LEVELS) {
                visited.add(ifdOffset)
                val countBuf = source.read(ifdOffset.toLong(), 2)
                if (countBuf.size < 2) break
                val count = u16(countBuf, 0, le)
                if (count <= 0 || count > 4096) break
                val buf = source.read(ifdOffset.toLong(), 2 + 12 * count + 4)
                if (buf.size < 2 + 12 * count + 4) break
                // NewSubfileType bit 2 marks a transparency mask, which is one band of on/off and no picture
                var subfile = 0L
                for (i in 0 until count) {
                    val o = 2 + i * 12
                    if (u16(buf, o, le) == 254) { subfile = u32(buf, o + 8, le); break }
                }
                if (subfile and 4L == 0L) {
                    val geo = GeoTiff.open(source, jpeg, ifdOffset)
                    val base = levels.firstOrNull()
                    when {
                        geo == null -> {}
                        base == null -> levels.add(geo)
                        // an overview has no georeferencing of its own; one that is not smaller, or has other bands, is
                        // not an overview of this image
                        geo.samplesPerPixel == base.samplesPerPixel && geo.width < base.width && geo.height < base.height ->
                            levels.add(geo.placedUnder(base))
                    }
                }
                val nextPos = 2 + count * 12
                ifdOffset = u32(buf, nextPos, le).toInt()
            }
            levels.sortByDescending { it.width }

            if (levels.isEmpty()) return null
            return GeoTiffPyramid(levels)
        }

        private fun u16(b: ByteArray, o: Int, le: Boolean): Int {
            if (o + 1 >= b.size) return 0
            val a = b[o].toInt() and 0xFF
            val c = b[o + 1].toInt() and 0xFF
            return if (le) a or (c shl 8) else (a shl 8) or c
        }

        private fun u32(b: ByteArray, o: Int, le: Boolean): Long {
            if (o + 3 >= b.size) return 0
            var v = 0L
            if (le) for (i in 3 downTo 0) v = (v shl 8) or (b[o + i].toLong() and 0xFF)
            else for (i in 0 until 4) v = (v shl 8) or (b[o + i].toLong() and 0xFF)
            return v
        }
    }
}