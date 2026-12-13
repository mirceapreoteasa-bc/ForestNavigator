package org.forestnav.app.map

/**
 * Background work that cannot take the app down with it.
 *
 * A thread that dies of an uncaught OutOfMemoryError ends the whole app, and whatever the thread was going to
 * clear ("Loading…", a busy flag) stays set for good. Here every failure, including running out of memory,
 * is logged and handed to [onFailure] so the caller can put its state right and tell the crew.
 * [onFailure] runs on the worker thread: post to the screen from inside it.
 */
object SafeWork {

    fun thread(tag: String, onFailure: (Throwable) -> Unit = {}, work: () -> Unit): Thread {
        val t = Thread({ run(tag, onFailure, work) }, tag)
        t.start()
        return t
    }

    /** For executors: the same net around one task. */
    fun guard(tag: String, onFailure: (Throwable) -> Unit = {}, work: () -> Unit): Runnable =
        Runnable { run(tag, onFailure, work) }

    private fun run(tag: String, onFailure: (Throwable) -> Unit, work: () -> Unit) {
        try {
            work()
        } catch (t: Throwable) {
            log("$tag failed", t)
            try {
                onFailure(t)
            } catch (inner: Throwable) {
                log("$tag failure handler failed", inner)
            }
        }
    }

    /** Logging is part of the net, so it must not be able to throw out of it. */
    private fun log(msg: String, t: Throwable) {
        try {
            android.util.Log.e("ForestNav", msg, t)
        } catch (ignored: Throwable) {
            // not running on a phone (unit tests)
        }
    }
}
