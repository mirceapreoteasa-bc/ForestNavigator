package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.gcap.core.nav.FlightPlanExport as Export

class FlightPlanExportTest {

    private val utm10 = """PROJCS["NAD_1983_UTM_Zone_10N",GEOGCS["GCS_North_American_1983"],PROJECTION["Transverse_Mercator"],UNIT["Meter",1.0]]"""
    private val utm9 = utm10.replace("Zone_10N", "Zone_9N")
    private val geographic = """GEOGCS["GCS_WGS_1984",DATUM["D_WGS_1984"],PRIMEM["Greenwich",0.0],UNIT["Degree",0.0174532925199433]]"""

    // ---- the coordinate-system check ---------------------------------------

    @Test fun aMatchingZoneIsAccepted() {
        val c = Export.checkZone("Air_Calls_YR_4", utm10, 10)
        assertTrue(c is Export.ZoneCheck.Ok)
        c as Export.ZoneCheck.Ok
        assertEquals(10, c.zone)
        assertEquals(utm10, c.prj)
    }

    @Test fun aMissingOrEmptyPrjIsRefusedNotGuessed() {
        for (blank in listOf(null, "", "   \n ")) {
            val c = Export.checkZone("Air_Calls_YR_4", blank, 10)
            assertTrue(c is Export.ZoneCheck.Refused, "for [$blank]")
            val why = (c as Export.ZoneCheck.Refused).reason
            assertTrue(why.contains("Air_Calls_YR_4.prj") && why.contains("will not guess"), why)
        }
    }

    @Test fun aDifferentZoneIsRefusedAndBothZonesAreNamed() {
        val c = Export.checkZone("Air_Calls_YR_4", utm9, 10)
        assertTrue(c is Export.ZoneCheck.Refused)
        val why = (c as Export.ZoneCheck.Refused).reason
        assertTrue(why.contains("zone 9") && why.contains("zone 10"), why)
    }

    @Test fun aNonUtmPrjIsRefused() {
        val c = Export.checkZone("Air_Calls_YR_4", geographic, 10)
        assertTrue(c is Export.ZoneCheck.Refused)
        assertTrue((c as Export.ZoneCheck.Refused).reason.contains("not UTM metres"), c.reason)
    }

    @Test fun aUtmPrjThatDoesNotStateItsZoneIsRefusedNotAssumed() {
        // classify() would say "zone 10" here, which could be wrong
        val tm = """PROJCS["Custom",PROJECTION["Transverse_Mercator"],UNIT["Meter",1.0]]"""
        val c = Export.checkZone("Air_Calls_YR_4", tm, 10)
        assertTrue(c is Export.ZoneCheck.Refused)
        assertTrue((c as Export.ZoneCheck.Refused).reason.contains("does not state"), c.reason)
    }

    @Test fun anUndecidedProjectZoneIsRefused() {
        val c = Export.checkZone("Air_Calls_YR_4", utm10, null)
        assertTrue(c is Export.ZoneCheck.Refused)
        assertTrue((c as Export.ZoneCheck.Refused).reason.contains("Start the map"), c.reason)
    }

    // ---- copying and verifying ---------------------------------------------

    private class Folder(
        val refuse: Set<String> = emptySet(),
        val failFirstTime: Set<String> = emptySet(),
        val dropAfterWrite: Set<String> = emptySet(),
        val truncateTo: Map<String, Int> = emptyMap(),
        val throwOn: Set<String> = emptySet(),
    ) : Export.Target {
        val files = LinkedHashMap<String, ByteArray>()
        val attempts = HashMap<String, Int>()
        override fun write(name: String, bytes: ByteArray): Boolean {
            val n = (attempts[name] ?: 0) + 1
            attempts[name] = n
            if (name in throwOn) throw java.io.IOException("card pulled")
            if (name in refuse) return false
            if (name in failFirstTime && n == 1) return false
            if (name in dropAfterWrite) return true
            files[name] = truncateTo[name]?.let { bytes.copyOf(it) } ?: bytes
            return true
        }
        override fun sizeOf(name: String): Long? = files[name]?.size?.toLong()
    }

    private fun items(vararg names: String, onRead: (String) -> Unit = {}) =
        names.map { n -> Export.Item(n) { onRead(n); ByteArray(100 + n.length) { 1 } } }

