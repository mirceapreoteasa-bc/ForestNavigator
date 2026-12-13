package org.forestnav.app.map

import org.gcap.core.nav.Utm
import org.junit.Assert.*
import org.junit.Test

class LayerStyleCrsTest {

    @Test
    fun crsFieldsSerializeAndDeserialize() {
        val spec = LayerStyle.LayerSpec(
            name = "roads.shp",
            crsKind = "UTM_METERS",
            crsZone = 10,
            crsSouthern = false,
            crsEpsg = 32610,
            crsPrj = "PROJCS[\"WGS 84 UTM Zone 10N\"]",
            crsLinearScale = 1.0,
        )
        val json = LayerStyle.toJson(listOf(spec))
        val parsed = LayerStyle.parseProject(json)
        assertEquals(1, parsed.size)
        val s = parsed[0]
        assertEquals("UTM_METERS", s.crsKind)
        assertEquals(10, s.crsZone)
        assertEquals(false, s.crsSouthern)
        assertEquals(32610, s.crsEpsg)
        assertEquals("PROJCS[\"WGS 84 UTM Zone 10N\"]", s.crsPrj)
        assertEquals(1.0, s.crsLinearScale!!, 1e-9)
    }

    @Test
    fun crsFieldsBackwardCompatible() {
        val oldJson = """{"layers":[{"name":"roads.shp","visible":true,"editable":false,"symbol":"","color":"","size":null,"label":"","labelSize":null}]}"""
        val parsed = LayerStyle.parseProject(oldJson)
        assertEquals(1, parsed.size)
        val s = parsed[0]
        assertNull(s.crsKind)
        assertNull(s.crsZone)
        assertNull(s.crsSouthern)
        assertNull(s.crsEpsg)
        assertNull(s.crsPrj)
        assertNull(s.crsLinearScale)
    }

    @Test
    fun toLayerCrsReturnsNullWhenNotSet() {
        val spec = LayerStyle.LayerSpec(name = "roads.shp")
        assertNull(LayerStyle.toLayerCrs(spec))
    }

    @Test
    fun toLayerCrsReturnsCorrectCrs() {
        val spec = LayerStyle.LayerSpec(
            name = "roads.shp",
            crsKind = "UTM_METERS",
            crsZone = 10,
            crsSouthern = true,
        )
        val lc = LayerStyle.toLayerCrs(spec)
        assertNotNull(lc)
        assertEquals(Utm.Crs.UTM_METERS, lc!!.kind)
        assertEquals(10, lc.utmZone)
        assertEquals(true, lc.southern)
    }

    @Test
    fun withCrsSetsAllFields() {
        val spec = LayerStyle.LayerSpec(name = "roads.shp")
        val lc = Utm.LayerCrs(Utm.Crs.ALBERS, 0, false, 1.0)
        val updated = LayerStyle.withCrs(spec, lc, epsg = 3005, prj = "PROJCS[\"BC Albers\"]")
        assertEquals("ALBERS", updated.crsKind)
        assertNull(updated.crsZone)
        assertNull(updated.crsSouthern)
        assertEquals(3005, updated.crsEpsg)
        assertEquals("PROJCS[\"BC Albers\"]", updated.crsPrj)
        assertEquals(1.0, updated.crsLinearScale!!, 1e-9)
    }

    @Test
    fun savedCrsOverrideTakesPrecedence() {
        val json = """{"layers":[{"name":"roads.shp","visible":true,"editable":false,"symbol":"","color":"","size":null,"label":"","labelSize":null,"crsKind":"ALBERS","crsZone":null,"crsSouthern":null,"crsEpsg":3005,"crsPrj":null,"crsLinearScale":null}]}"""
        val parsed = LayerStyle.parseProject(json)
        assertEquals(1, parsed.size)
        val lc = LayerStyle.toLayerCrs(parsed[0])
        assertNotNull(lc)
        assertEquals(Utm.Crs.ALBERS, lc!!.kind)
    }

    @Test
    fun crsFieldsRoundTrip() {
        val original = LayerStyle.LayerSpec(
            name = "test.shp",
            crsKind = "LAMBERT",
            crsPrj = "PROJCS[\"Lambert\"]",
        )
        val json = LayerStyle.toJson(listOf(original))
        val parsed = LayerStyle.parseProject(json)
        assertEquals(1, parsed.size)
        val roundTripped = parsed[0]
        assertEquals(original.crsKind, roundTripped.crsKind)
        assertEquals(original.crsZone, roundTripped.crsZone)
        assertEquals(original.crsSouthern, roundTripped.crsSouthern)
        assertEquals(original.crsEpsg, roundTripped.crsEpsg)
        assertEquals(original.crsPrj, roundTripped.crsPrj)
        assertEquals(original.crsLinearScale, roundTripped.crsLinearScale)
    }
}