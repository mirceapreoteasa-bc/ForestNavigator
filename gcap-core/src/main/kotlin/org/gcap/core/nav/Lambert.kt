package org.gcap.core.nav

import kotlin.math.*

/**
 * Lambert Conformal Conic (Snyder) on GRS80, for regional BC products such as
 * BC TRIM. Parameters come from the layer's own .prj (STANDARD_PARALLEL_1/2,
 * CENTRAL_MERIDIAN, LATITUDE_OF_ORIGIN, FALSE_EASTING/NORTHING); NAD83 is
 * treated as WGS84 (1–2 m, the same standing practice as the UTM/Albers code).
 * Angles in degrees at the boundary, radians internally.
 */
object Lambert {

    /** Generate ESRI WKT .prj text for Lambert (preserving original if available). */
    fun toWkt(p: Params? = null): String {
        if (p == null) return "PROJCS[\"Lambert_Conformal_Conic\",GEOGCS[\"GCS_WGS_1984\",DATUM[\"D_WGS_1984\",SPHEROID[\"WGS_1984\",6378137.0,298.257223563]],PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199433]],PROJECTION[\"Lambert_Conformal_Conic\"],PARAMETER[\"False_Easting\",0.0],PARAMETER[\"False_Northing\",0.0],PARAMETER[\"Central_Meridian\",-95.0],PARAMETER[\"Standard_Parallel_1\",49.0],PARAMETER[\"Standard_Parallel_2\",77.0],PARAMETER[\"Latitude_Of_Origin\",49.0],UNIT[\"Meter\",1.0]]"
        return "PROJCS[\"Lambert_Conformal_Conic\",GEOGCS[\"GCS_WGS_1984\",DATUM[\"D_WGS_1984\",SPHEROID[\"WGS_1984\",6378137.0,298.257223563]],PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199433]],PROJECTION[\"Lambert_Conformal_Conic\"],PARAMETER[\"False_Easting\",${p.fe}],PARAMETER[\"False_Northing\",${p.fn}],PARAMETER[\"Central_Meridian\",${p.lon0Deg}],PARAMETER[\"Standard_Parallel_1\",${p.lat1Deg}],PARAMETER[\"Standard_Parallel_2\",${p.lat2Deg}],PARAMETER[\"Latitude_Of_Origin\",${p.lat0Deg}],UNIT[\"Meter\",1.0]]"
    }

    data class Params(
        val lat0Deg: Double,
        val lon0Deg: Double,
        val lat1Deg: Double,
        val lat2Deg: Double,
        val fe: Double,
        val fn: Double,
    )

    private const val A = 6378137.0
    private const val F = 1.0 / 298.257223563
    private val e2 = F * (2 - F)
    private val ecc = sqrt(e2)

    /** Parse projection parameters from .prj text; null when incomplete. */
    fun params(prjText: String): Params? {
        fun num(key: String): Double? {
            val m = Regex(
                Regex.escape(key) + "\"\\s*,\\s*(-?\\d+(?:\\.\\d+)?)",
                RegexOption.IGNORE_CASE,
            ).find(prjText)
            return m?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        }
        val lat0 = num("LATITUDE_OF_ORIGIN") ?: return null
        val lon0 = num("CENTRAL_MERIDIAN") ?: return null
        val lat1 = num("STANDARD_PARALLEL_1") ?: return null
        val lat2 = num("STANDARD_PARALLEL_2") ?: return null
        val fe = num("FALSE_EASTING") ?: return null
        val fn = num("FALSE_NORTHING") ?: return null
        return Params(lat0, lon0, lat1, lat2, fe, fn)
    }

    private fun isometricLat(phi: Double): Double {
        val s = sin(phi)
        val es = ecc * s
        return tan(Math.PI / 4.0 - phi / 2.0) / Math.pow((1.0 - es) / (1.0 + es), ecc / 2.0)
    }

    private fun meridianFactor(phi: Double): Double {
        val s = sin(phi)
        return cos(phi) / sqrt(1.0 - e2 * s * s)
    }

    /** (lat, lon) degrees → Lambert metres. */
    fun fromWgs84(latDeg: Double, lonDeg: Double, p: Params): Pair<Double, Double> {
        val phi = Math.toRadians(latDeg)
        val lambda = Math.toRadians(lonDeg)
        val phi0 = Math.toRadians(p.lat0Deg)
        val lambda0 = Math.toRadians(p.lon0Deg)
        val phi1 = Math.toRadians(p.lat1Deg)
        val phi2 = Math.toRadians(p.lat2Deg)

        val t = isometricLat(phi)
        val t0 = isometricLat(phi0)
        val t1 = isometricLat(phi1)
        val t2 = isometricLat(phi2)

        val m1 = meridianFactor(phi1)
        val m2 = meridianFactor(phi2)

        val n = if (abs(phi1 - phi2) < 1e-10) sin(phi1)
        else (ln(m1) - ln(m2)) / (ln(t1) - ln(t2))

        val F = m1 / (n * Math.pow(t1, n))
        val rho = A * F * Math.pow(t, n)
        val rho0 = A * F * Math.pow(t0, n)
        val theta = n * (lambda - lambda0)

        val e = p.fe + rho * sin(theta)
        val n_ = p.fn + rho0 - rho * cos(theta)
        return e to n_
    }

    /** Lambert metres → (lat, lon) degrees. */
    fun toWgs84(e: Double, n: Double, p: Params): Pair<Double, Double> {
        val phi0 = Math.toRadians(p.lat0Deg)
        val lambda0 = Math.toRadians(p.lon0Deg)
        val phi1 = Math.toRadians(p.lat1Deg)
        val phi2 = Math.toRadians(p.lat2Deg)

        val t0 = isometricLat(phi0)
        val t1 = isometricLat(phi1)
        val t2 = isometricLat(phi2)

        val m1 = meridianFactor(phi1)
        val m2 = meridianFactor(phi2)

        val n_const = if (abs(phi1 - phi2) < 1e-10) sin(phi1)
        else (ln(m1) - ln(m2)) / (ln(t1) - ln(t2))

        val F = m1 / (n_const * Math.pow(t1, n_const))
        val rho0 = A * F * Math.pow(t0, n_const)

        val dx = e - p.fe
        val dy = rho0 - (n - p.fn)
        val rho = sqrt(dx * dx + dy * dy)

        if (rho < 1e-10) return Math.toDegrees(phi0) to Math.toDegrees(lambda0)

        val theta = atan2(dx, dy)
        val t = Math.pow(rho / (A * F), 1.0 / n_const)

        var phi = Math.PI / 2.0 - 2.0 * atan(t)
        repeat(50) {
            val es = ecc * sin(phi)
            val tPhi = tan(Math.PI / 4.0 - phi / 2.0) / Math.pow((1.0 - es) / (1.0 + es), ecc / 2.0)
            val h = 1e-12
            val es2 = ecc * sin(phi + h)
            val tPhi2 = tan(Math.PI / 4.0 - (phi + h) / 2.0) / Math.pow((1.0 - es2) / (1.0 + es2), ecc / 2.0)
            val deriv = (tPhi2 - tPhi) / h
            phi -= (tPhi - t) / deriv
        }

        val lambda = lambda0 + theta / n_const
        return Math.toDegrees(phi) to Math.toDegrees(lambda)
    }
}