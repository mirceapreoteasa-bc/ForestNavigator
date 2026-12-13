package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FixAgeTest {

    @Test fun aFreshFixIsNowAndNotStale() {
        val t = FixAge.describe(300)
        assertEquals("now", t.label)
        assertFalse(t.stale)
    }

    @Test fun secondsAreShownUntilTheyBecomeStale() {
        assertEquals("5 s ago", FixAge.describe(5_400).label)
        assertFalse(FixAge.describe(9_999).stale)
    }

    @Test fun tenSecondsIsStaleInWordsNotJustANumber() {
        val t = FixAge.describe(10_000)
        assertTrue(t.stale)
        assertEquals("STALE 10 s ago", t.label)
    }

    @Test fun minutesAndHoursReadNaturally() {
        assertEquals("STALE 2 min 5 s ago", FixAge.describe(125_000).label)
        assertEquals("STALE 1 h 30 min ago", FixAge.describe(5_400_000).label)
    }

    @Test fun noFixAtAllIsAlsoSaidOutLoud() {
        val t = FixAge.describe(null)
        assertTrue(t.stale)
        assertEquals("none yet", t.label)
    }

    @Test fun aClockStepBackwardsNeverShowsANegativeAge() {
        assertEquals("now", FixAge.describe(-5_000).label)
    }
}
