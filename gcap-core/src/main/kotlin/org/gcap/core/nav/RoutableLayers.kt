package org.gcap.core.nav

/**
 * Which layers the crew travels along, and so may be built into a network, judged by name alone.
 *
 * "track" is deliberately not a word that qualifies: `tracks.shp` is where this app writes recorded GPS
 * tracks, and a network built from it routes along wherever someone once wandered. A layer that really is a
 * driveable track still qualifies through the word that says what it is (`access_tracks`, `logging_road_tracks`).
 */
object RoutableLayers {

    private val AIR = listOf("flight_path")

    fun isRoutable(name: String): Boolean {
        val n = name.lowercase()
        if (isSavedNetwork(n)) return false
        return n.contains("road") || n.contains("highway") || n.contains("access") ||
            n.contains("trail") || n.contains("transect") || n.contains("bike") ||
            AIR.any { n.contains(it) }
    }

    /** A layer this app wrote as the output of a network build. */
    fun isSavedNetwork(name: String): Boolean {
        val n = name.lowercase()
        return n.endsWith("_network") || n.startsWith("network_")
    }

    fun classFor(name: String): RouteClass {
        val n = name.lowercase()
        return when {
            n.contains("bike") -> RouteClass.BIKE
            n.contains("trail") -> RouteClass.TRAIL
            n.contains("road") || n.contains("highway") -> RouteClass.ROAD
            else -> RouteClass.ACCESS
        }
    }

    private fun isAir(n: String): Boolean = AIR.any { n.contains(it) }

    /**
     * The layer an ACCESS / ROAD / TRAIL button stands for, among the layers that can be routed on. In the helicopter
     * C4 is Flight Path, so it stands for the flight path layer, and C5 is the flight plan, which is not a network.
     */
    fun stemForButton(buttonId: String, stems: Collection<String>, mode: NavMode = NavMode.ROAD): String? {
        val usable = stems.filter { isRoutable(it) }
        if (mode == NavMode.HELICOPTER) {
            return when (buttonId) {
                "net_c4" -> usable.firstOrNull { isAir(it.lowercase()) }
                "net_b5" -> usable.firstOrNull { it.lowercase().contains("access") }
                else -> null
            }
        }
        return when (buttonId) {
            "net_b5" -> usable.firstOrNull { it.lowercase().contains("access") }
            "net_c4" -> usable.firstOrNull { it.lowercase().let { n -> n.contains("road") || n.contains("highway") } }
            "net_c5" -> usable.firstOrNull { it.lowercase().contains("trail") }
            else -> null
        }
    }

    /**
     * The network Navigate starts on when no button has chosen one: none on foot, the flight path in the helicopter
     * (and nothing else: a helicopter is not routed along a road), and in a vehicle access, then roads, then any
     * ground network.
     *
     * Matching "air" anywhere in a name picked `trails` as the helicopter's network.
     */
    fun defaultStem(mode: NavMode, stems: Collection<String>): String? = when (mode) {
        NavMode.TRAIL -> null
        NavMode.HELICOPTER -> stems.firstOrNull { isAir(it.lowercase()) }
        NavMode.ROAD -> {
            val ground = stems.filterNot { isAir(it.lowercase()) }
            ground.firstOrNull { it.lowercase().contains("access") }
                ?: ground.firstOrNull { it.lowercase().let { n -> n.contains("road") || n.contains("highway") } }
                ?: ground.firstOrNull()
        }
    }

    fun buttonForStem(stem: String, mode: NavMode = NavMode.ROAD): String {
        val n = stem.lowercase()
        return when {
            !isRoutable(n) -> ""
            mode == NavMode.HELICOPTER && isAir(n) -> "net_c4"
            n.contains("access") -> "net_b5"
            n.contains("road") || n.contains("highway") -> "net_c4"
            n.contains("trail") -> "net_c5"
            else -> ""
        }
    }
}
