package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NavModesTest {

    // ---- saved values from before the three modes ------------------------------------

    @Test fun theOldGroundNamesBecomeTrail() {
        for (s in listOf("GROUND", "ground", "on_ground", "On_Ground", "on ground", " on_ground ")) {
            assertEquals(NavMode.TRAIL, NavMode.parse(s), s)
        }
    }

    @Test fun theOldAirNamesBecomeHelicopter() {
        for (s in listOf("AIR", "air", "on_air", "On_Air", "on air")) {
            assertEquals(NavMode.HELICOPTER, NavMode.parse(s), s)
        }
    }

    @Test fun theNewNamesAndTheEnumNamesRoundTrip() {
        for (m in NavMode.values()) {
            assertEquals(m, NavMode.parse(m.sheetName()))
            assertEquals(m, NavMode.parse(m.name))
        }
    }

    @Test fun anythingUnreadableFallsBackToTrail() {
        assertEquals(NavMode.TRAIL, NavMode.parse(null))
        assertEquals(NavMode.TRAIL, NavMode.parse(""))
        assertEquals(NavMode.TRAIL, NavMode.parse("submarine"))
    }

    // ---- which buttons each mode shows ------------------------------------------------

    private fun shown(m: NavMode) = MainGrid.layout(m).filterNotNull().map { it.id }

    @Test fun trailHidesRoadAndKeepsAccessAndTrail() {
        val ids = shown(NavMode.TRAIL)
        assertFalse("net_c4" in ids, "no ROAD button on foot")
        assertTrue("net_b5" in ids && "net_c5" in ids)
    }

    @Test fun roadShowsAllThreeNetworkButtons() {
        val ids = shown(NavMode.ROAD)
        assertTrue(MainGrid.networkIds.all { it in ids })
        assertEquals("ROAD", MainGrid.byId("net_c4")!!.label(NavMode.ROAD))
        assertEquals("TRAIL", MainGrid.byId("net_c5")!!.label(NavMode.ROAD))
    }

    @Test fun helicopterShowsExactlyWhatOnAirShowed() {
        assertEquals(MainGrid.buttons.map { it.id }, shown(NavMode.HELICOPTER))
        assertEquals("Flight Path", MainGrid.byId("net_c4")!!.label(NavMode.HELICOPTER))
        assertEquals("FLIGHT PLAN", MainGrid.byId("net_c5")!!.label(NavMode.HELICOPTER))
    }

    @Test fun aHiddenButtonLeavesAnEmptySlotSoNothingMoves() {
        val trail = MainGrid.layout(NavMode.TRAIL)
        assertEquals(MainGrid.buttons.size, trail.size)
        val roadIndex = MainGrid.buttons.indexOfFirst { it.id == "net_c4" }
        assertNull(trail[roadIndex])
        for (i in trail.indices) if (i != roadIndex) assertEquals(MainGrid.buttons[i], trail[i])
    }

    // ---- what Navigate does ----------------------------------------------------------

    @Test fun onFootNavigateGoesStraightByDefault() {
        val s = NavigationSession(NavMode.TRAIL)
        val st = s.start("Camp")
        assertEquals(NavKind.DIRECT_LINE, st.kind)
        assertNull(st.network)
        assertTrue(st.message.contains("straight"), st.message)
    }

    @Test fun onFootPressingANetworkButtonSwitchesToThatNetwork() {
        val s = NavigationSession(NavMode.TRAIL)
        s.start("Camp")
        val st = s.chooseNetwork("net_c5")
        assertEquals(NavKind.NETWORK, st.kind)
        assertEquals("TRAIL", st.network)
    }

    @Test fun onFootANetworkChosenBeforeNavigateIsFollowed() {
        val s = NavigationSession(NavMode.TRAIL)
        s.chooseNetwork("net_b5")
        assertEquals(NavKind.NETWORK, s.start("Camp").kind)
    }

    @Test fun onFootTheNextTripStartsStraightAgain() {
        val s = NavigationSession(NavMode.TRAIL)
        s.chooseNetwork("net_b5")
        s.start("Camp")
        s.stop()
        val again = s.start("Camp")
        assertEquals(NavKind.DIRECT_LINE, again.kind, "a network chosen for one trip does not carry into the next")
    }

    @Test fun byRoadNavigateStartsOnAccessAndAccessSticks() {
        val s = NavigationSession(NavMode.ROAD)
        assertEquals("ACCESS", s.start("Camp").network)
        s.stop()
        assertEquals("ACCESS", s.start("Camp").network)
        s.stop()
        s.chooseNetwork("net_c4")
        s.start("Camp")
        s.stop()
        assertEquals("ROAD", s.start("Camp").network, "a vehicle keeps the network it was driving")
    }

    @Test fun theHelicopterStillFollowsTheFlightPath() {
        assertEquals("Flight Path", NavigationSession(NavMode.HELICOPTER).start().network)
    }

    @Test fun theIdleMessageSaysWhatNavigateWillDo() {
        assertTrue(NavigationSession(NavMode.TRAIL).state.message.contains("straight"))
        assertTrue(NavigationSession(NavMode.ROAD).state.message.contains("ACCESS"))
        assertTrue(NavigationSession(NavMode.HELICOPTER).state.message.contains("Flight Path"))
    }

    @Test fun changingModeNamesTheNewMode() {
        val s = NavigationSession(NavMode.ROAD)
        s.start("Camp")
        assertTrue(s.setMode(NavMode.TRAIL).message.contains("trail"))
    }
}
