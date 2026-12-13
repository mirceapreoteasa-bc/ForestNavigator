package org.gcap.core.nav

object NetworkHandoff {
    class Decision(val select: Boolean, val note: String)

    /**
     * What to do with a network that has just been built. It is always kept loaded; the question is whether
     * routing switches to it. Switching under a route being followed would move the line the crew is driving.
     */
    fun decide(builtStem: String, selectedStem: String?, navigating: Boolean): Decision = when {
        selectedStem == null || selectedStem == builtStem ->
            Decision(true, "It is loaded on the map and ready to route on.")
        navigating -> Decision(
            false,
            "It is loaded, but a route is being followed on $selectedStem, so that was left alone. " +
                "Press the matching network button to route on $builtStem.",
        )
        else -> Decision(true, "It is loaded on the map and now used for routing, in place of $selectedStem.")
    }
}
