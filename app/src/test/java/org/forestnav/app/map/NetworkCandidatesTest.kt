package org.forestnav.app.map

import org.gcap.core.ShpFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class NetworkCandidatesTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun routable(n: String): Boolean {
        val s = n.lowercase()
        return s.contains("road") || s.contains("access") || s.contains("trail") || s.contains("track")
    }

    private fun line(n: Int, e0: Double = 500000.0) = (0 until n).map { doubleArrayOf(e0 + it * 10.0, 5450000.0 + it * 3.0) }

    private fun writeLines(stem: String, features: List<List<DoubleArray>>) {
        File(tmp.root, "$stem.shp").writeBytes(ShpFormat.buildPolylineShp(features))
    }

    // ---- which layers are offered ------------------------------------------

    @Test fun onlyRoutableLayersAreOfferedInNameOrder() {
        val files = listOf("trails.shp", "trails.dbf", "lakes.shp", "roads.shp", "access.shp", "grid.shp")
        assertEquals(listOf("access", "roads", "trails"), NetworkCandidates.stemsToOffer(files, ::routable))
    }

    @Test fun aSavedNetworkIsNotOfferedAsALayerToBuildFrom() {
        val files = listOf("roads.shp", "ROADS_network.shp", "network_access.shp", "access.shp")
        assertEquals(listOf("access", "roads"), NetworkCandidates.stemsToOffer(files, ::routable))
    }

    @Test fun aLayerWithAlreadyABuiltNetworkIsStillOfferedSoItCanBeRebuilt() {
        val files = listOf("roads.shp", "ROADS_network.shp")
        assertEquals(listOf("roads"), NetworkCandidates.stemsToOffer(files, ::routable))
    }

    @Test fun duplicatesAndOtherFileTypesAreIgnored() {
        val files = listOf("roads.shp", "roads.SHP", "roads.dbf", "roads.prj", "notes.txt")
        assertEquals(listOf("roads"), NetworkCandidates.stemsToOffer(files, ::routable))
    }

    // ---- counting ----------------------------------------------------------

    @Test fun featuresAndPointsAreCountedLikeTheMapCountsThem() {
        writeLines("roads", listOf(line(4), line(7, 501000.0), line(2, 502000.0)))
        val c = NetworkCandidates.count(FileMapDir(tmp.root), "roads")
        assertNull(c.problem)
        assertEquals(3, c.features)
        assertEquals(13, c.vertices)
    }

    @Test fun anEmptyLayerCountsAsNothingNotAnError() {
        writeLines("trails", emptyList())
        val c = NetworkCandidates.count(FileMapDir(tmp.root), "trails")
        assertEquals(0, c.features)
        assertEquals(0, c.vertices)
    }

    @Test fun aMissingLayerIsReportedNotThrown() {
        val c = NetworkCandidates.count(FileMapDir(tmp.root), "ghost")
        assertNotNull(c.problem)
        assertEquals(0, c.features)
    }

    @Test fun aBrokenFileIsReportedNotThrown() {
        File(tmp.root, "roads.shp").writeBytes(ByteArray(60) { 9 })
        val c = NetworkCandidates.count(FileMapDir(tmp.root), "roads")
        assertNotNull(c.problem)
    }

    @Test fun oneBadLayerDoesNotStopTheOthersBeingCounted() {
        writeLines("access", listOf(line(5)))
        File(tmp.root, "roads.shp").writeBytes(ByteArray(10))
        val dir = FileMapDir(tmp.root)
        val all = listOf("access", "roads").map { NetworkCandidates.count(dir, it) }
        assertNull(all[0].problem)
        assertEquals(5, all[0].vertices)
        assertNotNull(all[1].problem)
    }

    @Test fun countingLetsGoOfTheLayersBytesSoCountingEveryLayerNeverPilesUp() {
        writeLines("roads", listOf(line(4)))
        val dir = FileMapDir(tmp.root)
        NetworkCandidates.count(dir, "roads")
        // a changed file is seen at once: nothing was left cached by the count
        writeLines("roads", listOf(line(4), line(9)))
        assertEquals(2, NetworkCandidates.count(dir, "roads").features)
    }

    // ---- one build at a time ------------------------------------------------

    @Test fun theBuildGateAdmitsOneAndIsFreedByTheWorker() {
        val gate = NetworkBuilds.gate
        gate.finish()
        assertTrue(gate.tryStart())
        assertFalse("a second build must be turned away", gate.tryStart())
        gate.finish()
        assertTrue(gate.tryStart())
        gate.finish()
    }

    @Test fun manyTapsAtOnceStartExactlyOneBuild() {
        val gate = NetworkBuilds.gate
        gate.finish()
        val pool = Executors.newFixedThreadPool(8)
        val go = CountDownLatch(1)
        val started = AtomicInteger()
        repeat(8) { pool.execute { go.await(); if (gate.tryStart()) started.incrementAndGet() } }
        go.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals(1, started.get())
        gate.finish()
    }
}
