package org.gcap.core.nav

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The scales the map stops at. [COARSE] is the list the Zoom buttons used to step through; [FINE] adds one step
 * between each pair (a round scale near the middle), so a two-finger zoom settles on a scale a crew can still read off the map, and the buttons
 * move in smaller jumps.
 */
object ZoomLadder {

    val COARSE = intArrayOf(
        500, 750, 1000, 1500, 2000, 3000, 4000, 5000, 7500, 10000, 15000, 20000,
        25000, 40000, 50000, 75000, 100000, 150000, 200000, 250000, 400000, 500000,
        750000, 1000000, 1500000, 2000000, 2500000, 3000000, 4000000,
    )

    /** Leading figures a printed map scale is written with. */
    private val ROUND = doubleArrayOf(1.0, 1.25, 1.5, 1.75, 2.0, 2.25, 2.5, 2.75, 3.0, 3.5, 4.0, 4.5, 5.0, 6.0, 7.0, 8.0, 9.0)

    val FINE: IntArray = buildList {
        for (i in COARSE.indices) {
            add(COARSE[i])
            if (i + 1 < COARSE.size) add(between(COARSE[i], COARSE[i + 1]))
        }
    }.toIntArray()

    val MIN: Int get() = FINE.first()
    val MAX: Int get() = FINE.last()

    /** The round scale strictly between [a] and [b] closest, by ratio, to their geometric middle. */
    internal fun between(a: Int, b: Int): Int {
        val mid = sqrt(a.toDouble() * b)
        val decade = 10.0.pow(floor(log10(mid)))
        return (listOf(decade / 10, decade, decade * 10))
            .flatMap { d -> ROUND.map { (it * d).roundToInt() } }
            .filter { it in (a + 1) until b }
            .minByOrNull { abs(log10(it / mid)) }
            ?: mid.roundToInt()
    }

    /** The next scale in from [current] (finer) or out (coarser); a scale between steps moves to the neighbour on that side. */
    fun step(current: Int, finer: Boolean): Int =
        if (finer) FINE.lastOrNull { it < current } ?: MIN
        else FINE.firstOrNull { it > current } ?: MAX

    /** The step closest to [denominator], compared by ratio so 1:600 and 1:4,000,000 are judged alike. */
    fun nearest(denominator: Double): Int {
        if (!denominator.isFinite() || denominator <= MIN) return MIN
        if (denominator >= MAX) return MAX
        return FINE.minByOrNull { abs(log10(it / denominator)) } ?: MIN
    }

    fun clamp(denominator: Double): Double = denominator.coerceIn(MIN.toDouble(), MAX.toDouble())
}
