package org.gcap.core.raster

import org.gcap.core.nav.Utm
import org.gcap.core.nav.Albers
import org.gcap.core.nav.Lambert
import org.gcap.core.nav.Mercator

/**
 * Inverse-mapping raster reprojection: warps a source raster from its native CRS
 * into the project's working UTM zone.
 *
 * For each destination pixel, computes the UTM coordinate, converts to WGS84,
 * then to the source raster's CRS, then to source pixel coordinates, and samples
 * the source raster (nearest-neighbor).
 */
object Reproject {

    enum class Mode { NEAREST, BILINEAR }

    data class Source(
        val raster: GeoTiff,
        val crs: Utm.Crs,
        val southern: Boolean = false,
        val albersParams: Albers.Params? = null,
        val lambertParams: Lambert.Params? = null,
    )

    fun utmToSourceCrs(
        easting: Double,
        northing: Double,
        workingZone: Int,
        source: Source,
    ): Pair<Double, Double>? {
        val (lat, lon) = Utm.utmToLatLon(easting, northing, workingZone, false)

        return when (source.crs) {
            Utm.Crs.WGS84_DEGREES -> lon to lat
            Utm.Crs.UTM_METERS -> {
                val (e, n) = Utm.wgs84ToUtmZone(lat, lon, workingZone)
                e to n
            }
            Utm.Crs.ALBERS -> {
                val params = source.albersParams ?: return null
                Albers.fromWgs84(lat, lon, params)
            }
            Utm.Crs.LAMBERT -> {
                val params = source.lambertParams ?: return null
                Lambert.fromWgs84(lat, lon, params)
            }
            Utm.Crs.MERCATOR -> Mercator.fromWgs84(lat, lon)
            else -> null
        }
    }

    fun reproject(
        source: Source,
        workingZone: Int,
        dstMinX: Double, dstMinY: Double,
        dstMaxX: Double, dstMaxY: Double,
        dstWidth: Int, dstHeight: Int,
        mode: Mode = Mode.NEAREST,
    ): ByteArray? {
        if (dstWidth <= 0 || dstHeight <= 0) return null

        val raster = source.raster
        val srcBbox = raster.worldBounds() ?: return null

        val result = ByteArray(dstWidth * dstHeight)

        val xScale = (dstMaxX - dstMinX) / dstWidth
        val yScale = (dstMaxY - dstMinY) / dstHeight

        for (dy in 0 until dstHeight) {
            for (dx in 0 until dstWidth) {
                val utmX = dstMinX + (dx + 0.5) * xScale
                val utmY = dstMaxY - (dy + 0.5) * yScale

                val srcCrs = utmToSourceCrs(utmX, utmY, workingZone, source) ?: continue

                if (srcCrs.first < srcBbox[0] || srcCrs.first > srcBbox[2] ||
                    srcCrs.second < srcBbox[1] || srcCrs.second > srcBbox[3]) {
                    result[dy * dstWidth + dx] = 0
                    continue
                }

                val (srcCol, srcRow) = raster.crsToPixel(srcCrs.first, srcCrs.second)

                if (srcCol < 0 || srcCol >= raster.width || srcRow < 0 || srcRow >= raster.height) {
                    result[dy * dstWidth + dx] = 0
                    continue
                }

                // Decode the source pixel from the raster
                val world = doubleArrayOf(
                    srcCrs.first - raster.pixelScaleX / 2,
                    srcCrs.second - raster.pixelScaleY / 2,
                    srcCrs.first + raster.pixelScaleX / 2,
                    srcCrs.second + raster.pixelScaleY / 2,
                )
                val buf = IntArray(4)
                val ok = raster.decodeWindow(world, 1, 1, buf)
                result[dy * dstWidth + dx] = if (ok) buf[0].toByte() else 0
            }
        }
        return result
    }

    fun sourceWindow(
        source: Source,
        workingZone: Int,
        dstMinX: Double, dstMinY: Double,
        dstMaxX: Double, dstMaxY: Double,
    ): IntArray? {
        val corners = listOf(
            dstMinX to dstMinY,
            dstMaxX to dstMinY,
            dstMaxX to dstMaxY,
            dstMinX to dstMaxY,
        )
        val srcPixels = corners.mapNotNull { (x, y) ->
            val srcCrs = utmToSourceCrs(x, y, workingZone, source) ?: return null
            val (col, row) = source.raster.crsToPixel(srcCrs.first, srcCrs.second)
            col to row
        }
        if (srcPixels.isEmpty()) return null

        val minCol = srcPixels.minOf { it.first }.coerceIn(0, source.raster.width - 1)
        val maxCol = srcPixels.maxOf { it.first }.coerceIn(0, source.raster.width - 1)
        val minRow = srcPixels.minOf { it.second }.coerceIn(0, source.raster.height - 1)
        val maxRow = srcPixels.maxOf { it.second }.coerceIn(0, source.raster.height - 1)

        return intArrayOf(minCol, minRow, maxCol, maxRow)
    }
}