    @Test fun everyFileLandingIsComplete() {
        val f = Folder()
        val o = Export.copyAll(items("a.shp", "a.shx", "a.dbf", "a.gpx"), f)
        assertTrue(o.complete)
        assertEquals(4, o.landed.size)
        assertEquals(listOf("a.shp", "a.shx", "a.dbf", "a.gpx"), f.files.keys.toList())
    }

    @Test fun aFileTheFolderRefusesIsReportedNotSkippedQuietly() {
        val f = Folder(refuse = setOf("a.dbf"))
        val o = Export.copyAll(items("a.shp", "a.dbf", "a.gpx"), f)
        assertFalse(o.complete)
        assertEquals(listOf("a.shp", "a.gpx"), o.landed)
        assertEquals(listOf("a.dbf"), o.failed.map { it.name })
        assertEquals(2, f.attempts["a.dbf"], "tried twice before giving up")
    }

    @Test fun aWriteThatFailsOnceIsRetriedAndLands() {
        val f = Folder(failFirstTime = setOf("a.shp"))
        val o = Export.copyAll(items("a.shp"), f)
        assertTrue(o.complete)
        assertEquals(2, f.attempts["a.shp"])
    }

    @Test fun aFileThatIsNotThereAfterWritingIsAFailure() {
        // the provider said yes but the file is not in the folder (a renamed or vanished file)
        val o = Export.copyAll(items("a.shp"), Folder(dropAfterWrite = setOf("a.shp")))
        assertFalse(o.complete)
        assertTrue(o.failed.single().why.contains("not in the folder"), o.failed.single().why)
    }

    @Test fun aFileThatArrivesTruncatedIsAFailure() {
        val o = Export.copyAll(items("a.shp"), Folder(truncateTo = mapOf("a.shp" to 10)))
        assertFalse(o.complete)
        assertTrue(o.failed.single().why.contains("10 bytes instead of"), o.failed.single().why)
    }

    @Test fun anErrorWhileWritingIsAFailureNotACrashAndTheRestStillGoThrough() {
        val f = Folder(throwOn = setOf("a.shx"))
        val o = Export.copyAll(items("a.shp", "a.shx", "a.dbf"), f)
        assertEquals(listOf("a.shp", "a.dbf"), o.landed)
        assertTrue(o.failed.single().why.contains("card pulled"))
    }

    @Test fun runningOutOfMemoryReadingAFileIsAFailureToo() {
        val oom = Export.Item("big.shp") { throw OutOfMemoryError("heap") }
        val o = Export.copyAll(listOf(oom, items("a.dbf").single()), Folder())
        assertEquals(listOf("big.shp"), o.failed.map { it.name })
        assertEquals(listOf("a.dbf"), o.landed)
    }

    @Test fun filesAreReadOneAtATimeNotAllUpFront() {
        val reads = ArrayList<String>()
        val f = object : Export.Target {
            val inner = Folder()
            override fun write(name: String, bytes: ByteArray): Boolean {
                // when a file is being written, later ones must not have been read yet
                assertEquals(name, reads.last())
                return inner.write(name, bytes)
            }
            override fun sizeOf(name: String) = inner.sizeOf(name)
        }
        assertTrue(Export.copyAll(items("a", "b", "c", onRead = { reads.add(it) }), f).complete)
        assertEquals(listOf("a", "b", "c"), reads)
    }

    @Test fun theCounterIsToldBeforeEachFile() {
        val told = ArrayList<Triple<Int, Int, String>>()
        Export.copyAll(items("a.shp", "b.shp", "c.shp"), Folder()) { i, n, name -> told.add(Triple(i, n, name)) }
        assertEquals(listOf(Triple(1, 3, "a.shp"), Triple(2, 3, "b.shp"), Triple(3, 3, "c.shp")), told)
    }

    @Test fun anEmptyExportIsNotCompleteSuccessByAccident() {
        val o = Export.copyAll(emptyList(), Folder())
        assertEquals(0, o.total)
        assertNotNull(o.landed)
    }

    @Test fun retryingOnlyTheFailedFilesCompletesTheSet() {
        val f = Folder(refuse = setOf("a.dbf"))
        val all = items("a.shp", "a.dbf", "a.gpx")
        val first = Export.copyAll(all, f)
        assertEquals(listOf("a.dbf"), first.failed.map { it.name })
        val healed = Folder()
        healed.files.putAll(f.files)
        val second = Export.copyAll(all.filter { it.name in first.failed.map { x -> x.name } }, healed)
        assertTrue(second.complete)
        assertEquals(setOf("a.shp", "a.dbf", "a.gpx"), healed.files.keys)
    }
}
