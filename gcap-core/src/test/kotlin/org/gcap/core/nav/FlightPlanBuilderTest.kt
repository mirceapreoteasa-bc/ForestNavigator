package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FlightPlanBuilderTest {

    private val calls = listOf(
        AirCall("001A", 500000.0, 5450000.0), AirCall("001", 500050.0, 5450000.0), AirCall("001B", 500100.0, 5450000.0),
        AirCall("002A", 501000.0, 5450000.0), AirCall("002", 501050.0, 5450000.0), AirCall("002B", 501100.0, 5450000.0),
    )

    /** One continuous line through every call, vertices every 25 m. */
    private val flownPath: List<DoubleArray> = run {
        val pts = ArrayList<Double>()
        var x = 499_800.0
        while (x <= 501_300.0) { pts.add(x); pts.add(5_450_000.0); x += 25.0 }
        listOf(pts.toDoubleArray())
    }

    @Test fun aUsablePathGivesAPlanDrawnOnTheFlownLine() {
        val b = FlightPlanBuilder.build(calls, flownPath)
        assertTrue(b is PlanBuild.Flown, "was $b")
        b as PlanBuild.Flown
        assertEquals(3, b.totalLegs)
        assertEquals(3, b.tracedLegs)
        assertTrue(b.plan.segments.all { it.traced })
    }

    @Test fun theFlownBuilderIsTheOneUsedByDefault() {
        val viaBuilder = FlightPlanBuilder.build(calls, flownPath).plan
        val direct = FlightPlan.buildFromFlownLines(calls, flownPath)
        assertEquals(direct.segments.map { it.geometry.toList() }, viaBuilder.segments.map { it.geometry.toList() })
    }

    @Test fun aBuilderThatFailsFallsBackToStraightLinesAndSaysWhy() {
        val b = FlightPlanBuilder.build(calls, flownPath, flown = { _, _ -> throw IllegalStateException("bad line") })
        assertTrue(b is PlanBuild.StraightFallback)
        b as PlanBuild.StraightFallback
        assertTrue(b.reason.contains("IllegalStateException") && b.reason.contains("bad line"), b.reason)
        assertTrue(b.plan.segments.none { it.traced }, "a fallback plan must not claim to follow the flown line")
        assertEquals(FlightPlan.build(calls).segments.size, b.plan.segments.size)
    }

    @Test fun runningOutOfMemoryIsAFallbackWithAPlainReasonNotACrash() {
        val b = FlightPlanBuilder.build(calls, flownPath, flown = { _, _ -> throw OutOfMemoryError("heap") })
        assertTrue(b is PlanBuild.StraightFallback)
        assertTrue((b as PlanBuild.StraightFallback).reason.contains("ran out of memory"), b.reason)
    }

    @Test fun noFlightPathIsAFallbackWithTheReasonGiven() {
        val missing = FlightPlanBuilder.build(calls, null, "flight_path.shp is not in the project folder.")
        assertTrue(missing is PlanBuild.StraightFallback)
        assertEquals("flight_path.shp is not in the project folder.", (missing as PlanBuild.StraightFallback).reason)
        val empty = FlightPlanBuilder.build(calls, emptyList())
        assertTrue(empty is PlanBuild.StraightFallback)
        assertTrue((empty as PlanBuild.StraightFallback).reason.isNotBlank())
    }

    @Test fun aPathThatNoLegLiesOnIsAFallbackEvenThoughNothingThrew() {
        // a flight path for another block: valid lines, nowhere near these calls
        val farAway = listOf(doubleArrayOf(600_000.0, 5_550_000.0, 600_500.0, 5_550_000.0, 601_000.0, 5_550_000.0))
        val b = FlightPlanBuilder.build(calls, farAway)
        assertTrue(b is PlanBuild.StraightFallback, "was $b")
        assertTrue((b as PlanBuild.StraightFallback).reason.contains("none of the plan's legs"), b.reason)
    }

    @Test fun invalidLinesDoNotSlipThroughAsAFlownPlan() {
        val junk = listOf(doubleArrayOf(Double.NaN, Double.NaN, Double.NaN, Double.NaN), doubleArrayOf(1.0, 2.0))
        val b = FlightPlanBuilder.build(calls, junk)
        assertTrue(b is PlanBuild.StraightFallback, "was $b")
    }

    @Test fun aFallbackStillHasEveryLegSoNothingIsHidden() {
        val b = FlightPlanBuilder.build(calls, null, "x")
        assertEquals(FlightPlan.build(calls).segments.size, b.plan.segments.size)
        assertTrue(b.plan.segments.isNotEmpty())
    }
}
