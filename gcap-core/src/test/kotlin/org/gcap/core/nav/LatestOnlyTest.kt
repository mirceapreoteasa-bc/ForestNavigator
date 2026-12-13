package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LatestOnlyTest {

    @Test fun aJobThatIsStillTheNewestMayAct() {
        val j = LatestOnly()
        val t = j.start()
        assertTrue(j.pending)
        assertTrue(j.finish(t))
        assertFalse(j.pending)
    }

    @Test fun aNewerJobMakesTheOlderOneStale() {
        val j = LatestOnly()
        val old = j.start()
        val new = j.start()
        assertFalse(j.finish(old))
        assertTrue(j.pending)
        assertTrue(j.finish(new))
    }

    @Test fun cancellingMakesEverythingStaleAndNothingPending() {
        val j = LatestOnly()
        val t = j.start()
        j.cancel()
        assertFalse(j.pending)
        assertFalse(j.finish(t))
    }

    @Test fun anOldJobFinishingDoesNotClearTheNewerOnesPending() {
        val j = LatestOnly()
        val old = j.start()
        val new = j.start()
        j.finish(old)
        assertTrue(j.pending)
        j.finish(new)
        assertFalse(j.pending)
    }

    @Test fun nothingIsPendingBeforeAnythingStarts() {
        assertFalse(LatestOnly().pending)
    }
}
