package org.gcap.core.nav

import java.util.concurrent.atomic.AtomicLong

/**
 * Keeps only the newest of a series of background jobs.
 *
 * Each job takes a ticket when it starts; when it finishes it may only act if its ticket is still the latest.
 * Starting another job, or calling [cancel], makes every earlier ticket stale, so a slow route calculation
 * that was overtaken by Stop, Direct line or a different network cannot redraw an old answer over the new one.
 */
class LatestOnly {
    private val latest = AtomicLong()
    @Volatile private var pendingTicket = 0L

    fun start(): Long {
        val t = latest.incrementAndGet()
        pendingTicket = t
        return t
    }

    fun isCurrent(ticket: Long): Boolean = latest.get() == ticket

    /** Make every job started so far stale. */
    fun cancel() {
        pendingTicket = 0L
        latest.incrementAndGet()
    }

    /** Report the job finished. False when it had been overtaken and must drop its result. */
    fun finish(ticket: Long): Boolean {
        val current = isCurrent(ticket)
        if (current) pendingTicket = 0L
        return current
    }

    /** True while the newest job has not finished or been cancelled. */
    val pending: Boolean get() = pendingTicket != 0L && pendingTicket == latest.get()
}
