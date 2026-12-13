package org.gcap.core

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class StreamReadTest {

    private fun data(n: Int) = ByteArray(n) { (it * 13 + 5).toByte() }

    /** A provider that hands out a few bytes per read, as slow storage can. */
    private class Trickle(private val d: ByteArray, private val max: Int) : InputStream() {
        private var pos = 0
        override fun read(): Int = if (pos < d.size) d[pos++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pos >= d.size) return -1
            val n = minOf(len, max, d.size - pos)
            System.arraycopy(d, pos, b, off, n)
            pos += n
            return n
        }
    }

    @Test
    fun exactSizeIsReadExactly() {
        val d = data(200_000)
        assertArrayEquals(d, StreamRead.readAll(ByteArrayInputStream(d), d.size.toLong()))
    }

    @Test
    fun shortReadsAreStitchedTogether() {
        val d = data(100_001)
        assertArrayEquals(d, StreamRead.readAll(Trickle(d, 777), d.size.toLong()))
    }

    @Test
    fun aFileShorterThanPromisedComesBackTrimmed() {
        val d = data(5_000)
        val out = StreamRead.readAll(ByteArrayInputStream(d), 9_000)
        assertEquals(5_000, out.size)
        assertArrayEquals(d, out)
    }

    @Test
    fun aFileLongerThanPromisedIsStillReadInFull() {
        val d = data(50_000)
        assertArrayEquals(d, StreamRead.readAll(Trickle(d, 4096), 10_000))
        assertArrayEquals(d, StreamRead.readAll(ByteArrayInputStream(d), 49_999))
    }

    @Test
    fun anUnknownOrZeroSizeFallsBackToTheOrdinaryRead() {
        val d = data(30_000)
        assertArrayEquals(d, StreamRead.readAll(ByteArrayInputStream(d), -1))
        assertArrayEquals(d, StreamRead.readAll(ByteArrayInputStream(d), 0))
    }

    @Test
    fun anEmptyFileIsEmpty() {
        assertEquals(0, StreamRead.readAll(ByteArrayInputStream(ByteArray(0)), 100).size)
    }
}
