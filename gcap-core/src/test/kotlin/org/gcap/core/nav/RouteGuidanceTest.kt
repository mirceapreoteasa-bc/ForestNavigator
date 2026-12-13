package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RouteGuidanceTest {

    private val e0 = 500_000.0
    private val n0 = 5_450_000.0

    private fun line(vararg xy: Double): SourceLine {
        val flat = DoubleArray(xy.size) { if (it % 2 == 0) e0 + xy[it] else n0 + xy[it] }
        return SourceLine(flat, "roads", RouteClass.ROAD)
    }

    private fun guidanceFor(lines: List<SourceLine>, from: DoubleArray, to: DoubleArray): RouteGuidance {
        val graph = NetworkBuilder(toleranceM = 3.0).build(lines).first
        val res = Router(graph).route(e0 + from[0], n0 + from[1], e0 + to[0], n0 + to[1], maxSnapM = 50.0)
        assertTrue(res is RouteResult.Ok, "no route: $res")
        return RouteGuidance(graph, (res as RouteResult.Ok).path)
    }

    private fun RouteGuidance.at(x: Double, y: Double) = next(e0 + x, n0 + y)

    // A main road running east, crossed at x=500 by a road running north-south.
    private val cross = listOf(line(0.0, 0.0, 1000.0, 0.0), line(500.0, -400.0, 500.0, 400.0))

    @Test fun turningRightAtAJunctionIsAForkWithARightArrow() {
        val g = guidanceFor(cross, doubleArrayOf(10.0, 0.0), doubleArrayOf(500.0, -390.0))
        val m = g.at(10.0, 0.0)
        assertNotNull(m)
        m!!
        assertEquals(RouteGuidance.Kind.FORK, m.kind)
        assertEquals(RouteGuidance.Dir.RIGHT, m.dir)
        assertEquals(490.0, m.distanceM, 15.0)
        assertEquals("fork 490 m", m.label())
    }

    @Test fun turningLeftAtTheSameJunctionIsLeft() {
        val g = guidanceFor(cross, doubleArrayOf(10.0, 0.0), doubleArrayOf(500.0, 390.0))
        assertEquals(RouteGuidance.Dir.LEFT, g.at(10.0, 0.0)!!.dir)
    }

    @Test fun drivingStraightAcrossACrossingSaysNothingUntilTheEnd() {
        val g = guidanceFor(cross, doubleArrayOf(10.0, 0.0), doubleArrayOf(990.0, 0.0))
        val m = g.at(10.0, 0.0)!!
        assertEquals(RouteGuidance.Kind.ARRIVE, m.kind)
        assertEquals(980.0, m.distanceM, 15.0)
    }

    @Test fun theDistanceShrinksAsTheVehicleAdvances() {
        val g = guidanceFor(cross, doubleArrayOf(10.0, 0.0), doubleArrayOf(500.0, -390.0))
        val far = g.at(10.0, 0.0)!!.distanceM
        val near = g.at(400.0, 0.0)!!.distanceM
        assertEquals(far - 390.0, near, 10.0)
        assertEquals(RouteGuidance.Kind.FORK, g.at(400.0, 0.0)!!.kind)
    }

    @Test fun afterTheJunctionHasBeenTakenTheNextThingIsTheArrival() {
        val g = guidanceFor(cross, doubleArrayOf(10.0, 0.0), doubleArrayOf(500.0, -390.0))
        val m = g.at(500.0, -100.0)!!
        assertEquals(RouteGuidance.Kind.ARRIVE, m.kind)
        assertEquals(290.0, m.distanceM, 15.0)
    }

    @Test fun aRoadThatSplitsInTwoSimilarWaysIsAForkEvenWhenTheRouteKeepsStraight() {
        val y = listOf(
            line(0.0, 0.0, 500.0, 0.0),
            line(500.0, 0.0, 1000.0, 50.0),
            line(500.0, 0.0, 1000.0, -300.0),
        )
        val g = guidanceFor(y, doubleArrayOf(10.0, 0.0), doubleArrayOf(990.0, 49.0))
        val m = g.at(10.0, 0.0)!!
        assertEquals(RouteGuidance.Kind.FORK, m.kind)
        assertEquals(RouteGuidance.Dir.STRAIGHT, m.dir)
    }

    @Test fun takingTheOtherBranchOfTheSameForkIsADirectionalFork() {
        val y = listOf(
            line(0.0, 0.0, 500.0, 0.0),
            line(500.0, 0.0, 1000.0, 50.0),
            line(500.0, 0.0, 1000.0, -300.0),
        )
        val g = guidanceFor(y, doubleArrayOf(10.0, 0.0), doubleArrayOf(990.0, -295.0))
        val m = g.at(10.0, 0.0)!!
        assertEquals(RouteGuidance.Kind.FORK, m.kind)
        assertEquals(RouteGuidance.Dir.RIGHT, m.dir)
    }

    @Test fun aSharpBendWithNoOtherRoadIsATurnNotAFork() {
        val bend = listOf(line(0.0, 0.0, 500.0, 0.0, 500.0, -400.0))
        val g = guidanceFor(bend, doubleArrayOf(10.0, 0.0), doubleArrayOf(500.0, -390.0))
        val m = g.at(10.0, 0.0)!!
        assertEquals(RouteGuidance.Kind.TURN, m.kind)
        assertEquals(RouteGuidance.Dir.RIGHT, m.dir)
    }

    @Test fun aGentleCurveIsNotWorthSaying() {
        val bend = listOf(line(0.0, 0.0, 500.0, 0.0, 1000.0, -180.0))   // about 20 degrees
        val g = guidanceFor(bend, doubleArrayOf(10.0, 0.0), doubleArrayOf(990.0, -175.0))
        assertEquals(RouteGuidance.Kind.ARRIVE, g.at(10.0, 0.0)!!.kind)
    }

    @Test fun farFromTheRouteThereIsNoGuidance() {
        val g = guidanceFor(cross, doubleArrayOf(10.0, 0.0), doubleArrayOf(500.0, -390.0))
        assertNull(g.at(10.0, 800.0))
    }

    @Test fun aRoutePlannerPlanCarriesItsGuidance() {
        val graph = NetworkBuilder(toleranceM = 3.0).build(cross).first
        val plan = RoutePlanner.plan(Router(graph), e0 + 10, n0, e0 + 500, n0 - 390, 100.0)
        assertTrue(plan is RoutePlanner.Plan.OnNetwork)
        val m = (plan as RoutePlanner.Plan.OnNetwork).guidance!!.next(e0 + 10, n0)!!
        assertEquals(RouteGuidance.Dir.RIGHT, m.dir)
    }

    @Test fun distancesReadNaturally() {
        assertEquals("45 m", RouteGuidance.distanceText(44.0))
        assertEquals("500 m", RouteGuidance.distanceText(503.0))
        assertEquals("1.2 km", RouteGuidance.distanceText(1234.0))
    }
}
