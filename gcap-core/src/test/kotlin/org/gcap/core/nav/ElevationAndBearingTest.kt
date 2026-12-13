package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ElevationAndBearingTest {

    // ---- elevation ------------------------------------------------------------------

    @Test fun aClimbOfMoreThanTheThresholdIsReported() {
        assertEquals("going up 100 m", ElevationChange.describe(900.0, 1000.0))
    }

    @Test fun aDescentIsReported() {
        assertEquals("going down 150 m", ElevationChange.describe(1000.0, 850.0))
    }

    @Test fun underTwentyFiveMetresIsLevelAndSaysNothing() {
        assertNull(ElevationChange.describe(1000.0, 1024.0))
        assertNull(ElevationChange.describe(1000.0, 976.0))
        assertNull(ElevationChange.describe(1000.0, 1000.0))
    }

    @Test fun exactlyTwentyFiveMetresIsReported() {
        assertEquals("going up 25 m", ElevationChange.describe(1000.0, 1025.0))
    }

    @Test fun anUnknownHeightOnEitherSideSaysNothing() {
        assertNull(ElevationChange.describe(null, 1000.0))
        assertNull(ElevationChange.describe(1000.0, null))
        assertNull(ElevationChange.describe(Double.NaN, 1000.0))
        assertNull(ElevationChange.describe(1000.0, Double.POSITIVE_INFINITY))
    }

    @Test fun theDifferenceIsRoundedToWholeMetres() {
        assertEquals("going up 43 m", ElevationChange.describe(100.0, 142.6))
    }

    // ---- bearing --------------------------------------------------------------------

    @Test fun turningRightIsPositive() {
        assertEquals(30.0, BearingAdjust.delta(10.0, 40.0), 1e-9)
        assertEquals("Adjust bearing: +30°", BearingAdjust.describe(10.0, 40.0))
    }

    @Test fun turningLeftIsNegative() {
        assertEquals("Adjust bearing: -30°", BearingAdjust.describe(40.0, 10.0))
    }

    @Test fun theShortWayRoundNorthIsTaken() {
        assertEquals("Adjust bearing: +20°", BearingAdjust.describe(350.0, 10.0))
        assertEquals("Adjust bearing: -20°", BearingAdjust.describe(10.0, 350.0))
    }

    @Test fun directlyBehindIsAHalfTurnNotNegative180() {
        assertEquals(180.0, BearingAdjust.delta(0.0, 180.0), 1e-9)
        assertEquals("Adjust bearing: +180°", BearingAdjust.describe(0.0, 180.0))
    }

    @Test fun onCourseReadsZero() {
        assertEquals("Adjust bearing: 0°", BearingAdjust.describe(123.0, 123.2))
    }

    @Test fun aCompassHeadingIsMarkedAsSuch() {
        assertEquals("Adjust bearing: +30° (compass)", BearingAdjust.describe(10.0, 40.0, fromCompass = true))
    }

    @Test fun anUnknownBearingGivesNoReadout() {
        assertNull(BearingAdjust.describe(null, 40.0))
        assertNull(BearingAdjust.describe(10.0, null))
        assertNull(BearingAdjust.describe(Double.NaN, 40.0))
    }

    @Test fun bearingsPastAFullTurnStillWork() {
        assertEquals(10.0, BearingAdjust.delta(720.0 + 5.0, 15.0), 1e-9)
    }
}
