package org.forestnav.app.map

import org.gcap.core.nav.TrackJournal
import org.gcap.core.nav.Utm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TrackSessionTest {

    @get:Rule val tmp = TemporaryFolder()
    private lateinit var file: File
    private lateinit var journal: TrackJournal

    @Before fun setUp() {
        TrackSession.reset()
        file = File(tmp.root, "track_recovery.log")
        journal = TrackJournal(file)
    }

    @After fun tearDown() = TrackSession.reset()

    /** Latitude that moves roughly [m] metres north of 49.25 N. */
    private fun lat(m: Double) = 49.25 + m / 111_320.0
    private val lon = -123.1

    /** The recording starts exactly where the fake GPS readings start. */
    private val seed = Utm.wgs84ToUtmZone(49.25, -123.1, 10)

    private fun start(interval: Int = 10, minDist: Double = 5.0, atMs: Long = 1_000L) =
        TrackSession.start(
            journal, layer = "tracks", zone = 10, southern = false,
            intervalSec = interval, minDistanceM = minDist, maxJumpM = 1000.0,
            seedE = seed.first, seedN = seed.second, nowElapsedMs = atMs, nowWallMs = 1_700_000_000_000L,
        )

    @Test fun startingProtectsTheSeedPointStraightAway() {
        val r = start()
        assertEquals(1, r.count)
        assertTrue(TrackSession.isRecording)
        val saved = journal.read()!!
        assertEquals("tracks", saved.header.layer)
        assertEquals(10, saved.header.zone)
        assertEquals(1, saved.points.size)
        assertEquals(seed.first, saved.points[0].e, 0.0)
    }

    @Test fun everyKeptFixIsOnDiskTheMomentItIsKept() {
        val r = start()
        var t = 1_000L
        for (i in 1..6) {
            t += 11_000L
            assertTrue(TrackSession.feed(lat(i * 20.0), lon, t))
            assertEquals("disk matches memory after fix $i", r.count, journal.read()!!.points.size)
        }
        assertEquals(7, r.count)
    }

    @Test fun fixesThatAreDroppedAreNotJournalled() {
        val r = start(interval = 10)
        TrackSession.feed(lat(50.0), lon, 3_000L)       // too soon
        TrackSession.feed(lat(0.5), lon, 20_000L)       // too close to the last kept point
        assertEquals(1, r.count)
        assertEquals(1, journal.read()!!.points.size)
    }

    @Test fun theSameReadingFromTwoListenersCountsOnce() {
        val r = start()
        assertTrue(TrackSession.feed(lat(30.0), lon, 12_000L))
        assertFalse(TrackSession.feed(lat(30.0), lon, 12_000L))
        assertEquals(2, r.count)
        assertEquals("the duplicate is not counted as a skipped reading", 0, r.skipped)
    }

    @Test fun anOlderReadingIsIgnored() {
        val r = start()
        TrackSession.feed(lat(30.0), lon, 12_000L)
        assertFalse(TrackSession.feed(lat(60.0), lon, 5_000L))
        assertEquals(2, r.count)
    }

    @Test fun readingsAreConvertedIntoTheRecordedZone() {
        val r = start()
        TrackSession.feed(lat(40.0), lon, 12_000L)
        val (e, n) = Utm.wgs84ToUtmZone(lat(40.0), lon, 10)
        assertEquals(e, r.points.last()[0], 1e-6)
        assertEquals(n, r.points.last()[1], 1e-6)
    }

    @Test fun theCountIsReportedToTheNotification() {
        start()
        val counts = ArrayList<Int>()
        TrackSession.onKept = { counts.add(it) }
        TrackSession.feed(lat(30.0), lon, 12_000L)
        TrackSession.feed(lat(60.0), lon, 24_000L)
        TrackSession.feed(lat(61.0), lon, 36_000L)       // too close: not reported
        assertEquals(listOf(2, 3), counts)
    }

    // ---- surviving a kill -------------------------------------------------

    @Test fun aKilledProcessResumesWithEveryPointAndCarriesOn() {
        val r = start()
        var t = 1_000L
        for (i in 1..5) { t += 11_000L; TrackSession.feed(lat(i * 20.0), lon, t) }
        val before = r.points.map { it.toList() }

        TrackSession.reset()                          // the process dies; memory is gone
        assertNull(TrackSession.recorder)

        val resumed = TrackSession.resume(TrackJournal(file), nowElapsedMs = t + 5_000L)
        assertNotNull(resumed)
        assertEquals(before, resumed!!.points.map { it.toList() })
        assertTrue(TrackSession.isRecording)
        assertEquals("tracks", TrackSession.layer)

        t += 16_000L
        assertTrue("recording continues after the restart", TrackSession.feed(lat(140.0), lon, t))
        assertEquals(before.size + 1, resumed.count)
        assertEquals(before.size + 1, TrackJournal(file).read()!!.points.size)
    }

    @Test fun aPhoneRebootDoesNotMakeEveryLaterFixLookOutOfOrder() {
        start(atMs = 9_000_000L)
        TrackSession.feed(lat(30.0), lon, 9_020_000L)
        TrackSession.reset()
        // the monotonic clock restarted from zero
        TrackSession.resume(TrackJournal(file), nowElapsedMs = 4_000L)
        assertTrue(TrackSession.feed(lat(80.0), lon, 20_000L))
    }

    @Test fun nothingToResumeFromWithoutAJournalOrPoints() {
        assertNull(TrackSession.resume(journal, 0L))
        journal.begin(TrackJournal.Header("tracks", 10, false, 1L, 10, 5.0, 1000.0))
        assertNull(TrackSession.resume(journal, 0L))
        assertEquals(TrackSession.State.IDLE, TrackSession.state)
    }

    // ---- stopping, saving, discarding -------------------------------------

    @Test fun stoppingHoldsTheTrackAndKeepsItsJournalUntilTheCrewDecides() {
        start()
        TrackSession.feed(lat(30.0), lon, 12_000L)
        val r = TrackSession.stopForDecision()!!
        assertEquals(TrackSession.State.PENDING, TrackSession.state)
        assertFalse(r.recording)
        assertFalse("no longer counts as recording", TrackSession.isRecording)
        assertTrue(file.exists())
        assertFalse("a late reading is not added after stopping", TrackSession.feed(lat(90.0), lon, 40_000L))
        assertEquals(2, journal.read()!!.points.size)
    }

    @Test fun savingFinishesTheSessionAndRemovesTheJournal() {
        start()
        TrackSession.stopForDecision()
        TrackSession.finish(deleteJournal = true)
        assertEquals(TrackSession.State.IDLE, TrackSession.state)
        assertNull(TrackSession.recorder)
        assertFalse(file.exists())
    }

    @Test fun finishingWithoutDeletingKeepsTheJournal() {
        start()
        TrackSession.finish(deleteJournal = false)
        assertTrue(file.exists())
    }

    @Test fun endingForAnyOtherReasonKeepsTheJournalForRecovery() {
        start()
        TrackSession.feed(lat(30.0), lon, 12_000L)
        TrackSession.endKeepingJournal()
        assertEquals(TrackSession.State.IDLE, TrackSession.state)
        assertNull(TrackSession.recorder)
        assertEquals(2, journal.read()!!.points.size)
    }

    @Test fun feedingWithNoSessionDoesNothing() {
        assertFalse(TrackSession.feed(lat(10.0), lon, 1_000L))
    }

    // ---- recovery ---------------------------------------------------------

    @Test fun aRecoveredTrackIsHeldStoppedAndSavedLikeAnyOther() {
        start()
        var t = 1_000L
        for (i in 1..4) { t += 11_000L; TrackSession.feed(lat(i * 20.0), lon, t) }
        TrackSession.reset()

        val rec = TrackJournal(file).read()!!
        val r = TrackSession.adoptRecovered(TrackJournal(file), rec)
        assertEquals(5, r.count)
        assertFalse(r.recording)
        assertEquals(10, r.zoneUsed)
        assertEquals(TrackSession.State.PENDING, TrackSession.state)
        assertEquals("tracks", TrackSession.layer)
        assertTrue(file.exists())

        TrackSession.finish(deleteJournal = true)
        assertFalse(file.exists())
    }

    @Test fun aRecoveredTrackKeepsItsOwnTimesInTheGpx() {
        // written long ago, as a cut-off recording would be
        journal.begin(TrackJournal.Header("tracks", 10, false, 1_700_000_000_000L, 10, 5.0, 1000.0))
        journal.append(TrackJournal.Point(seed.first, seed.second, 1_000L, 1_700_000_000_000L))
        journal.append(TrackJournal.Point(seed.first, seed.second + 40.0, 12_000L, 1_700_000_011_000L))
        val r = TrackSession.recoveredRecorder(TrackJournal(file).read()!!)
        val gpx = String(r.gpx("recovered"), Charsets.UTF_8)
        assertEquals(2, Regex("<trkpt").findAll(gpx).count())
        assertTrue("first point keeps the time it was recorded", gpx.contains("2023-11-14T22:13:20Z"))
        assertTrue("second point keeps its own time", gpx.contains("2023-11-14T22:13:31Z"))
    }

    // ---- storage trouble --------------------------------------------------

    @Test fun anUnwritableJournalNeverStopsTheRecordingItself() {
        val dirAsFile = tmp.newFolder("notAFile")
        val r = TrackSession.start(
            TrackJournal(dirAsFile), "tracks", 10, false, 10, 5.0, 1000.0,
            seed.first, seed.second, 1_000L,
        )
        assertFalse(TrackSession.journalWorking)
        assertTrue(TrackSession.feed(lat(30.0), lon, 12_000L))
        assertEquals(2, r.count)
    }
}
