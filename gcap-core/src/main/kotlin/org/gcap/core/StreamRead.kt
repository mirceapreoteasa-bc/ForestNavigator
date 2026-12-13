package org.gcap.core

import java.io.InputStream

object StreamRead {
    /** Allocated at the known size so a large file is held once; the usual grow-and-copy buffer briefly holds about double. */
    fun readAll(input: InputStream, expectedSize: Long): ByteArray {
        if (expectedSize <= 0L || expectedSize > MAX_EXACT) return input.readBytes()
        var buf = ByteArray(expectedSize.toInt())
        var n = 0
        while (n < buf.size) {
            val r = input.read(buf, n, buf.size - n)
            if (r < 0) return buf.copyOf(n)
            n += r
        }
        val extra = input.read()
        if (extra < 0) return buf
        // longer than promised: keep going the ordinary way
        val rest = input.readBytes()
        val out = ByteArray(buf.size + 1 + rest.size)
        System.arraycopy(buf, 0, out, 0, buf.size)
        out[buf.size] = extra.toByte()
        System.arraycopy(rest, 0, out, buf.size + 1, rest.size)
        return out
    }

    private const val MAX_EXACT = Int.MAX_VALUE - 16L
}
