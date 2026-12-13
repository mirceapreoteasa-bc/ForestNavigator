package org.forestnav.app.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class SafeWorkTest {

    @Test fun anOutOfMemoryInTheWorkerIsHandedToTheFailureHandlerNotRethrown() {
        val seen = AtomicReference<Throwable?>()
        val done = CountDownLatch(1)
        SafeWork.thread("t", { seen.set(it); done.countDown() }) { throw OutOfMemoryError("heap") }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertTrue(seen.get() is OutOfMemoryError)
    }

    @Test fun successfulWorkNeverCallsTheFailureHandler() {
        val called = AtomicReference(false)
        val done = CountDownLatch(1)
        SafeWork.thread("t", { called.set(true) }) { done.countDown() }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        Thread.sleep(50)
        assertEquals(false, called.get())
    }

    @Test fun aFailingFailureHandlerDoesNotEscapeEither() {
        val ran = CountDownLatch(1)
        SafeWork.thread("t", { ran.countDown(); throw IllegalStateException("handler broke") }) { error("work broke") }
        assertTrue(ran.await(10, TimeUnit.SECONDS))
    }

    @Test fun aGuardedTaskOnAnExecutorLeavesTheExecutorUsable() {
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        val failed = CountDownLatch(1)
        pool.execute(SafeWork.guard("t", { failed.countDown() }) { throw OutOfMemoryError() })
        assertTrue(failed.await(10, TimeUnit.SECONDS))
        val after = CountDownLatch(1)
        pool.execute(SafeWork.guard("t") { after.countDown() })
        assertTrue("the worker must survive a failed task", after.await(10, TimeUnit.SECONDS))
        pool.shutdownNow()
    }
}
