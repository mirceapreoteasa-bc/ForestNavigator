package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RerouteGateTest {

    @Test fun onTheRouteNeverReroutes() {
        val g = RerouteGate()
        for (t in 0..100) assertFalse(g.shouldReroute(t * 1000L, 5.0))
    }

    @Test fun aSingleBadFixIsNotEnough() {
        val g = RerouteGate()
        assertFalse(g.shouldReroute(100_000, 80.0))
        assertFalse(g.shouldReroute(101_000, 3.0))
        assertFalse(g.shouldReroute(102_000, 80.0))
    }

    @Test fun twoFixesClearlyOffRouteStartANewRoute() {
        val g = RerouteGate()
        assertFalse(g.shouldReroute(100_000, 60.0))
        assertTrue(g.shouldReroute(101_000, 60.0))
    }

    @Test fun justUnderTheLimitCountsAsOnRoute() {
        val g = RerouteGate()
        assertFalse(g.shouldReroute(100_000, 39.0))
        assertFalse(g.shouldReroute(101_000, 39.0))
        assertFalse(g.shouldReroute(102_000, 39.0))
    }

    @Test fun anotherRouteWaitsOutTheCooldownEvenWhileStillOffRoute() {
        val g = RerouteGate()
        g.shouldReroute(100_000, 60.0)
        assertTrue(g.shouldReroute(101_000, 60.0))
        var asked = 0
        for (t in 102..112) if (g.shouldReroute(t * 1000L, 90.0)) asked++
        assertEquals(0, asked, "no second route inside the 12 s cooldown")
        assertTrue(g.shouldReroute(114_000, 90.0), "after the cooldown it is allowed again")
    }

    @Test fun switchbacksDoNotSpamTheSearch() {
        val g = RerouteGate()
        var asked = 0
        // 5 minutes of fixes once a second, hovering 50 m off the line
        for (t in 0 until 300) if (g.shouldReroute(t * 1000L, 50.0)) asked++
        assertTrue(asked <= 300 / 12 + 1, "asked $asked times")
        assertTrue(asked >= 20)
    }

    @Test fun anyRouteCalculationRestartsTheCooldown() {
        val g = RerouteGate()
        g.routed(100_000)
        assertFalse(g.shouldReroute(101_000, 80.0))
        assertFalse(g.shouldReroute(102_000, 80.0))
        assertFalse(g.shouldReroute(105_000, 80.0))
        assertTrue(g.shouldReroute(112_500, 80.0))
    }

    @Test fun comingBackOntoTheRouteForgetsTheCount() {
        val g = RerouteGate()
        g.shouldReroute(100_000, 80.0)
        g.shouldReroute(101_000, 10.0)
        assertFalse(g.shouldReroute(102_000, 80.0))
    }

    @Test fun anUnknownDistanceIsNotOffRoute() {
        val g = RerouteGate()
        assertFalse(g.shouldReroute(100_000, Double.NaN))
        assertFalse(g.shouldReroute(101_000, Double.POSITIVE_INFINITY))
    }

    @Test fun distanceFromALineIsThePerpendicularDistance() {
        val g = RerouteGate()
        val line = doubleArrayOf(0.0, 0.0, 100.0, 0.0, 100.0, 100.0)
        assertEquals(30.0, g.distanceFromLine(line, 50.0, 30.0), 1e-9)
        assertEquals(20.0, g.distanceFromLine(line, 120.0, 50.0), 1e-9)
        assertEquals(Double.POSITIVE_INFINITY, g.distanceFromLine(DoubleArray(0), 0.0, 0.0))
    }
}
