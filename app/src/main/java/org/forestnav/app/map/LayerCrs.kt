package org.forestnav.app.map
import org.gcap.core.nav.Albers
import org.gcap.core.nav.Lambert
import org.gcap.core.nav.Mercator
import org.gcap.core.nav.Utm

/**
 * What coordinate system a layer's own `.prj` declares.
 *
 * The survey folder is genuinely mixed: `points.shp` from the point collector app is in
 * WGS84 degrees while `ground_call.shp` and `xgv_mp.shp` are UTM metres. A new point
 * therefore has to be written in whichever system the *target layer* already uses, or it
 * lands tens of degrees away from everything else while still opening cleanly.
 */
object LayerCrs {

    /**
     * True when [prj] describes geographic coordinates.
     *
     * Tested for the absence of a `PROJECTION[` element rather than the presence of
     * "Degree": projected WKT embeds a `GEOGCS` block carrying `UNIT["Degree", ...]`, so
     * a substring test mistakes a good UTM projection for a geographic one.
     */
    fun isGeographic(prj: String?): Boolean {
        val t = prj?.trim().orEmpty()
        if (t.isEmpty()) return false
        return t.contains("GEOGCS", true) && !t.contains("PROJECTION[", true)
    }

    /**
     * [e], [n] in working-zone metres, expressed the way [prj] stores them.
     *
     * A geographic layer gets (lon, lat) in degrees, which is the axis order shapefiles
     * use for X and Y. A projected layer, or one with no `.prj` at all, is passed through
     * unchanged so a missing declaration never silently moves data.
     */
    fun toLayerCoords(e: Double, n: Double, zone: Int, prj: String?): DoubleArray {
        val scale = Utm.detectLinearScale(prj)
        if (isGeographic(prj)) {
            val (lat, lon) = Utm.utmToLatLon(e, n, zone, Utm.isSouthernHemisphere(prj))
            return doubleArrayOf(lon, lat)
        }
        val params = prj?.let { Albers.params(it) }
        if (params != null) {
            val (lat, lon) = Utm.utmToLatLon(e, n, zone)
            val (ae, an) = Albers.fromWgs84(lat, lon, params)
            return doubleArrayOf(ae / scale, an / scale)
        }
        val lambertParams = prj?.let { Lambert.params(it) }
        if (lambertParams != null) {
            val (lat, lon) = Utm.utmToLatLon(e, n, zone)
            val (le, ln) = Lambert.fromWgs84(lat, lon, lambertParams)
            return doubleArrayOf(le / scale, ln / scale)
        }
        if (prj != null && prj.uppercase().contains("MERCATOR") && !prj.uppercase().contains("TRANSVERSE") ) {
            val (lat, lon) = Utm.utmToLatLon(e, n, zone)
            val (me, mn) = Mercator.fromWgs84(lat, lon)
            return doubleArrayOf(me / scale, mn / scale)
        }
        // UTM or unknown: apply scale
        return doubleArrayOf(e / scale, n / scale)
    }

    /** The `.prj` text of [layer] in [dir], or null when it has none. */
    fun prjOf(dir: MapFileDir, layer: String): String? {
        val stem = layer.substringBeforeLast('.')
        val hit = dir.listFiles().firstOrNull {
            it.substringBeforeLast('.').equals(stem, true) && it.endsWith(".prj", true)
        } ?: return null
        return dir.readFile(hit)?.toString(Charsets.UTF_8)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** True when [layer] stores geographic coordinates. */
    fun isGeographic(dir: MapFileDir, layer: String): Boolean = isGeographic(prjOf(dir, layer))
}