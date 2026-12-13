package org.gcap.core.nav

/**
 * Works out the line to drive to a destination. Pure and thread-safe, so the screen can run it on a worker:
 * a route over a graph of ~90,000 nodes runs the search up to four times and must not hold the screen.
 */
object RoutePlanner {

    sealed class Plan(val points: DoubleArray, val remainingM: Double) {
        /** A route that follows the network, with the turns along it for the driver. */
        class OnNetwork(points: DoubleArray, remainingM: Double, val guidance: RouteGuidance? = null) : Plan(points, remainingM)

        /** A direct line, with the reason to tell the crew; the network did not serve this trip. */
        class Straight(points: DoubleArray, remainingM: Double, val reason: String) : Plan(points, remainingM)
    }

    fun plan(
        router: Router,
        e: Double,
        n: Double,
        targetE: Double,
        targetN: Double,
        maxSnapM: Double,
    ): Plan {
        val straight = doubleArrayOf(e, n, targetE, targetN)
        val res = try {
            router.route(e, n, targetE, targetN, maxSnapM = maxSnapM)
        } catch (ex: OutOfMemoryError) {
            return Plan.Straight(straight, RouteGeometry.remainingM(straight, e, n), "the phone ran out of memory finding it")
        } catch (ex: Exception) {
            return Plan.Straight(straight, RouteGeometry.remainingM(straight, e, n), "it could not be worked out (${ex.javaClass.simpleName})")
        }
        return when (res) {
            is RouteResult.Ok -> {
                val pts = RouteGeometry.polyline(router.graph, res.path)
                val guidance = try {
                    RouteGuidance(router.graph, res.path)
                } catch (ex: Exception) {
                    // no turn instructions is better than no route
                    null
                }
                Plan.OnNetwork(pts, RouteGeometry.remainingM(pts, e, n), guidance)
            }
            is RouteResult.Failed ->
                Plan.Straight(straight, RouteGeometry.remainingM(straight, e, n), res.reason)
        }
    }
}
