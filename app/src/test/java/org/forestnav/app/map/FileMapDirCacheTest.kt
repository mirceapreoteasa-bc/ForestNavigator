package org.forestnav.app.map

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class FileMapDirCacheTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun bytes(n: Int, seed: Int = 1) = ByteArray(n) { (it * 31 + seed).toByte() }
    private fun put(name: String, data: ByteArray) = File(tmp.root, name).writeBytes(data)

    @Test fun aSecondReadComesFromMemory() {
        val dir = FileMapDir(tmp.root)
        put("roads.shp", bytes(1000, 1))
        assertArrayEquals(bytes(1000, 1), dir.readFile("roads.shp"))
        // changed behind the reader's back: the cached copy is still served
        put("roads.shp", bytes(1000, 2))
        assertArrayEquals(bytes(1000, 1), dir.readFile("roads.shp"))
    }

    @Test fun writingThroughTheReaderRefreshesIt() {
        val dir = FileMapDir(tmp.root)
        put("a.shp", bytes(100, 1))
        dir.readFile("a.shp")
        assertTrue(dir.overwriteFile("a.shp", bytes(100, 9)))
        assertArrayEquals(bytes(100, 9), dir.readFile("a.shp"))
    }

    @Test fun aDeletedFileIsNoLongerServedFromMemory() {
        // the old reader forgot to drop its copy, so a deleted network kept being "found"
        val dir = FileMapDir(tmp.root)
        put("net.shp", bytes(100, 1))
        dir.readFile("net.shp")
        assertTrue(dir.deleteFile("net.shp"))
        assertNull(dir.readFile("net.shp"))
    }

    @Test fun dropCachedMakesTheNextReadGoToDisk() {
        val dir = FileMapDir(tmp.root)
        put("grid.gsb", bytes(100, 1))
        dir.readFile("grid.gsb")
        put("grid.gsb", bytes(100, 7))
        dir.dropCached("grid.gsb")
        assertArrayEquals(bytes(100, 7), dir.readFile("grid.gsb"))
    }

    @Test fun clearCachesDropsEverything() {
        val dir = FileMapDir(tmp.root)
        put("a.shp", bytes(10, 1)); put("b.shp", bytes(10, 1))
        dir.readFile("a.shp"); dir.readFile("b.shp")
        put("a.shp", bytes(10, 5)); put("b.shp", bytes(10, 6))
        dir.clearCaches()
        assertArrayEquals(bytes(10, 5), dir.readFile("a.shp"))
        assertArrayEquals(bytes(10, 6), dir.readFile("b.shp"))
    }

    @Test fun aFileBiggerThanTheCacheIsReadButNotKept() {
        val dir = FileMapDir(tmp.root, cacheBudgetBytes = 1_000)
        put("delineation.shp", bytes(5_000, 1))
        assertEquals(5_000, dir.readFile("delineation.shp")!!.size)
        put("delineation.shp", bytes(5_000, 2))
        assertArrayEquals("not served from memory", bytes(5_000, 2), dir.readFile("delineation.shp"))
    }

    @Test fun manyFilesCannotGrowTheCacheWithoutLimit() {
        val dir = FileMapDir(tmp.root, cacheBudgetBytes = 10_000)
        for (i in 1..20) put("f$i.shp", bytes(4_000, i))
        for (i in 1..20) dir.readFile("f$i.shp")
        // rewrite them all; only what still fits in 10 kB can be stale (the newest two), never all twenty
        for (i in 1..20) put("f$i.shp", bytes(4_000, i + 100))
        var stale = 0
        for (i in 20 downTo 1) if (dir.readFile("f$i.shp")!!.contentEquals(bytes(4_000, i))) stale++
        assertTrue("stale copies = $stale (budget holds at most 2)", stale in 1..2)
    }

    @Test fun nameCaseDoesNotMakeASecondCopy() {
        val dir = FileMapDir(tmp.root, cacheBudgetBytes = 5_000)
        put("xgv_mp.shp", bytes(4_000, 1))
        assertNotNull(dir.readFile("xgv_mp.shp"))
        assertNotNull(dir.readFile("xgv_mp.shp"))
        dir.dropCached("XGV_MP.SHP")
        put("xgv_mp.shp", bytes(4_000, 3))
        assertArrayEquals(bytes(4_000, 3), dir.readFile("xgv_mp.shp"))
    }

    @Test fun threadsReadingTheSameAndDifferentFilesAtOnceAllGetTheRightBytes() {
        val dir = FileMapDir(tmp.root, cacheBudgetBytes = 30_000)
        for (i in 0 until 10) put("f$i.shp", bytes(10_000, i))
        val pool = Executors.newFixedThreadPool(8)
        val go = CountDownLatch(1)
        val wrong = AtomicInteger()
        val failed = AtomicInteger()
        repeat(8) { t ->
            pool.execute {
                go.await()
                try {
                    for (k in 0 until 400) {
                        val i = (k * 3 + t) % 10
                        when (k % 7) {
                            0 -> dir.dropCached("f$i.shp")
                            1 -> if (k % 91 == 1) dir.clearCaches()
                            else -> if (!bytes(10_000, i).contentEquals(dir.readFile("f$i.shp"))) wrong.incrementAndGet()
                        }
                    }
                } catch (e: Throwable) {
                    failed.incrementAndGet()
                }
            }
        }
        go.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS))
        assertEquals("a thread threw (the old plain map could)", 0, failed.get())
        assertEquals("a thread was handed the wrong bytes", 0, wrong.get())
    }

    @Test fun aMissingFileIsNull() {
        assertNull(FileMapDir(tmp.root).readFile("nope.shp"))
    }
}
