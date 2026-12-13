package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CompassMathTest {

    @Test
    fun `azimuth is clockwise, not mirrored`() {
        assertEquals(0.0, CompassMath.azimuthToBearing(0.0), 1e-9)
        assertEquals(90.0, CompassMath.azimuthToBearing(Math.PI / 2), 1e-9, "facing east")
        assertEquals(270.0, CompassMath.azimuthToBearing(-Math.PI / 2), 1e-9, "facing west")
        assertEquals(180.0, CompassMath.azimuthToBearing(Math.PI), 1e-9)
    }

    @Test
    fun `convergence is zero on the central meridian and grows east of it`() {
        assertEquals(0.0, CompassMath.gridConvergenceDeg(49.2, -123.0, 10), 1e-9)
        val east = CompassMath.gridConvergenceDeg(49.2, -122.0, 10)
        assertEquals(0.757, east, 0.01)
        assertEquals(-east, CompassMath.gridConvergenceDeg(49.2, -124.0, 10), 1e-9)
    }

    @Test
    fun `a magnetic north reading near Vancouver points east of grid north by the declination`() {
        // standing at -122.5, facing magnetic north with 16 degrees east declination
        val conv = CompassMath.gridConvergenceDeg(49.2, -122.5, 10)
        val grid = CompassMath.magneticToGrid(0.0, 16.0, conv)
        assertEquals(16.0 - conv, grid, 1e-9)
        assertEquals(15.62, grid, 0.02)
    }

    @Test
    fun `the correction wraps round north`() {
        assertEquals(6.0, CompassMath.magneticToGrid(350.0, 16.0, 0.0), 1e-9)
        assertEquals(350.0, CompassMath.magneticToGrid(5.0, -15.0, 0.0), 1e-9)
    }
}
