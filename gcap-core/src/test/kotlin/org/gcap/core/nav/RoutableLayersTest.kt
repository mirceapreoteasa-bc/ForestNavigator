package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoutableLayersTest {

    @Test fun theAppsOwnRecordedTracksAreNotARoadNetwork() {
        for (n in listOf("tracks", "track", "Tracks", "gps_tracks", "recorded_track", "tracklog", "trackpoints")) {
            assertFalse(RoutableLayers.isRoutable(n), n)
        }
    }

    @Test fun aRealRoadLayerStillQualifiesThroughTheWordThatSaysWhatItIs() {
        for (n in listOf("access", "roads", "Highway_2", "trails", "access_tracks", "logging_road_tracks", "bike_paths", "transects", "flight_path")) {
            assertTrue(RoutableLayers.isRoutable(n), n)
        }
    }

    @Test fun layersThatAreOnlyDrawnForOrientationDoNot() {
        for (n in listOf("lakes", "grid", "fire", "delineation", "ground_call", "landings", "points")) {
            assertFalse(RoutableLayers.isRoutable(n), n)
        }
    }

    @Test fun aNetworkTheAppWroteIsNeverOfferedAsASourceLayer() {
        for (n in listOf("ACCESS_network", "roads_network", "network_access", "NETWORK_roads")) {
            assertFalse(RoutableLayers.isRoutable(n), n)
        }
    }

    @Test fun classFollowsTheWordInTheName() {
        assertEquals(RouteClass.ROAD, RoutableLayers.classFor("roads"))
        assertEquals(RouteClass.TRAIL, RoutableLayers.classFor("trails"))
        assertEquals(RouteClass.BIKE, RoutableLayers.classFor("bike_routes"))
        assertEquals(RouteClass.ACCESS, RoutableLayers.classFor("access"))
        assertEquals(RouteClass.ACCESS, RoutableLayers.classFor("access_tracks"))
    }

    @Test fun theAccessButtonNeverPicksTheTracksLayer() {
        val stems = listOf("tracks", "roads", "lakes")
        assertNull(RoutableLayers.stemForButton("net_b5", stems))
        assertEquals("roads", RoutableLayers.stemForButton("net_c4", stems))
    }

    @Test fun theAccessButtonPicksAccessEvenWhenTracksComesFirst() {
        assertEquals("access", RoutableLayers.stemForButton("net_b5", listOf("tracks", "access")))
    }

    @Test fun buttonsAndLayersAgreeBothWays() {
        assertEquals("net_b5", RoutableLayers.buttonForStem("access"))
        assertEquals("net_c4", RoutableLayers.buttonForStem("highway_1"))
        assertEquals("net_c5", RoutableLayers.buttonForStem("trails"))
        assertEquals("", RoutableLayers.buttonForStem("tracks"))
        assertEquals("", RoutableLayers.buttonForStem("lakes"))
        assertNull(RoutableLayers.stemForButton("unknown_button", listOf("access")))
    }

    @Test fun buttonMatchingIgnoresCase() {
        assertEquals("Access", RoutableLayers.stemForButton("net_b5", listOf("Access")))
        assertEquals("net_c4", RoutableLayers.buttonForStem("ROADS"))
    }

    @Test fun inTheHelicopterFlightPathIsTheFlightPathLayerNotTheRoads() {
        val stems = listOf("roads", "access", "trails", "flight_path")
        assertEquals("flight_path", RoutableLayers.stemForButton("net_c4", stems, NavMode.HELICOPTER))
        assertNull(RoutableLayers.stemForButton("net_c5", stems, NavMode.HELICOPTER))
        assertEquals("access", RoutableLayers.stemForButton("net_b5", stems, NavMode.HELICOPTER))
        assertEquals("roads", RoutableLayers.stemForButton("net_c4", stems, NavMode.ROAD))
        assertEquals("roads", RoutableLayers.stemForButton("net_c4", stems, NavMode.TRAIL))
        assertEquals("net_c4", RoutableLayers.buttonForStem("flight_path", NavMode.HELICOPTER))
    }

    @Test fun theHelicopterDefaultIsNeverATrailOrARoad() {
        assertEquals("flight_path", RoutableLayers.defaultStem(NavMode.HELICOPTER, listOf("trails", "roads", "flight_path")))
        assertNull(RoutableLayers.defaultStem(NavMode.HELICOPTER, listOf("trails", "roads", "access")))
    }

    @Test fun theRoadDefaultPrefersAccessThenRoadsAndNeverTheFlightPath() {
        assertEquals("access", RoutableLayers.defaultStem(NavMode.ROAD, listOf("flight_path", "roads", "access")))
        assertEquals("roads", RoutableLayers.defaultStem(NavMode.ROAD, listOf("flight_path", "trails", "roads")))
        assertEquals("trails", RoutableLayers.defaultStem(NavMode.ROAD, listOf("flight_path", "trails")))
        assertNull(RoutableLayers.defaultStem(NavMode.ROAD, listOf("flight_path")))
    }

    @Test fun onFootNothingIsFollowedByDefault() {
        assertNull(RoutableLayers.defaultStem(NavMode.TRAIL, listOf("access", "trails")))
    }
}
