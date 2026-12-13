package org.forestnav.app.map

import org.gcap.core.nav.TrackJournal
import org.gcap.core.nav.Utm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackRecorderRestoreTest {

    private val pts = listOf(
        TrackJournal.Point(500_000.0, 5_450_000.0, 1_000L, 1_700_000_000_000L),
        TrackJournal.Point(500_050.0, 5_450_000.0, 12_000L, 1_700_000_011_000L),
    )

    private fun blank(onKept: ((Double, Double, Long, Long) -> Unit)? = null) =
        TrackRecorder(10, 5.0, 1000.0, 10, false, onKept = onKept)

    @Test fun restoringLeavesAStoppedRecorderHoldingEveryPoint() {
        val r = blank()
        r.restore(pts, recording = false, nowElapsedMs = Long.MAX_VALUE)
        assertEquals(2, r.count)
        assertFalse(r.recording)
        assertEquals(50.0, r.lengthM(), 1e-9)
        assertFalse(r.addFix(500_200.0, 5_450_000.0, 40_000L))
    }

    @Test fun restoringForResumeCarriesOnFromTheLastPoint() {
        val r = blank()
        r.restore(pts, recording = true, nowElapsedMs = 20_000L)
        assertTrue(r.recording)
        assertFalse("inside the interval of the last restored point", r.addFix(500_300.0, 5_450_000.0, 15_000L))
        assertTrue(r.addFix(500_300.0, 5_450_000.0, 23_000L))
        assertEquals(3, r.count)
    }

    @Test fun aClockThatRestartedDoesNotLockTheRecorderOut() {
        val r = blank()
        r.restore(pts, recording = true, nowElapsedMs = 500L)
        assertTrue(r.addFix(500_300.0, 5_450_000.0, 11_000L))
    }

    @Test fun restoredPointsAreNotReportedAsNewlyKept() {
        val seen = ArrayList<Long>()
        val r = blank { _, _, at, _ -> seen.add(at) }
        r.restore(pts, recording = true, nowElapsedMs = 20_000L)
        assertTrue(seen.isEmpty())
        r.addFix(500_300.0, 5_450_000.0, 23_000L)
        assertEquals(listOf(23_000L), seen)
    }

    @Test fun onlyKeptFixesReachTheHook() {
        val seen = ArrayList<Pair<Double, Long>>()
        val r = blank { e, _, at, _ -> seen.add(e to at) }
        r.start()
        r.addFix(0.0, 0.0, 0L)                 // first: kept
        r.addFix(100.0, 0.0, 3_000L)           // too soon
        r.addFix(1.0, 0.0, 20_000L)            // too close
        r.addFix(5_000.0, 0.0, 40_000L)        // a wild jump
        r.addFix(100.0, 0.0, 40_000L)          // kept
        assertEquals(listOf(0.0 to 0L, 100.0 to 40_000L), seen)
    }

    @Test fun theRecordedZoneIsExposed() {
        assertEquals(10, blank().zoneUsed)
        assertEquals(9, TrackRecorder(10, 5.0, 1000.0, 9).zoneUsed)
        assertEquals(Utm.ASSUMED_ZONE, TrackRecorder().zoneUsed)
    }
}
