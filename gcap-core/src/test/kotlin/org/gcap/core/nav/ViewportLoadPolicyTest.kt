package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Random

class ViewportLoadPolicyTest {

    /** A screen [w] x [h] metres centred on ([e], [n]). */
    private fun view(e: Double, n: Double, w: Double = 2000.0, h: Double = 4400.0) =
        doubleArrayOf(e - w / 2, n - h / 2, e + w / 2, n + h / 2)

    @Test
    fun theFirstCallLoadsTheScreenPlusHalfAScreenAllRound() {
        val p = ViewportLoadPolicy()
        val a = p.nextLoad(view(500_000.0, 5_450_000.0), 10_000)!!
        assertEquals(500_000.0 - 1000.0 - 1000.0, a.minE, 1e-6)
        assertEquals(500_000.0 + 1000.0 + 1000.0, a.maxE, 1e-6)
        assertEquals(5_450_000.0 - 2200.0 - 2200.0, a.minN, 1e-6)
        assertEquals(5_450_000.0 + 2200.0 + 2200.0, a.maxN, 1e-6)
    }

    @Test
    fun smallMovesLoadNothingMore() {
        val p = ViewportLoadPolicy()
        assertNotNull(p.nextLoad(view(500_000.0, 5_450_000.0), 10_000))
        for (i in 1..200) {
            assertNull(p.nextLoad(view(500_000.0 + i * 1.0, 5_450_000.0 + i * 2.0), 10_000), "move $i")
        }
    }

    @Test
    fun aQuarterOfAScreenOfMovementIsToleratedAndMoreLoadsAgain() {
        val p = ViewportLoadPolicy()
        p.nextLoad(view(500_000.0, 5_450_000.0), 10_000)
        assertNull(p.nextLoad(view(500_000.0 + 480.0, 5_450_000.0), 10_000))
        assertNotNull(p.nextLoad(view(500_000.0 + 520.0, 5_450_000.0), 10_000))
    }

    @Test
    fun afterAReloadTheNewAreaIsCentredOnTheNewView() {
        val p = ViewportLoadPolicy()
        p.nextLoad(view(500_000.0, 5_450_000.0), 10_000)
        val a = p.nextLoad(view(501_000.0, 5_450_000.0), 10_000)!!
        assertEquals(501_000.0, (a.minE + a.maxE) / 2, 1e-6)
        assertNull(p.nextLoad(view(501_100.0, 5_450_000.0), 10_000))
    }

    @Test
    fun aChangeOfScaleAlwaysLoads() {
        val p = ViewportLoadPolicy()
        p.nextLoad(view(500_000.0, 5_450_000.0), 10_000)
        assertNotNull(p.nextLoad(view(500_000.0, 5_450_000.0, 1000.0, 2200.0), 5_000))
        assertNotNull(p.nextLoad(view(500_000.0, 5_450_000.0, 1000.0, 2200.0), 20_000))
    }

    @Test
    fun forceAndInvalidateAlwaysLoad() {
        val p = ViewportLoadPolicy()
        p.nextLoad(view(500_000.0, 5_450_000.0), 10_000)
        assertNull(p.nextLoad(view(500_000.0, 5_450_000.0), 10_000))
        assertNotNull(p.nextLoad(view(500_000.0, 5_450_000.0), 10_000, force = true))
        assertNull(p.nextLoad(view(500_000.0, 5_450_000.0), 10_000))
        p.invalidate()
        assertNotNull(p.nextLoad(view(500_000.0, 5_450_000.0), 10_000))
    }

    @Test
    fun aViewThatGrowsOutOfTheLoadedAreaLoadsAgain() {
        // turning the map makes the screen's bounding box bigger
        val p = ViewportLoadPolicy()
        p.nextLoad(view(500_000.0, 5_450_000.0, 2000.0, 4400.0), 10_000)
        assertNotNull(p.nextLoad(view(500_000.0, 5_450_000.0, 3200.0, 4800.0), 10_000))
    }

    @Test
    fun unusableBoundsLoadNothing() {
        val p = ViewportLoadPolicy()
        assertNull(p.nextLoad(doubleArrayOf(Double.NaN, 0.0, 1.0, 1.0), 10_000))
        assertNull(p.nextLoad(doubleArrayOf(0.0, 0.0, 0.0, 0.0), 10_000))
        assertNull(p.nextLoad(doubleArrayOf(0.0, 0.0), 10_000))
        assertNull(p.nextLoad(doubleArrayOf(5.0, 0.0, 1.0, 1.0), 10_000, force = true))
    }

    @Test
    fun theScreenIsNeverShowingGroundThatWasNotLoaded() {
        val p = ViewportLoadPolicy()
        val rnd = Random(42)
        var e = 500_000.0
        var n = 5_450_000.0
        var loaded: ViewportLoadPolicy.Area? = null
        repeat(20_000) {
            // wander: mostly small steps, sometimes a fling or a jump
            val step = when (rnd.nextInt(20)) { 0 -> 900.0; 1 -> 6000.0; else -> 15.0 }
            e += (rnd.nextDouble() - 0.5) * step
            n += (rnd.nextDouble() - 0.5) * step
            val v = view(e, n)
            p.nextLoad(v, 10_000)?.let { loaded = it }
            val l = loaded!!
            assertTrue(v[0] >= l.minE && v[2] <= l.maxE && v[1] >= l.minN && v[3] <= l.maxN, "blank edge at ($e, $n)")
        }
    }

    @Test
    fun aDriveReadsTheLayersAFewTimesNotOnEveryFix() {
        val p = ViewportLoadPolicy()
        var loads = 0
        var fixes = 0
        // 20 minutes at 15 m/s (54 km/h) heading north, one fix every 2 s; the screen is 4.4 km tall,
        // so a reload is due about every quarter screen: 18 km / 1.1 km
        var n = 5_450_000.0
        for (t in 0 until 1200 step 2) {
            n += 30.0
            fixes++
            if (p.nextLoad(view(500_000.0, n), 10_000) != null) loads++
        }
        println("ViewportLoadPolicy: $fixes fixes -> $loads loads (the old code loaded on every fix)")
        assertTrue(loads <= 20, "loads=$loads")
        assertTrue(loads >= 14, "should still keep up with the ground covered, loads=$loads")
    }

    @Test
    fun aDragOfThreeHundredTouchEventsLoadsAHandfulOfTimes() {
        val p = ViewportLoadPolicy()
        var loads = 0
        var e = 500_000.0
        p.nextLoad(view(e, 5_450_000.0), 10_000)
        repeat(300) {
            e += 8.0           // a finger dragging the map ~2.4 km over 300 events
            if (p.nextLoad(view(e, 5_450_000.0), 10_000) != null) loads++
        }
        println("ViewportLoadPolicy: 300 drag events -> $loads loads (the old code loaded on every event)")
        assertTrue(loads in 3..8, "loads=$loads")
    }
}
