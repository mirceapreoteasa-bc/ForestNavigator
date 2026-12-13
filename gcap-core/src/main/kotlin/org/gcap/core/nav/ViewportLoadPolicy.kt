package org.gcap.core.nav

/**
 * Decides when the map has to read its layers again.
 *
 * It loads the visible area plus [marginFraction] of the screen on every side, and only asks
 * for another load when the screen, widened by the smaller [triggerFraction], no longer fits
 * inside what was loaded. Because the trigger is smaller than the margin, the screen can
 * never be showing ground that was not loaded.
 */
class ViewportLoadPolicy(
    private val marginFraction: Double = 0.5,
    private val triggerFraction: Double = 0.25,
) {
    class Area(val minE: Double, val minN: Double, val maxE: Double, val maxN: Double) {
        val width: Double get() = maxE - minE
        val height: Double get() = maxN - minN

        fun grown(fraction: Double): Area {
            val dx = width * fraction
            val dy = height * fraction
            return Area(minE - dx, minN - dy, maxE + dx, maxN + dy)
        }

        fun contains(o: Area): Boolean =
            o.minE >= minE && o.maxE <= maxE && o.minN >= minN && o.maxN <= maxN

        val usable: Boolean
            get() = minE.isFinite() && minN.isFinite() && maxE.isFinite() && maxN.isFinite() &&
                width > 0.0 && height > 0.0
    }

    private var loaded: Area? = null
    private var loadedScale = -1

    fun invalidate() {
        loaded = null
    }

    /** [view] is minE, minN, maxE, maxN. A change of [scale] always loads, because which layers appear depends on it. */
    fun nextLoad(view: DoubleArray, scale: Int, force: Boolean = false): Area? {
        if (view.size < 4) return null
        val v = Area(view[0], view[1], view[2], view[3])
        if (!v.usable) return null
        val cur = loaded
        if (!force && cur != null && scale == loadedScale && cur.contains(v.grown(triggerFraction))) return null
        val window = v.grown(marginFraction)
        loaded = window
        loadedScale = scale
        return window
    }
}
