package org.gcap.core.nav

import kotlin.math.*

/**
 * Web Mercator / Pseudo Mercator (EPSG:3857) on a sphere of radius R = 6378137.0 m.
 * Used for web basemaps and some vector data. Latitudes are clamped to
 * ±85.05112878° to prevent infinity at the poles.
 */
object Mercator {

    const val R = 6378137.0
    const val MAX_LAT = 85.05112878

    /** Generate ESRI WKT .prj text for Web Mercator. */
    fun toWkt(): String = "PROJCS[\"WGS_1984_Web_Mercator_Auxiliary_Sphere\",GEOGCS[\"GCS_WGS_1984\",DATUM[\"D_WGS_1984\",SPHEROID[\"WGS_1984\",6378137.0,298.257223563]],PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199433]],PROJECTION[\"Mercator_Auxiliary_Sphere\"],PARAMETER[\"False_Easting\",0.0],PARAMETER[\"False_Northing\",0.0],PARAMETER[\"Central_Meridian\",0.0],PARAMETER[\"Standard_Parallel_1\",0.0],PARAMETER[\"Auxiliary_Sphere_Type\",0.0],UNIT[\"Meter\",1.0]]"

    /** (lat, lon) degrees → Web Mercator metres. */
    fun fromWgs84(latDeg: Double, lonDeg: Double): Pair<Double, Double> {
        val lat = latDeg.coerceIn(-MAX_LAT, MAX_LAT)
        val lon = lonDeg
        val x = Math.toRadians(lon) * R
        val y = R * kotlin.math.ln(kotlin.math.tan(Math.PI / 4.0 + Math.toRadians(lat) / 2.0))
        return x to y
    }

    /** Web Mercator metres → (lat, lon) degrees. */
    fun toWgs84(x: Double, y: Double): Pair<Double, Double> {
        val lon = Math.toDegrees(x / R)
        val lat = Math.toDegrees(2.0 * kotlin.math.atan(kotlin.math.exp(y / R)) - Math.PI / 2.0)
        return lat.coerceIn(-MAX_LAT, MAX_LAT) to lon
    }
}