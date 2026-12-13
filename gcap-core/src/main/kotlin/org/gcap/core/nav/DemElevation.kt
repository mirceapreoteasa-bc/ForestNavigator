package org.gcap.core.nav

import org.gcap.core.raster.ByteSource
import org.gcap.core.raster.DemTiff

/**
 * Ground height from a DEM, asked in the map's working UTM zone.
 *
 * The DEM may be in UTM (any zone), BC Albers or latitude/longitude; its CRS comes from the `.prj` beside it or, when
 * there is none, from the EPSG code inside the GeoTIFF. A DEM whose CRS cannot be told is refused rather than guessed:
 * a height read from the wrong place looks just as believable as the right one.
 */
class DemElevation private constructor(
    val name: String,
    private val dem: DemTiff,
    private val crs: Utm.LayerCrs,
    private val albers: Albers.Params?,
) {
    sealed class Loaded {
        class Ok(val elevation: DemElevation) : Loaded()
        class Refused(val name: String, val reason: String) : Loaded()
    }

    /** Ground height in metres at ([e], [n]) in UTM [zone], or null off the DEM or over no-data. */
    fun at(e: Double, n: Double, zone: Int): Double? {
        if (!e.isFinite() || !n.isFinite()) return null
        val xy = toDem(e, n, zone) ?: return null
        return try {
            dem.heightAt(xy.first, xy.second)
        } catch (t: Exception) {
            null
        }
    }

    private fun toDem(e: Double, n: Double, zone: Int): Pair<Double, Double>? = when (crs.kind) {
        Utm.Crs.UTM_METERS -> {
            if (crs.utmZone == zone && !crs.southern) e to n
            else {
                val (lat, lon) = Utm.utmToLatLon(e, n, zone)
                Utm.wgs84ToUtmZone(lat, lon, crs.utmZone)
            }
        }
        Utm.Crs.WGS84_DEGREES -> Utm.utmToLatLon(e, n, zone).let { (lat, lon) -> lon to lat }
        Utm.Crs.ALBERS -> albers?.let { p -> Utm.utmToLatLon(e, n, zone).let { (lat, lon) -> Albers.fromWgs84(lat, lon, p) } }
        else -> null
    }

    /** One line for the map report: name, cell size and CRS. */
    fun describe(): String {
        val cell = if (crs.kind == Utm.Crs.WGS84_DEGREES) "%.5f°".format(dem.pixelX) else "%.0f m".format(dem.pixelX)
        val where = when (crs.kind) {
            Utm.Crs.UTM_METERS -> "UTM ${crs.utmZone}"
            Utm.Crs.ALBERS -> "BC Albers"
            Utm.Crs.WGS84_DEGREES -> "lat/long"
            else -> crs.kind.name
        }
        return "$name (${dem.width} x ${dem.height}, $cell cells, $where)"
    }

    companion object {
        /** BC Albers (EPSG:3005), for a DEM that names the code but has no `.prj`. */
        val BC_ALBERS = Albers.Params(45.0, -126.0, 50.0, 58.5, 1_000_000.0, 0.0)

        /** True for a file name that says it holds heights: `dem.tif`, `cdem_10m.tif`, `TRIM_DTM.tif`, `elevation.tif`. */
        fun looksLikeDem(fileName: String): Boolean {
            val n = fileName.lowercase()
            if (!(n.endsWith(".tif") || n.endsWith(".tiff"))) return false
            val stem = n.substringBeforeLast('.')
            return Regex("(^|[^a-z])(c?dem|dtm|dsm|elev|elevation|height)([^a-z]|$)").containsMatchIn(stem) ||
                stem.contains("elevation")
        }

        fun load(name: String, source: ByteSource, prjText: String?): Loaded {
            val dem = when (val o = DemTiff.open(source)) {
                is DemTiff.Opened.Ok -> o.dem
                is DemTiff.Opened.Refused -> return Loaded.Refused(name, o.reason)
            }
            val crs = when {
                !prjText.isNullOrBlank() -> Utm.classify(prjText)
                dem.epsgCode != null -> Utm.classifyEpsg(dem.epsgCode)
                    ?: return Loaded.Refused(name, "EPSG:${dem.epsgCode} is not a CRS this app can convert to")
                else -> return Loaded.Refused(name, "no CRS: put its .prj beside it")
            }
            val albers = when {
                crs.kind != Utm.Crs.ALBERS -> null
                !prjText.isNullOrBlank() -> Albers.params(prjText) ?: return Loaded.Refused(name, "its Albers .prj is incomplete")
                else -> BC_ALBERS
            }
            if (crs.kind !in setOf(Utm.Crs.UTM_METERS, Utm.Crs.WGS84_DEGREES, Utm.Crs.ALBERS)) {
                return Loaded.Refused(name, "its CRS (${crs.kind}) is not supported for heights; use UTM, BC Albers or lat/long")
            }
            if (crs.linearScale != 1.0) return Loaded.Refused(name, "its CRS is not in metres")
            return Loaded.Ok(DemElevation(name, dem, crs, albers))
        }
    }
}
