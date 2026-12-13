package org.gcap.core.nav

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lets one piece of work run at a time. The one who gets in must call [finish] from a `finally` on the
 * thread doing the work, so the screen being destroyed mid-way cannot leave it stuck.
 */
class OneAtATime {
    private val busy = AtomicBoolean(false)

    fun tryStart(): Boolean = busy.compareAndSet(false, true)

    fun finish() = busy.set(false)

    val running: Boolean get() = busy.get()
}
