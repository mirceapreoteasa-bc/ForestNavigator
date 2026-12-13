package org.gcap.core.nav

/** How a plan was made, so a straight-line plan can never be mistaken for one drawn on the flown line. */
sealed class PlanBuild {
    abstract val plan: FlightPlan

    /** [tracedLegs] of [totalLegs] follow the recorded flight path; the rest are flagged straight legs. */
    class Flown(override val plan: FlightPlan, val tracedLegs: Int, val totalLegs: Int) : PlanBuild()

    /** Every leg is a straight line between calls, for the stated [reason]. */
    class StraightFallback(override val plan: FlightPlan, val reason: String) : PlanBuild()
}

object FlightPlanBuilder {

    /**
     * [flightPath] null or empty means there was none to use, and [pathProblem] says why when known.
     * [flown] is injectable so the failure path can be tested; the app always uses [FlightPlan.buildFromFlownLines].
     */
    fun build(
        calls: List<AirCall>,
        flightPath: List<DoubleArray>?,
        pathProblem: String? = null,
        flown: (List<AirCall>, List<DoubleArray>) -> FlightPlan = { c, p -> FlightPlan.buildFromFlownLines(c, p) },
    ): PlanBuild {
        if (flightPath.isNullOrEmpty()) {
            return PlanBuild.StraightFallback(
                FlightPlan.build(calls),
                pathProblem ?: "the flight path layer has no usable lines",
            )
        }
        val plan = try {
            flown(calls, flightPath)
        } catch (t: Throwable) {
            return PlanBuild.StraightFallback(FlightPlan.build(calls), describe(t))
        }
        val total = plan.segments.size
        val traced = plan.segments.count { it.traced }
        if (total > 0 && traced == 0) {
            return PlanBuild.StraightFallback(
                plan,
                "none of the plan's legs lie on the recorded flight path (is this flight path for this block, in the same coordinate system?)",
            )
        }
        return PlanBuild.Flown(plan, traced, total)
    }

    private fun describe(t: Throwable): String =
        if (t is OutOfMemoryError) "the phone ran out of memory assembling the flown line"
        else "the flown line could not be assembled (${t.javaClass.simpleName}${t.message?.let { ": $it" } ?: ""})"
}
