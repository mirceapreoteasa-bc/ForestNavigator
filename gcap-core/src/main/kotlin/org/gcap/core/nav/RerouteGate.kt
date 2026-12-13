package org.gcap.core.nav

/**
 * Decides when a vehicle that has left its route should be given a new one.
 *
 * Re-routing on every fix would hammer the search on switchbacks and while a wrong turn is being corrected, so a new
 * route is asked for only when the position has been clearly off the line ([offRouteM]) for [confirmFixes] fixes in
 * a row, and at most once per [cooldownMs]. Any route calculation, however it was started, restarts the cooldown.
 */
class RerouteGate(
    private val offRouteM: Double = OFF_ROUTE_M,
    private val cooldownMs: Long = COOLDOWN_MS,
    private val confirmFixes: Int = CONFIRM_FIXES,
) {
    private var offCount = 0
    private var lastRouteMs = Long.MIN_VALUE / 2

    /** A route was just worked out (a start, a network switch or a re-route). */
    fun routed(nowMs: Long) {
        lastRouteMs = nowMs
        offCount = 0
    }

    /** True when a new route should be asked for now. [offRouteDistanceM] is the distance from the current route line. */
    fun shouldReroute(nowMs: Long, offRouteDistanceM: Double): Boolean {
        if (!offRouteDistanceM.isFinite() || offRouteDistanceM < offRouteM) {
            offCount = 0
            return false
        }
        offCount++
        if (offCount < confirmFixes) return false
        if (nowMs - lastRouteMs < cooldownMs) return false
        lastRouteMs = nowMs
        offCount = 0
        return true
    }

    /** Distance in metres from (e, n) to the line [points] (flat e,n pairs); +infinity when there is no line. */
    fun distanceFromLine(points: DoubleArray, e: Double, n: Double): Double {
        if (points.size < 4) return Double.POSITIVE_INFINITY
        var best = Double.POSITIVE_INFINITY
        var i = 0
        while (i + 3 < points.size) {
            val d = Geodesy.pointSegmentDistance(e, n, points[i], points[i + 1], points[i + 2], points[i + 3])[0]
            if (d < best) best = d
            i += 2
        }
        return best
    }

    companion object {
        const val OFF_ROUTE_M = 40.0
        const val COOLDOWN_MS = 12_000L
        const val CONFIRM_FIXES = 2
    }
}
