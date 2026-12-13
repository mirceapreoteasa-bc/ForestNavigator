package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ZoomLadderTest {

    @Test fun oneStepSitsBetweenEveryPairOfTheOldSteps() {
        val c = ZoomLadder.COARSE
        assertEquals(c.size * 2 - 1, ZoomLadder.FINE.size)
        for (i in c.indices) assertEquals(c[i], ZoomLadder.FINE[i * 2])
        for (i in 0 until ZoomLadder.FINE.size - 1) {
            assertTrue(ZoomLadder.FINE[i] < ZoomLadder.FINE[i + 1], "not increasing at $i: ${ZoomLadder.FINE.toList()}")
        }
    }

    @Test fun theNewStepsAreRoundNumbers() {
        assertEquals(12500, ZoomLadder.between(10000, 15000))
        assertEquals(30000, ZoomLadder.between(25000, 40000))
        assertEquals(600, ZoomLadder.between(500, 750))
        for (i in 1 until ZoomLadder.FINE.size step 2) {
            val s = ZoomLadder.FINE[i].toString().trimEnd('0')
            assertTrue(s.length <= 3, "${ZoomLadder.FINE[i]} is not round")
        }
    }

    @Test fun theButtonsStepOneFineStepAndStopAtTheEnds() {
        assertEquals(12500, ZoomLadder.step(10000, finer = false))
        assertEquals(9000, ZoomLadder.step(10000, finer = true))
        assertEquals(10000, ZoomLadder.step(11000, finer = true))
        assertEquals(12500, ZoomLadder.step(11000, finer = false))
        assertEquals(ZoomLadder.MIN, ZoomLadder.step(ZoomLadder.MIN, finer = true))
        assertEquals(ZoomLadder.MAX, ZoomLadder.step(ZoomLadder.MAX, finer = false))
    }

    @Test fun aPinchSettlesOnTheNearestStep() {
        assertEquals(10000, ZoomLadder.nearest(10400.0))
        assertEquals(12500, ZoomLadder.nearest(12000.0))
        assertEquals(ZoomLadder.MIN, ZoomLadder.nearest(10.0))
        assertEquals(ZoomLadder.MAX, ZoomLadder.nearest(1e9))
        assertEquals(ZoomLadder.MIN, ZoomLadder.nearest(Double.NaN))
    }
}
