package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class OneAtATimeTest {

    @Test fun theSecondOneIsTurnedAwayUntilTheFirstFinishes() {
        val g = OneAtATime()
        assertFalse(g.running)
        assertTrue(g.tryStart())
        assertTrue(g.running)
        assertFalse(g.tryStart())
        g.finish()
        assertFalse(g.running)
        assertTrue(g.tryStart())
    }

    @Test fun finishingWithNothingRunningIsHarmless() {
        val g = OneAtATime()
        g.finish()
        assertTrue(g.tryStart())
    }

    @Test fun exactlyOneOfManySimultaneousStartersGetsIn() {
        val g = OneAtATime()
        val pool = Executors.newFixedThreadPool(16)
        val go = CountDownLatch(1)
        val winners = AtomicInteger()
        repeat(16) {
            pool.execute {
                go.await()
                if (g.tryStart()) winners.incrementAndGet()
            }
        }
        go.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals(1, winners.get())
    }

    @Test fun aFailingJobStillFreesTheGateWhenFinishIsInAFinally() {
        val g = OneAtATime()
        assertTrue(g.tryStart())
        try {
            try {
                throw OutOfMemoryError("heap")
            } finally {
                g.finish()
            }
        } catch (e: OutOfMemoryError) {
            // the job died; the next build must still be allowed
        }
        assertTrue(g.tryStart())
    }

    @Test fun theGateIsReleasedByTheWorkerEvenWhenNobodyIsLookingAtTheResult() {
        val g = OneAtATime()
        assertTrue(g.tryStart())
        val done = CountDownLatch(1)
        Thread {
            try { Thread.sleep(50) } finally { g.finish(); done.countDown() }
        }.start()
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertFalse(g.running)
    }
}
