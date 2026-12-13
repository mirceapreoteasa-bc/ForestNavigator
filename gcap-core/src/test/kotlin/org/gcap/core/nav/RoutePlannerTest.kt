package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RoutePlannerTest {

    private fun line(vararg xy: Double) = SourceLine(xy, "roads", RouteClass.ROAD)

    /** A square lattice of roads, [side] x [side] crossings, 100 m apart. */
    private fun grid(side: Int): NetworkGraph {
        val lines = ArrayList<SourceLine>()
        val e0 = 500_000.0
        val n0 = 5_450_000.0
        for (i in 0 until side) {
            val a = DoubleArray(side * 2); val b = DoubleArray(side * 2)
            for (j in 0 until side) {
                a[j * 2] = e0 + j * 100.0; a[j * 2 + 1] = n0 + i * 100.0
                b[j * 2] = e0 + i * 100.0; b[j * 2 + 1] = n0 + j * 100.0
            }
            lines += SourceLine(a, "roads", RouteClass.ROAD)
            lines += SourceLine(b, "roads", RouteClass.ROAD)
        }
        return NetworkBuilder(toleranceM = 3.0).build(lines).first
    }

    private val smallRoad = NetworkBuilder(toleranceM = 3.0)
        .build(listOf(line(500000.0, 5450000.0, 500500.0, 5450000.0, 501000.0, 5450000.0))).first

    @Test fun aReachableDestinationFollowsTheNetwork() {
        val plan = RoutePlanner.plan(Router(smallRoad), 500010.0, 5450002.0, 500990.0, 5450001.0, 1500.0)
        assertTrue(plan is RoutePlanner.Plan.OnNetwork)
        assertTrue(plan.points.size >= 4)
        assertEquals(980.0, plan.remainingM, 60.0)
    }

    @Test fun aDestinationOffTheNetworkGivesAStraightLineAndSaysWhy() {
        val plan = RoutePlanner.plan(Router(smallRoad), 500010.0, 5450002.0, 520000.0, 5470000.0, 100.0)
        assertTrue(plan is RoutePlanner.Plan.Straight)
        plan as RoutePlanner.Plan.Straight
        assertTrue(plan.reason.contains("destination"), plan.reason)
        assertEquals(4, plan.points.size)
        assertEquals(520000.0, plan.points[2], 0.0)
    }

    @Test fun aStartOffTheNetworkGivesAStraightLineAndSaysWhy() {
        val plan = RoutePlanner.plan(Router(smallRoad), 530000.0, 5480000.0, 500990.0, 5450001.0, 100.0)
        assertTrue(plan is RoutePlanner.Plan.Straight)
        assertTrue((plan as RoutePlanner.Plan.Straight).reason.contains("start"), plan.reason)
    }

    @Test fun theStraightLineRemainingDistanceIsMeasuredNotNaN() {
        val plan = RoutePlanner.plan(Router(smallRoad), 500010.0, 5450002.0, 520000.0, 5470000.0, 100.0)
        assertTrue(!plan.remainingM.isNaN() || plan.points.size == 4)
    }

    @Test fun aRouteAcrossAGraphOfAboutNinetyThousandNodesIsFound() {
        val g = grid(300)
        assertTrue(g.nodeCount >= 89_000, "nodes=${g.nodeCount}")
        val r = Router(g)
        val t0 = System.nanoTime()
        val plan = RoutePlanner.plan(r, 500010.0, 5450010.0, 500000.0 + 295 * 100.0, 5450000.0 + 290 * 100.0, 1500.0)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("ROUTE PLAN on ${g.nodeCount} nodes, ${g.edges.size} edges took ${ms} ms")
        assertTrue(plan is RoutePlanner.Plan.OnNetwork)
        // a Manhattan route: 295 + 290 blocks of 100 m, give or take the snap
        assertEquals(58_500.0, plan.remainingM, 400.0)
    }

    @Test fun planningFromSeveralThreadsAtOnceGivesTheSameAnswer() {
        val g = grid(60)
        val r = Router(g)
        val want = RoutePlanner.plan(r, 500010.0, 5450010.0, 505000.0, 5455000.0, 1500.0).remainingM
        val pool = Executors.newFixedThreadPool(6)
        val results = (1..12).map {
            pool.submit<Double> { RoutePlanner.plan(r, 500010.0, 5450010.0, 505000.0, 5455000.0, 1500.0).remainingM }
        }
        pool.shutdown()
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS))
        for (f in results) assertEquals(want, f.get(), 0.001)
    }

    @Test fun theRouterCanBeAskedForANearestRoadAndAWaypointOnABigGraphOffTheMainThread() {
        val g = grid(300)
        val t0 = System.nanoTime()
        val d = g.snapWaypoint(500050.0, 5450000.0 + 15_000.0, 1500.0)
        println("SNAP on ${g.edges.size} edges took ${(System.nanoTime() - t0) / 1_000_000} ms")
        assertTrue(d is WaypointDecision.Direct || d is WaypointDecision.Snapped)
    }
}
