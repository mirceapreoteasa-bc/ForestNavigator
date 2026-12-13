package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class TrackJournalTest {

    @TempDir
    lateinit var dir: File

    private val header = TrackJournal.Header(
        layer = "tracks", zone = 10, southern = false, startedMs = 1_700_000_000_000L,
        intervalSec = 10, minDistanceM = 5.0, maxJumpM = 1000.0,
    )

    private fun journal() = TrackJournal(File(dir, "j.log"))

    @Test
    fun nothingToReadBeforeAnythingIsWritten() {
        val j = journal()
        assertFalse(j.exists)
        assertNull(j.read())
    }

    @Test
    fun headerAndEveryPointComeBackExactly() {
        val j = journal()
        j.begin(header)
        val pts = listOf(
            TrackJournal.Point(500_123.456789, 5_450_321.987654, 1_000L, 1_700_000_001_000L),
            TrackJournal.Point(500_130.1, 5_450_330.2, 11_500L, 1_700_000_011_500L),
            TrackJournal.Point(500_140.0, 5_450_340.0, 22_000L, 1_700_000_022_000L),
        )
        pts.forEach { j.append(it) }
        val r = j.read()!!
        assertEquals(header, r.header)
        assertEquals(pts, r.points)
    }

    @Test
    fun aKillMidWriteLosesOnlyTheHalfWrittenLine() {
        val j = journal()
        j.begin(header)
        j.append(TrackJournal.Point(1.0, 2.0, 10, 20))
        j.append(TrackJournal.Point(3.0, 4.0, 30, 40))
        val f = File(dir, "j.log")
        f.appendText("P\t5.0\t6.0\t50")   // process died before the rest of the line and its newline
        val r = j.read()!!
        assertEquals(2, r.points.size)
        assertEquals(3.0, r.points.last().e)
    }

    @Test
    fun aHalfWrittenLineThatStillLooksCompleteIsNotTrusted() {
        val j = journal()
        j.begin(header)
        j.append(TrackJournal.Point(1.0, 2.0, 10, 20))
        File(dir, "j.log").appendText("P\t5.0\t6.0\t50\t60")   // all fields, but no newline: cut short
        assertEquals(1, j.read()!!.points.size)
    }

    @Test
    fun garbageLinesAreSkippedNotFatal() {
        val j = journal()
        j.begin(header)
        j.append(TrackJournal.Point(1.0, 2.0, 10, 20))
        File(dir, "j.log").appendText("hello\nP\tx\ty\t1\t2\nP\tNaN\t2.0\t1\t2\nP\t1.0\t2.0\n")
        j.append(TrackJournal.Point(7.0, 8.0, 70, 80))
        val r = j.read()!!
        assertEquals(listOf(1.0, 7.0), r.points.map { it.e })
    }

    @Test
    fun aMissingOrBrokenHeaderMeansNothingToRecover() {
        File(dir, "j.log").writeText("not a journal\nP\t1\t2\t3\t4\n")
        assertNull(journal().read())
        File(dir, "j.log").writeText("")
        assertNull(journal().read())
        File(dir, "j.log").writeText("FNTRACK1\ttracks\tten\t0\t1\t10\t5.0\t1000.0\n")
        assertNull(journal().read())
    }

    @Test
    fun beginStartsOverAndNeverMixesTwoRecordings() {
        val j = journal()
        j.begin(header)
        j.append(TrackJournal.Point(1.0, 2.0, 10, 20))
        j.begin(header.copy(layer = "second"))
        val r = j.read()!!
        assertEquals("second", r.header.layer)
        assertTrue(r.points.isEmpty())
    }

    @Test
    fun clearRemovesTheFile() {
        val j = journal()
        j.begin(header)
        assertTrue(j.exists)
        j.clear()
        assertFalse(j.exists)
        assertNull(j.read())
        j.clear()   // clearing nothing is not an error
    }

    @Test
    fun southernZonesAndOddLayerNamesSurvive() {
        val j = journal()
        j.begin(header.copy(layer = "my\ttracks\nlayer", southern = true, zone = 55))
        val r = j.read()!!
        assertEquals("my tracks layer", r.header.layer)
        assertTrue(r.header.southern)
        assertEquals(55, r.header.zone)
    }

    @Test
    fun aLongRecordingStaysCheapAndComplete() {
        val j = journal()
        j.begin(header)
        val t0 = System.nanoTime()
        for (i in 0 until 2000) j.append(TrackJournal.Point(500_000.0 + i, 5_450_000.0 + i, i * 10_000L, 1_700_000_000_000L + i * 10_000L))
        val ms = (System.nanoTime() - t0) / 1_000_000
        val r = j.read()!!
        assertEquals(2000, r.points.size)
        assertEquals(1999 * 10_000L, r.points.last().atMs)
        println("TrackJournal: 2000 appends took ${ms} ms")
    }
}
