package org.gcap.core.nav

/**
 * How to say how old the last GPS position is.
 *
 * After the screen has been locked the map still shows the last position it had, and nothing on screen says
 * so. A position that is no longer being updated looks exactly like one that is, so the age is always shown
 * and a position past [STALE_AFTER_S] is called stale in words, not just in a number.
 */
object FixAge {
    const val STALE_AFTER_S = 10L

    class Text(val label: String, val stale: Boolean)

    /** [ageMs] is the time since the fix was taken, or null when there has never been one. */
    fun describe(ageMs: Long?): Text {
        if (ageMs == null) return Text("none yet", true)
        val s = (ageMs.coerceAtLeast(0L)) / 1000
        val span = when {
            s < 2 -> "now"
            s < 60 -> "$s s ago"
            s < 3600 -> "${s / 60} min ${s % 60} s ago"
            else -> "${s / 3600} h ${(s % 3600) / 60} min ago"
        }
        return if (s >= STALE_AFTER_S) Text("STALE $span", true) else Text(span, false)
    }
}
