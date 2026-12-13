package org.gcap.core

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BytesCacheTest {

    private fun mb(n: Int) = ByteArray(n * 1024 * 1024)

    @Test
    fun keepsWhatFitsAndReturnsIt() {
        val c = BytesCache(10L * 1024 * 1024)
        val a = mb(3)
        assertTrue(c.put("roads.shp", a))
        assertTrue(c.get("roads.shp") === a)
        assertEquals(3L * 1024 * 1024, c.totalBytes())
    }

    @Test
    fun neverHoldsMoreThanTheBudget() {
        val c = BytesCache(10L * 1024 * 1024)
        for (i in 1..30) {
            c.put("f$i", mb(3))
            assertTrue(c.totalBytes() <= 10L * 1024 * 1024, "after $i puts: ${c.totalBytes()}")
        }
        assertEquals(3, c.size())
    }

    @Test
    fun theLeastRecentlyUsedGoesFirst() {
        val c = BytesCache(10L * 1024 * 1024)
        c.put("a", mb(4)); c.put("b", mb(4))
        c.get("a")                         // a is now the fresher one
        c.put("c", mb(4))                  // over budget: b must go, not a
        assertNotNull(c.get("a"))
        assertNull(c.get("b"))
        assertNotNull(c.get("c"))
    }

    @Test
    fun aFileBiggerThanTheWholeBudgetIsNotKept() {
        val c = BytesCache(10L * 1024 * 1024)
        c.put("small", mb(2))
        assertFalse(c.put("delineation.shp", mb(21)))
        assertNull(c.get("delineation.shp"))
        assertNotNull(c.get("small"), "the oversize file must not push out what fits")
        assertEquals(2L * 1024 * 1024, c.totalBytes())
    }

    @Test
    fun replacingAnEntryReplacesItsWeight() {
        val c = BytesCache(10L * 1024 * 1024)
        c.put("a", mb(6))
        c.put("a", mb(2))
        assertEquals(2L * 1024 * 1024, c.totalBytes())
        assertEquals(1, c.size())
    }

    @Test
    fun anOversizeReplacementDropsTheOldCopyToo() {
        val c = BytesCache(10L * 1024 * 1024)
        c.put("a", mb(2))
        assertFalse(c.put("a", mb(30)))
        assertNull(c.get("a"), "a stale small copy must not survive a newer, bigger file")
        assertEquals(0L, c.totalBytes())
    }

    @Test
    fun removeAndClearReleaseTheMemory() {
        val c = BytesCache(10L * 1024 * 1024)
        c.put("a", mb(2)); c.put("b", mb(2))
        c.remove("a")
        assertEquals(2L * 1024 * 1024, c.totalBytes())
        c.clear()
        assertEquals(0L, c.totalBytes())
        assertEquals(0, c.size())
        c.remove("missing")   // not an error
    }

    @Test
    fun namesThatDifferOnlyInCaseAreOneEntry() {
        val c = BytesCache(10L * 1024 * 1024)
        c.put("XGV_MP.shp", mb(2))
        c.put("xgv_mp.SHP", mb(2))
        assertEquals(1, c.size())
        assertEquals(2L * 1024 * 1024, c.totalBytes())
        c.remove("Xgv_Mp.shp")
        assertEquals(0, c.size())
    }

    @Test
    fun theDefaultBudgetIs64Mb() {
        val c = BytesCache()
        for (i in 1..10) c.put("f$i", mb(10))
        assertTrue(c.totalBytes() <= 64L * 1024 * 1024)
        assertEquals(64L * 1024 * 1024, BytesCache.DEFAULT_BUDGET_BYTES)
    }

    @Test
    fun manyThreadsAtOnceNeverBreakTheBudgetOrTheBookkeeping() {
        val budget = 8L * 1024 * 1024
        val c = BytesCache(budget)
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val over = AtomicInteger()
        val errors = AtomicInteger()
        repeat(8) { t ->
            pool.execute {
                start.await()
                try {
                    for (i in 0 until 2000) {
                        val k = "f${(i * 7 + t) % 40}"
                        when (i % 5) {
                            0 -> c.put(k, ByteArray(256 * 1024 + (i % 7) * 1024))
                            1 -> c.get(k)
                            2 -> c.remove(k)
                            3 -> c.put(k, ByteArray(1024))
                            else -> if (i % 400 == 4) c.clear() else c.get(k)
                        }
                        if (c.totalBytes() > budget) over.incrementAndGet()
                    }
                } catch (e: Throwable) {
                    errors.incrementAndGet()
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS))
        assertEquals(0, errors.get(), "no thread may fail (the old plain map could throw ConcurrentModificationException)")
        assertEquals(0, over.get(), "the budget was exceeded at some moment")
        // what the books say matches what is really stored
        var counted = 0L
        for (i in 0 until 40) c.get("f$i")?.let { counted += it.size }
        assertEquals(counted, c.totalBytes())
    }

    @Test
    fun theStoredBytesAreTheSameBytes() {
        val c = BytesCache(10L * 1024 * 1024)
        val data = ByteArray(1000) { (it * 31).toByte() }
        c.put("x", data)
        assertArrayEquals(data, c.get("x"))
    }
}
