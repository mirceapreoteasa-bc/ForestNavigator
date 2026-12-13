package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NetworkHandoffTest {

    @Test fun withNothingSelectedTheNewNetworkIsUsedAtOnce() {
        val d = NetworkHandoff.decide("roads", null, navigating = false)
        assertTrue(d.select)
        assertTrue(d.note.contains("ready to route"), d.note)
    }

    @Test fun aRebuildOfTheSelectedNetworkReplacesItEvenWhileNavigating() {
        assertTrue(NetworkHandoff.decide("roads", "roads", navigating = true).select)
        assertTrue(NetworkHandoff.decide("roads", "roads", navigating = false).select)
    }

    @Test fun anotherNetworkIsSwitchedToWhenNothingIsBeingNavigated() {
        val d = NetworkHandoff.decide("trails", "roads", navigating = false)
        assertTrue(d.select)
        assertTrue(d.note.contains("in place of roads"), d.note)
    }

    @Test fun aRouteBeingFollowedOnAnotherNetworkIsNotMovedUnderTheCrew() {
        val d = NetworkHandoff.decide("trails", "roads", navigating = true)
        assertFalse(d.select)
        assertTrue(d.note.contains("roads") && d.note.contains("trails") && d.note.contains("left alone"), d.note)
    }
}
