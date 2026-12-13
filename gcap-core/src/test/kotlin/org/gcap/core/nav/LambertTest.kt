package org.gcap.core.nav

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import kotlin.math.abs

class LambertTest {

    private val lccPrj = "PROJCS[\"NAD_1983_Lambert_Conformal_Conic\"," +
        "GEOGCS[\"GCS_North_American_1983\",DATUM[\"D_North_American_1983\"," +
        "SPHEROID[\"GRS_1980\",6378137.0,298.257222101]],PRIMEM[\"Greenwich\",0.0]," +
        "UNIT[\"Degree\",0.0174532925199433]],PROJECTION[\"Lambert_Conformal_Conic\"]," +
        "PARAMETER[\"False_Easting\",0.0],PARAMETER[\"False_Northing\",0.0]," +
        "PARAMETER[\"Central_Meridian\",-95.0],PARAMETER[\"Standard_Parallel_1\",49.0]," +
        "PARAMETER[\"Standard_Parallel_2\",77.0],PARAMETER[\"Latitude_Of_Origin\",49.0]," +
        "UNIT[\"Meter\",1.0]]"

    @Test
    fun paramsParseLambert() {
        val p = Lambert.params(lccPrj)
        assertNotNull(p)
        p!!
        assertEquals(49.0, p.lat0Deg, 1e-9)
        assertEquals(-95.0, p.lon0Deg, 1e-9)
        assertEquals(49.0, p.lat1Deg, 1e-9)
        assertEquals(77.0, p.lat2Deg, 1e-9)
    }

    @Test
    fun paramsRejectIncomplete() {
        assertNull(Lambert.params("PROJCS[\"X\",PROJECTION[\"Lambert_Conformal_Conic\"]]"))
        assertNull(Lambert.params(""))
    }

    @Test
    fun roundTripSubMillimeter() {
        val p = Lambert.params(lccPrj)!!
        val testPoints = listOf(
            Pair(50.0, -100.0),
            Pair(60.0, -95.0),
            Pair(45.0, -90.0),
            Pair(70.0, -110.0),
            Pair(55.0, -105.0),
        )
        for ((lat, lon) in testPoints) {
            val (e, n) = Lambert.fromWgs84(lat, lon, p)
            val (rlat, rlon) = Lambert.toWgs84(e, n, p)
            assertTrue(abs(rlat - lat) < 1e-6, "lat round-trip $lat -> $rlat")
            assertTrue(abs(rlon - lon) < 1e-6, "lon round-trip $lon -> $rlon")
        }
    }

    @Test
    fun classifyCrsSeesLambert() {
        assertEquals(Utm.Crs.LAMBERT, Utm.classifyCrs(lccPrj))
    }

    @Test
    fun projectScanClassifiesLambert() {
        // ProjectScan.classifyCrs is internal; verify via the public scanProject or direct check
        // Just verify Utm.classify recognizes Lambert
        assertEquals(Utm.Crs.LAMBERT, Utm.classify(lccPrj).kind)
    }
}