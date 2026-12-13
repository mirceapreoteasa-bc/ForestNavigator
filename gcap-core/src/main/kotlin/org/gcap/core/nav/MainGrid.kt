package org.gcap.core.nav

/**
 * Whether the crew is navigating on the ground or in the air.
 *
 * This is the `Navigation_mode` setting. It is deliberately just the two values the
 * sheet asks for, because the whole point of it is that the main page already works for
 * [GROUND] and only two buttons change for [AIR].
 */
enum class NavMode {
    /** On foot: slow, off the road, direct to the destination unless a network is chosen. */
    TRAIL,

    /** Driving a vehicle on a road network. */
    ROAD,

    /** Flying: the flight plan, air calls and flight path. This was `on_air`. */
    HELICOPTER;

    val isHelicopter: Boolean get() = this == HELICOPTER

    /** Name as `settings_1.ods` writes it. */
    fun sheetName(): String = when (this) {
        TRAIL -> "trail"
        ROAD -> "road"
        HELICOPTER -> "helicopter"
    }

    fun next(): NavMode = values()[(ordinal + 1) % values().size]

    companion object {
        /**
         * The mode a saved value stands for. The old two-mode names are understood for good, so a project or a phone
         * that last ran the old app keeps working: ground was on foot, so it becomes [TRAIL]; air becomes [HELICOPTER].
         * Anything unreadable falls back to [TRAIL].
         */
        fun parse(saved: String?): NavMode {
            val s = saved?.trim()?.lowercase()?.replace(' ', '_').orEmpty()
            return when (s) {
                "trail" -> TRAIL
                "road" -> ROAD
                "helicopter" -> HELICOPTER
                "ground", "on_ground" -> TRAIL
                "air", "on_air" -> HELICOPTER
                else -> TRAIL
            }
        }
    }
}

/**
 * One button on the main page.
 *
 * [ground] and [air] are the two labels; most buttons are the same in both modes, and
 * only the network buttons change. Keeping both labels on the button makes the
 * `on_air` behaviour explicit rather than scattered through the UI code.
 */
data class GridButton(
    val id: String,
    /** Cell in `forest_navigator_ODS.ods`, e.g. `C4`. */
    val cell: String,
    /** The label on foot and in a vehicle. */
    val ground: String,
    /** The label in the helicopter. */
    val air: String = ground,
    val implemented: Boolean = false,
    /** Modes in which the button is shown; elsewhere its cell stays empty so the others keep their places. */
    val shownIn: Set<NavMode> = NavMode.values().toSet(),
    /**
     * The label while the thing this button starts is running (map open, track recording, editing). One cell
     * holds both commands, so only the one that can be used now is ever on screen. Null for a plain button.
     */
    val whileOn: String? = null,
) {
    fun label(mode: NavMode): String = if (mode == NavMode.HELICOPTER) air else ground

    /** The label to show, given whether this button's activity is running. */
    fun label(mode: NavMode, on: Boolean): String = if (on && whileOn != null) whileOn else label(mode)

    val isToggle: Boolean get() = whileOn != null

    fun visibleIn(mode: NavMode): Boolean = mode in shownIn

    /** True when this button means something different in the helicopter. */
    val changesWithMode: Boolean get() = ground != air
}

/**
 * The main page, four across, in the order `forest_navigator_ODS.ods` lays it out.
 *
 * Five rows, named by the sheet's cells so the sheet and the app cannot drift apart
 * silently. The sheet's row 2 is gone: its stops share a cell with their starts.
 *
 * In helicopter mode two buttons change meaning: `C4` ROAD becomes **Flight Path**, and
 * `C5` TRAIL becomes **FLIGHT PLAN**, which opens the flight plan rather than choosing a
 * network.
 */
object MainGrid {
    const val COLUMNS = 4

    val buttons: List<GridButton> = listOf(
        // The sheet's second row (Close map, Layer settings, Stop track, Stop edit) is folded into the first: each
        // start shares its cell with its stop, and Layer settings is opened from Settings.
        GridButton("start_map", "A1", "Start map", implemented = true, whileOn = "Close map"),
        GridButton("settings", "B1", "Settings", implemented = true),
        GridButton("record_track", "C1", "Record track", implemented = true, whileOn = "Stop track\nrecording"),
        GridButton("start_edit", "D1", "Start edit", implemented = true, whileOn = "Stop edit"),

        GridButton("exit", "A3", "EXIT"),
        GridButton("navigate", "B3", "Navigate", implemented = true),
        GridButton("direct_line", "C3", "Direct_Line", implemented = true),
        GridButton("save_edits", "D3", "Save edits"),

        GridButton("centre_me", "A4", "Centre me", implemented = true),
        GridButton("stop_navigating", "B4", "Stop_Navigating", implemented = true),
        // On foot there is no ROAD button: its cell stays empty so the other buttons keep their places.
        GridButton(
            "net_c4", "C4", "ROAD", "Flight Path", implemented = true,
            shownIn = setOf(NavMode.ROAD, NavMode.HELICOPTER),
        ),
        GridButton("waypoint", "D4", "Waypoint", implemented = true),

        GridButton("go_to", "A5", "Go to\u2026"),
        GridButton("net_b5", "B5", "ACCESS", implemented = true),
        // In the air this is not a network at all: it opens the flight plan.
        GridButton("net_c5", "C5", "TRAIL", "FLIGHT PLAN", implemented = true),
        GridButton("add_point", "D5", "Add point"),

        GridButton("pan", "A6", "Pan", implemented = true),
        GridButton("zoom_in", "B6", "Zoom +", implemented = true),
        GridButton("zoom_out", "C6", "Zoom \u2212", implemented = true),
        GridButton("mob", "D6", "MOB"),

        // Map up, Auto zoom and Network moved to the end of Settings: they are used
        // occasionally, and keeping them on the main page crowded the buttons crews reach
        // for while walking.
    )

    /** Row count needed to hold every button at [COLUMNS] across. */
    val rowCount: Int get() = (buttons.size + COLUMNS - 1) / COLUMNS

    fun labels(mode: NavMode): List<String> = buttons.map { it.label(mode) }

    fun byId(id: String): GridButton? = buttons.firstOrNull { it.id == id }

    fun byCell(cell: String): GridButton? = buttons.firstOrNull { it.cell == cell }

    /**
     * Which network [Navigate] follows when none has been chosen: nothing on foot (a direct line), ACCESS in a
     * vehicle, the flight path in the helicopter.
     *
     * In a vehicle the crew's normal work is the access network. In the air the equivalent is the flight path,
     * which is a network that can actually be followed - `C5` is the **FLIGHT PLAN** button there, and that opens
     * the plan with a chosen start call rather than being a network to route along.
     */
    fun defaultNetworkId(mode: NavMode): String? = when (mode) {
        NavMode.TRAIL -> null
        NavMode.ROAD -> "net_b5"
        NavMode.HELICOPTER -> "net_c4"
    }

    /** The buttons shown in [mode], with an empty slot (null) where one is hidden so nothing moves. */
    fun layout(mode: NavMode): List<GridButton?> = buttons.map { if (it.visibleIn(mode)) it else null }

    /** The three network buttons, which are the only ones that change with the mode. */
    val networkIds: List<String> = listOf("net_c4", "net_b5", "net_c5")
}