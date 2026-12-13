package org.forestnav.app.map

import org.gcap.core.ShpFormat
import org.gcap.core.nav.OneAtATime

/** The one network build allowed at a time in this process; the worker releases it, whatever happens to the screen. */
object NetworkBuilds {
    val gate = OneAtATime()
}

object NetworkCandidates {
    /** [problem] is set when the layer could not be counted; the layer is still offered. */
    class Counted(val stem: String, val features: Int, val vertices: Int, val problem: String?)

    /**
     * Layers worth offering, in name order. A layer that is itself a saved network (`X_network`, `network_X`)
     * is left out: its name looks routable, but it is the output of a build.
     */
    fun stemsToOffer(files: List<String>, isRoutable: (String) -> Boolean): List<String> {
        val savedNetworks = files
            .filter { it.endsWith(".shp", true) }
            .map { it.substringBeforeLast('.').lowercase() }
            .filter { it.endsWith("_network") || it.startsWith("network_") }
            .toSet()
        return files
            .filter { it.endsWith(".shp", true) }
            .map { it.substringBeforeLast('.') }
            .distinct()
            .filter { isRoutable(it) }
            .filterNot { it.lowercase() in savedNetworks }
            .sorted()
    }

    /** Heavy for a big layer, so call it off the main thread. Lets go of the file's bytes afterwards. */
    fun count(dir: MapFileDir, stem: String): Counted {
        val name = "$stem.shp"
        return try {
            val info = dir.readHeader(name, 100)?.let { runCatching { ShpFormat.shpHeader(it) }.getOrNull() }
                ?: return Counted(stem, 0, 0, "its header could not be read")
            val bytes = dir.readFile(name) ?: return Counted(stem, 0, 0, "it could not be read")
            val shapes = ShpFormat.readShp(bytes, info.xmin, info.ymin, info.xmax, info.ymax)
            Counted(stem, shapes.size, shapes.sumOf { sh -> sh.parts.sumOf { it.size } }, null)
        } catch (e: OutOfMemoryError) {
            Counted(stem, 0, 0, "too big to count with this phone's memory")
        } catch (e: Exception) {
            Counted(stem, 0, 0, "it could not be read (${e.message ?: e.javaClass.simpleName})")
        } finally {
            dir.dropCached(name)
        }
    }
}
