package org.gcap.core.nav

import kotlin.math.abs
import kotlin.math.hypot

/**
 * The next turn or fork along a route, for a driver: "fork 500 m", with a left, right or straight arrow.
 *
 * Built once per route from the network graph, which knows where the junctions are; asked again at every fix
 * with the vehicle's position.
 *
 *  - A junction (a node where other roads leave) on the route is a **fork**; the arrow says which way the route goes.
 *    A junction the route crosses straight, with no branch that leaves at a similar angle, is not worth saying.
 *  - A sharp bend at a node with no other road is a **turn**.
 *  - The end of the route is **arrive**.
 */
class RouteGuidance(graph: NetworkGraph, path: Path) {

    enum class Kind { FORK, TURN, ARRIVE }
    enum class Dir { LEFT, RIGHT, STRAIGHT }

    data class Maneuver(val kind: Kind, val dir: Dir, val distanceM: Double) {
        /** "fork 500 m", "turn 80 m", "arrive 1.2 km". */
        fun label(): String = "${kind.name.lowercase()} ${distanceText(distanceM)}"
    }

    private class Planned(val kind: Kind, val dir: Dir, val atM: Double)

    private val xs = ArrayList<Double>()
    private val ys = ArrayList<Double>()
    private val cum = ArrayList<Double>()
    private val planned = ArrayList<Planned>()

    init {
        val nodeIds = ArrayList<Int>()
        fun add(e: Double, n: Double, node: Int) {
            if (xs.isNotEmpty() && xs.last() == e && ys.last() == n) {
                // the same place twice (a snap point on a node): keep the node identity
                if (node >= 0) nodeIds[nodeIds.size - 1] = node
                return
            }
            xs.add(e); ys.add(n); nodeIds.add(node)
        }
        if (!path.startPointE.isNaN()) add(path.startPointE, path.startPointN, -1)
        for (nd in path.nodes) {
            if (nd < 0 || nd >= graph.nodeCount) continue
            add(graph.nodeE[nd], graph.nodeN[nd], nd)
        }
        if (!path.endPointE.isNaN()) add(path.endPointE, path.endPointN, -1)

        var run = 0.0
        for (i in xs.indices) {
            if (i > 0) run += hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
            cum.add(run)
        }
        for (i in 1 until xs.size - 1) {
            val node = nodeIds[i]
            if (node < 0) continue
            val inB = RouteGeometry.bearing(xs[i - 1], ys[i - 1], xs[i], ys[i])
            val outB = RouteGeometry.bearing(xs[i], ys[i], xs[i + 1], ys[i + 1])
            val turn = BearingAdjust.delta(inB, outB)
            // The roads leaving this node other than the way we came and the way we go. Told apart by direction, not by
            // node number: the route often starts or ends part-way along a road, so its neighbour is a point, not a node.
            val others = graph.adjacency[node]
                .map { a -> BearingAdjust.delta(inB, RouteGeometry.bearing(xs[i], ys[i], graph.nodeE[a.toNode], graph.nodeN[a.toNode])) }
                .filter { rel -> abs(BearingAdjust.delta(rel, 180.0)) > SAME_ROAD_DEG && abs(BearingAdjust.delta(rel, turn)) > SAME_ROAD_DEG }
            val dir = when {
                turn > STRAIGHT_WITHIN_DEG -> Dir.RIGHT
                turn < -STRAIGHT_WITHIN_DEG -> Dir.LEFT
                else -> Dir.STRAIGHT
            }
            if (others.isEmpty()) {
                if (abs(turn) >= BEND_MIN_DEG) planned.add(Planned(Kind.TURN, dir, cum[i]))
            } else if (dir != Dir.STRAIGHT) {
                planned.add(Planned(Kind.FORK, dir, cum[i]))
            } else if (others.any { abs(BearingAdjust.delta(turn, it)) <= FORK_BRANCH_WITHIN_DEG }) {
                // staying straight where the road splits into two similar ways: the driver needs to know which
                planned.add(Planned(Kind.FORK, Dir.STRAIGHT, cum[i]))
            }
        }
    }

    val totalM: Double get() = cum.lastOrNull() ?: 0.0

    /** The next thing to tell the driver from (e, n), or null when the position is not near the route. */
    fun next(e: Double, n: Double): Maneuver? {
        if (xs.size < 2) return null
        var bestD = Double.POSITIVE_INFINITY
        var along = 0.0
        for (i in 0 until xs.size - 1) {
            val r = Geodesy.pointSegmentDistance(e, n, xs[i], ys[i], xs[i + 1], ys[i + 1])
            if (r[0] < bestD) {
                bestD = r[0]
                along = cum[i] + r[1] * (cum[i + 1] - cum[i])
            }
        }
        if (bestD > ON_ROUTE_WITHIN_M) return null
        val m = planned.firstOrNull { it.atM - along > PASSED_M }
        return if (m != null) Maneuver(m.kind, m.dir, m.atM - along)
        else Maneuver(Kind.ARRIVE, Dir.STRAIGHT, (totalM - along).coerceAtLeast(0.0))
    }

    companion object {
        const val STRAIGHT_WITHIN_DEG = 25.0
        const val BEND_MIN_DEG = 35.0
        const val FORK_BRANCH_WITHIN_DEG = 60.0
        /** Two roads leaving a node within this many degrees of each other are treated as the same road. */
        const val SAME_ROAD_DEG = 12.0
        const val ON_ROUTE_WITHIN_M = 100.0
        /** A manoeuvre this close behind the vehicle has been taken. */
        const val PASSED_M = 5.0

        fun distanceText(m: Double): String = when {
            m >= 1000 -> "%.1f km".format(m / 1000.0)
            m >= 100 -> "${(Math.round(m / 10.0) * 10)} m"
            else -> "${(Math.round(m / 5.0) * 5)} m"
        }
    }
}
