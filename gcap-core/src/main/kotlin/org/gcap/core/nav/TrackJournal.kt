package org.gcap.core.nav

import java.io.File
import java.io.FileOutputStream

/**
 * Append-only, so a kill at any moment loses at most the half-written last line, which
 * [read] ignores. Nothing is rewritten, so a long recording costs the same per fix as a short one.
 */
class TrackJournal(private val file: File) {

    data class Header(
        val layer: String,
        val zone: Int,
        val southern: Boolean,
        val startedMs: Long,
        val intervalSec: Int,
        val minDistanceM: Double,
        val maxJumpM: Double,
    )

    /** [atMs] is the monotonic stamp the recorder filters on; [wallMs] is the real time for the GPX. */
    data class Point(val e: Double, val n: Double, val atMs: Long, val wallMs: Long)

    class Recovered(val header: Header, val points: List<Point>)

    val exists: Boolean get() = file.exists()

    fun begin(h: Header) {
        file.parentFile?.mkdirs()
        val line = listOf(
            MAGIC, clean(h.layer), h.zone, if (h.southern) 1 else 0,
            h.startedMs, h.intervalSec, h.minDistanceM, h.maxJumpM,
        ).joinToString("\t") + "\n"
        FileOutputStream(file, false).use {
            it.write(line.toByteArray(Charsets.UTF_8))
            it.fd.sync()
        }
    }

    /** One write per line; not forced to flash because this runs on the main thread and a process kill cannot lose bytes the system already has. */
    fun append(p: Point) {
        val line = "P\t${p.e}\t${p.n}\t${p.atMs}\t${p.wallMs}\n"
        FileOutputStream(file, true).use { it.write(line.toByteArray(Charsets.UTF_8)) }
    }

    fun read(): Recovered? = try {
        if (!file.exists()) null else parse(file.readText(Charsets.UTF_8))
    } catch (e: Exception) {
        null
    }

    fun clear() {
        runCatching { file.delete() }
    }

    companion object {
        private const val MAGIC = "FNTRACK1"

        private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

        internal fun parse(text: String): Recovered? {
            // a final piece with no newline was still being written when the process died
            val lines = text.split('\n').dropLast(1)
            if (lines.isEmpty()) return null
            val h = lines[0].split('\t')
            if (h.size != 8 || h[0] != MAGIC) return null
            val header = try {
                Header(
                    layer = h[1], zone = h[2].toInt(), southern = h[3] == "1",
                    startedMs = h[4].toLong(), intervalSec = h[5].toInt(),
                    minDistanceM = h[6].toDouble(), maxJumpM = h[7].toDouble(),
                )
            } catch (e: NumberFormatException) {
                return null
            }
            val points = ArrayList<Point>()
            for (i in 1 until lines.size) {
                val f = lines[i].split('\t')
                if (f.size != 5 || f[0] != "P") continue
                val e = f[1].toDoubleOrNull() ?: continue
                val n = f[2].toDoubleOrNull() ?: continue
                val at = f[3].toLongOrNull() ?: continue
                val wall = f[4].toLongOrNull() ?: continue
                if (!e.isFinite() || !n.isFinite()) continue
                points.add(Point(e, n, at, wall))
            }
            return Recovered(header, points)
        }
    }
}
