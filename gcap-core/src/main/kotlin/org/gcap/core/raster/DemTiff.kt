package org.gcap.core.raster

import java.util.zip.Inflater
import kotlin.math.floor

/**
 * A digital elevation model read from a single-band GeoTIFF: heights, not colours.
 *
 * [GeoTiff] turns every sample into an 8-bit colour for drawing; a DEM holds 16- or 32-bit heights, often with
 * GDAL's predictors and a no-data value, so it gets its own reader. Only the blocks a lookup touches are read, and
 * a few are kept, so a province-sized file costs a handful of tiles of memory.
 *
 * Coordinates here are the DEM's own CRS; [org.gcap.core.nav.DemElevation] converts from the map.
 */
class DemTiff private constructor(
    private val source: ByteSource,
    val width: Int,
    val height: Int,
    private val bits: Int,
    /** TIFF SampleFormat: 1 unsigned, 2 signed, 3 floating point. */
    private val format: Int,
    val compression: Int,
    private val predictor: Int,
    private val littleEndian: Boolean,
    private val offsets: LongArray,
    private val counts: LongArray,
    private val blockRows: Int,
    private val blockCols: Int,
    private val tiled: Boolean,
    /** Ground size of one pixel. */
    val pixelX: Double,
    val pixelY: Double,
    /** Outer top-left corner of the raster in its CRS. */
    val left: Double,
    val top: Double,
    val noData: Double?,
    val epsgCode: Int?,
) {
    sealed class Opened {
        class Ok(val dem: DemTiff) : Opened()
        class Refused(val reason: String) : Opened()
    }

    val right: Double get() = left + width * pixelX
    val bottom: Double get() = top - height * pixelY

    private val bytesPerSample = bits / 8
    private val blocksAcross = if (tiled) (width + blockCols - 1) / blockCols else 1

    private val cache = object : LinkedHashMap<Int, FloatArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, FloatArray>?): Boolean = size > CACHE_BLOCKS
    }

    /** The height of pixel ([col], [row]), or null outside the raster, at no-data or when its block cannot be read. */
    @Synchronized
    fun pixel(col: Int, row: Int): Float? {
        if (col < 0 || row < 0 || col >= width || row >= height) return null
        val bRow = row / blockRows
        val bCol = if (tiled) col / blockCols else 0
        val index = bRow * blocksAcross + bCol
        val block = cache[index] ?: decodeBlock(index)?.also { cache[index] = it } ?: return null
        val v = block[(row - bRow * blockRows) * blockCols + (col - bCol * blockCols)]
        if (v.isNaN() || v < -1e30f) return null
        if (noData != null && (v.toDouble() == noData || kotlin.math.abs(v - noData) < 1e-3)) return null
        return v
    }

    /**
     * Height at ([x], [y]) in the DEM's CRS, interpolated between the four nearest pixel centres. A no-data pixel among
     * them is left out and the rest re-weighted, so the edge of a clipped DEM still answers. Null off the raster.
     */
    fun heightAt(x: Double, y: Double): Double? {
        if (!x.isFinite() || !y.isFinite() || x < left || x > right || y > top || y < bottom) return null
        val fc = (x - left) / pixelX - 0.5
        val fr = (top - y) / pixelY - 0.5
        val c0 = floor(fc).toInt()
        val r0 = floor(fr).toInt()
        val tx = fc - c0
        val ty = fr - r0
        var sum = 0.0
        var wsum = 0.0
        for (dr in 0..1) for (dc in 0..1) {
            val w = (if (dc == 0) 1 - tx else tx) * (if (dr == 0) 1 - ty else ty)
            if (w <= 0.0) continue
            val v = pixel(c0 + dc, r0 + dr) ?: continue
            sum += w * v
            wsum += w
        }
        return if (wsum > 1e-9) sum / wsum else null
    }

    private fun decodeBlock(index: Int): FloatArray? {
        if (index < 0 || index >= offsets.size) return null
        val len = counts[index]
        if (len <= 0 || len > MAX_BLOCK_BYTES) return null
        val raw = source.read(offsets[index], len.toInt())
        if (raw.isEmpty()) return null
        val samples = blockCols * blockRows
        val expected = samples * bytesPerSample
        val bytes = when (compression) {
            1 -> raw
            8, 32946 -> inflate(raw, expected)
            5 -> lzw(raw, expected)
            else -> return null
        }
        if (bytes.size < expected) {
            // a last strip is often short: pad so the indexing stays simple
            if (tiled || bytes.isEmpty()) return null
        }
        val buf = if (bytes.size >= expected) bytes else bytes.copyOf(expected)
        if (predictor == 3) undoFloatPredictor(buf)
        val out = FloatArray(samples)
        for (i in 0 until samples) out[i] = value(buf, i * bytesPerSample)
        if (predictor == 2) undoHorizontal(out)
        return out
    }

    private fun value(b: ByteArray, o: Int): Float {
        // after the float predictor the bytes are big-endian whatever the file says
        val le = littleEndian && predictor != 3
        fun u(i: Int) = b[o + i].toLong() and 0xFF
        val raw: Long = when (bytesPerSample) {
            1 -> u(0)
            2 -> if (le) u(0) or (u(1) shl 8) else (u(0) shl 8) or u(1)
            4 -> if (le) u(0) or (u(1) shl 8) or (u(2) shl 16) or (u(3) shl 24)
                 else (u(0) shl 24) or (u(1) shl 16) or (u(2) shl 8) or u(3)
            else -> {
                var v = 0L
                for (i in 0 until 8) v = v or (u(if (le) i else 7 - i) shl (8 * i))
                v
            }
        }
        return when (format) {
            3 -> if (bytesPerSample == 4) Float.fromBits(raw.toInt()) else Double.fromBits(raw).toFloat()
            2 -> when (bytesPerSample) {
                1 -> raw.toByte().toFloat()
                2 -> raw.toShort().toFloat()
                4 -> raw.toInt().toFloat()
                else -> raw.toFloat()
            }
            else -> raw.toFloat()
        }
    }

    /** Predictor 2: each sample was stored as the difference from the one to its left, in the sample's own width. */
    private fun undoHorizontal(v: FloatArray) {
        val mask = when (bytesPerSample) { 1 -> 0xFFL; 2 -> 0xFFFFL; 4 -> 0xFFFFFFFFL; else -> -1L }
        for (r in 0 until blockRows) {
            val base = r * blockCols
            var acc = v[base].toLong()
            for (c in 1 until blockCols) {
                acc = (acc + v[base + c].toLong()) and mask
                v[base + c] = when {
                    format == 2 && bytesPerSample == 1 -> acc.toByte().toFloat()
                    format == 2 && bytesPerSample == 2 -> acc.toShort().toFloat()
                    format == 2 && bytesPerSample == 4 -> acc.toInt().toFloat()
                    else -> acc.toFloat()
                }
            }
        }
    }

    /** Predictor 3: bytes differenced along the row, then split into planes by significance (most significant first). */
    private fun undoFloatPredictor(b: ByteArray) {
        val rowBytes = blockCols * bytesPerSample
        val tmp = ByteArray(rowBytes)
        for (r in 0 until blockRows) {
            val base = r * rowBytes
            if (base + rowBytes > b.size) break
            for (i in 1 until rowBytes) b[base + i] = (b[base + i] + b[base + i - 1]).toByte()
            for (c in 0 until blockCols) for (k in 0 until bytesPerSample) {
                tmp[c * bytesPerSample + k] = b[base + k * blockCols + c]
            }
            System.arraycopy(tmp, 0, b, base, rowBytes)
        }
    }

    private fun inflate(raw: ByteArray, expected: Int): ByteArray {
        val inf = Inflater()
        val out = ByteArray(expected)
        try {
            inf.setInput(raw)
            var n = 0
            while (n < expected && !inf.finished()) {
                val got = inf.inflate(out, n, expected - n)
                if (got <= 0 && (inf.needsInput() || inf.needsDictionary())) break
                n += got
            }
            return if (n == expected) out else out.copyOf(n)
        } catch (e: Exception) {
            return ByteArray(0)
        } finally {
            inf.end()
        }
    }

    private fun lzw(raw: ByteArray, expected: Int): ByteArray {
        val ints = IntArray(expected)
        val n = TiffLzw.decode(raw, ints, 1)
        return ByteArray(n.coerceAtMost(expected)) { ints[it].toByte() }
    }

    companion object {
        private const val CACHE_BLOCKS = 16
        /** One block larger than this is refused: a DEM written as a single strip would be read whole. */
        const val MAX_BLOCK_BYTES = 48L * 1024 * 1024
        private const val TILE_ADVICE = "gdal_translate -co TILED=YES -co COMPRESS=DEFLATE -co PREDICTOR=2 in.tif dem.tif"

        fun open(source: ByteSource): Opened {
            val head = source.read(0, 8)
            if (head.size < 8) return Opened.Refused("not a TIFF")
            val le = when {
                head[0] == 'I'.code.toByte() && head[1] == 'I'.code.toByte() -> true
                head[0] == 'M'.code.toByte() && head[1] == 'M'.code.toByte() -> false
                else -> return Opened.Refused("not a TIFF")
            }
            if (u16(head, 2, le) != 42) return Opened.Refused("BigTIFF or not a TIFF; save it as a plain GeoTIFF")
            val ifd = u32(head, 4, le)
            if (ifd <= 0 || ifd >= source.size()) return Opened.Refused("damaged TIFF header")
            val countBytes = source.read(ifd, 2)
            if (countBytes.size < 2) return Opened.Refused("damaged TIFF directory")
            val count = u16(countBytes, 0, le)
            if (count <= 0 || count > 4096) return Opened.Refused("damaged TIFF directory")
            val dir = source.read(ifd, 2 + 12 * count)
            if (dir.size < 2 + 12 * count) return Opened.Refused("damaged TIFF directory")

            fun entry(tag: Int): Int {
                for (i in 0 until count) if (u16(dir, 2 + i * 12, le) == tag) return 2 + i * 12
                return -1
            }
            fun data(tag: Int): Pair<Int, ByteArray>? {
                val o = entry(tag)
                if (o < 0) return null
                val type = u16(dir, o + 2, le)
                val n = u32(dir, o + 4, le)
                val size = typeSize(type) * n
                if (size <= 0 || size > 64L * 1024 * 1024) return null
                val bytes = if (size <= 4) dir.copyOfRange(o + 8, o + 8 + size.toInt())
                else {
                    val at = u32(dir, o + 8, le)
                    if (at < 0 || at + size > source.size()) return null
                    source.read(at, size.toInt())
                }
                return type to bytes
            }
            fun longs(tag: Int): LongArray? {
                val (type, b) = data(tag) ?: return null
                val sz = typeSize(type).toInt()
                return LongArray(b.size / sz) { i ->
                    when (type) {
                        3 -> u16(b, i * 2, le).toLong()
                        4 -> u32(b, i * 4, le)
                        1 -> (b[i].toLong() and 0xFF)
                        else -> 0L
                    }
                }
            }
            fun one(tag: Int): Long? = longs(tag)?.firstOrNull()
            fun doubles(tag: Int): DoubleArray? {
                val (type, b) = data(tag) ?: return null
                if (type != 12) return null
                return DoubleArray(b.size / 8) { Double.fromBits(u64(b, it * 8, le)) }
            }

            val w = one(256)?.toInt() ?: return Opened.Refused("no width")
            val h = one(257)?.toInt() ?: return Opened.Refused("no height")
            if (w <= 0 || h <= 0) return Opened.Refused("empty raster")
            val spp = one(277)?.toInt() ?: 1
            if (spp != 1) return Opened.Refused("$spp bands; a DEM has one band of heights")
            val bits = one(258)?.toInt() ?: 1
            val format = one(339)?.toInt() ?: 1
            val okType = (format == 3 && (bits == 32 || bits == 64)) || (format in 1..2 && bits in listOf(8, 16, 32))
            if (!okType) return Opened.Refused("$bits-bit samples of format $format; expected 16/32-bit integers or 32-bit floats")
            if (bits == 8) return Opened.Refused("8-bit samples: an image, not heights")
            val comp = one(259)?.toInt() ?: 1
            if (comp !in listOf(1, 5, 8, 32946)) return Opened.Refused("compression $comp; re-save with $TILE_ADVICE")
            val pred = one(317)?.toInt() ?: 1
            if (pred !in 1..3) return Opened.Refused("predictor $pred is not supported")

            val tw = one(322)?.toInt()
            val th = one(323)?.toInt()
            val tiled = tw != null && th != null && tw > 0 && th > 0 && entry(324) >= 0
            val offs = longs(if (tiled) 324 else 273) ?: return Opened.Refused("no image data")
            val cnts = longs(if (tiled) 325 else 279) ?: return Opened.Refused("no image data sizes")
            if (offs.size != cnts.size || offs.isEmpty()) return Opened.Refused("damaged image data table")
            val rows = if (tiled) th!! else (one(278)?.toInt() ?: h).coerceIn(1, h)
            val cols = if (tiled) tw!! else w
            if (cols.toLong() * rows * (bits / 8) > MAX_BLOCK_BYTES) {
                return Opened.Refused("stored as one huge strip; re-save tiled with $TILE_ADVICE")
            }

            val scale = doubles(33550)
            val tie = doubles(33922)
            if (scale == null || scale.size < 2 || tie == null || tie.size < 6 || scale[0] <= 0 || scale[1] <= 0) {
                return Opened.Refused("no georeferencing (pixel size and tie point)")
            }
            var epsg: Int? = null
            var pixelIsPoint = false
            longs(34735)?.let { k ->
                if (k.size >= 4) {
                    val n = k[3].toInt()
                    for (i in 0 until n) {
                        val at = 4 + i * 4
                        if (at + 3 >= k.size) break
                        val id = k[at].toInt(); val loc = k[at + 1].toInt(); val v = k[at + 3].toInt()
                        if (loc != 0) continue
                        when (id) {
                            1025 -> pixelIsPoint = v == 2
                            3072 -> if (v in 1..32766) epsg = v
                            2048 -> if (epsg == null && v in 1..32766) epsg = v
                        }
                    }
                }
            }
            // A tie point names the corner of its pixel (PixelIsArea) or its centre (PixelIsPoint).
            val shift = if (pixelIsPoint) 0.5 else 0.0
            val left = tie[3] - (tie[0] + shift) * scale[0]
            val top = tie[4] + (tie[1] + shift) * scale[1]
            val nodata = data(42113)?.second?.toString(Charsets.US_ASCII)?.trim('\u0000', ' ')?.toDoubleOrNull()

            return Opened.Ok(
                DemTiff(source, w, h, bits, format, comp, pred, le, offs, cnts, rows, cols, tiled,
                    scale[0], scale[1], left, top, nodata, epsg),
            )
        }

        private fun typeSize(type: Int): Long = when (type) {
            1, 2, 6, 7 -> 1
            3, 8 -> 2
            4, 9, 11 -> 4
            5, 10, 12, 16 -> 8
            else -> 1
        }

        private fun u16(b: ByteArray, o: Int, le: Boolean): Int {
            val a = b[o].toInt() and 0xFF
            val c = b[o + 1].toInt() and 0xFF
            return if (le) a or (c shl 8) else (a shl 8) or c
        }

        private fun u32(b: ByteArray, o: Int, le: Boolean): Long {
            var v = 0L
            for (i in 0 until 4) v = v or ((b[o + (if (le) i else 3 - i)].toLong() and 0xFF) shl (8 * i))
            return v
        }

        private fun u64(b: ByteArray, o: Int, le: Boolean): Long {
            var v = 0L
            for (i in 0 until 8) v = v or ((b[o + (if (le) i else 7 - i)].toLong() and 0xFF) shl (8 * i))
            return v
        }
    }
}
