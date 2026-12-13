package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class UtmDeclaredZoneTest {

    private val geographic = """GEOGCS["GCS_WGS_1984",DATUM["D_WGS_1984",SPHEROID["WGS_1984",6378137.0,298.257223563]],PRIMEM["Greenwich",0.0],UNIT["Degree",0.0174532925199433]]"""

    private fun utm(zone: Int) =
        """PROJCS["NAD_1983_UTM_Zone_${zone}N",GEOGCS["GCS_North_American_1983",DATUM["D_North_American_1983",SPHEROID["GRS_1980",6378137.0,298.257222101]],PRIMEM["Greenwich",0.0],UNIT["Degree",0.0174532925199433]],PROJECTION["Transverse_Mercator"],PARAMETER["Central_Meridian",${zone * 6 - 183}.0],UNIT["Meter",1.0]]"""

    @Test fun aNamedZoneIsRead() {
        assertEquals(10, Utm.declaredZone(utm(10)))
        assertEquals(9, Utm.declaredZone(utm(9)))
        assertEquals(33, Utm.declaredZone("WGS 84 / UTM zone 33N"))
    }

    @Test fun anEpsgCodeIsRead() {
        assertEquals(9, Utm.declaredZone("""PROJCS["x",AUTHORITY["EPSG","32609"]]"""))
        assertEquals(10, Utm.declaredZone("EPSG:26910"))
    }

    @Test fun aTransverseMercatorWithACentralMeridianIsRead() {
        val tm = """PROJCS["Custom",GEOGCS["GCS_North_American_1983"],PROJECTION["Transverse_Mercator"],PARAMETER["Central_Meridian",-129.0],PARAMETER["Scale_Factor",0.9996],UNIT["Meter",1.0]]"""
        assertEquals(9, Utm.declaredZone(tm))
    }

    @Test fun nothingIsDeclaredWhereClassifyWouldOnlyAssume() {
        assertNull(Utm.declaredZone(null))
        assertNull(Utm.declaredZone(""))
        assertNull(Utm.declaredZone("   \n"))
        assertNull(Utm.declaredZone(geographic))
        // a Transverse Mercator in metres with no readable meridian: classify() assumes zone 10 here
        val noMeridian = """PROJCS["Custom",PROJECTION["Transverse_Mercator"],UNIT["Meter",1.0]]"""
        assertEquals(Utm.ASSUMED_ZONE, Utm.classify(noMeridian).utmZone)
        assertNull(Utm.declaredZone(noMeridian))
        assertEquals(Utm.ASSUMED_ZONE, Utm.classify("").utmZone)
    }
}
