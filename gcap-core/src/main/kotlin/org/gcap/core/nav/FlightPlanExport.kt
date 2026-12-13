package org.gcap.core.nav

object FlightPlanExport {

    sealed class ZoneCheck {
        class Ok(val prj: String, val zone: Int) : ZoneCheck()
        class Refused(val reason: String) : ZoneCheck()
    }

    /**
     * The export writes the plan's coordinates unchanged and tags them with the calls' own .prj, so a
     * missing, non-UTM or different-zone .prj would label them wrongly. [Utm.classify] quietly assumes a
     * zone for blank text, so the text itself is checked first.
     */
    fun checkZone(layerName: String, prjText: String?, workingZone: Int?): ZoneCheck {
        if (prjText.isNullOrBlank()) {
            return ZoneCheck.Refused(
                "$layerName.prj is missing or empty, so the coordinate system of the air calls is not known. " +
                    "The export will not guess a UTM zone. Put the .prj beside the air calls and try again.",
            )
        }
        val kind = Utm.classify(prjText).kind
        if (kind != Utm.Crs.UTM_METERS) {
            return ZoneCheck.Refused(
                "$layerName.prj is not UTM metres (it reads as $kind). The export would label the plan's " +
                    "coordinates with the wrong system.",
            )
        }
        val declared = Utm.declaredZone(prjText) ?: return ZoneCheck.Refused(
            "$layerName.prj does not state which UTM zone it is in. The export will not guess one.",
        )
        if (workingZone == null) {
            return ZoneCheck.Refused(
                "The project's UTM zone has not been decided yet. Start the map first, then export.",
            )
        }
        if (declared != workingZone) {
            return ZoneCheck.Refused(
                "$layerName.prj is UTM zone $declared but this project works in zone $workingZone, " +
                    "so the plan on the map is not in the zone the .prj states.",
            )
        }
        return ZoneCheck.Ok(prjText, declared)
    }

    interface Target {
        fun write(name: String, bytes: ByteArray): Boolean

        /** Size of the file now in the target, or null when it is not there. */
        fun sizeOf(name: String): Long?
    }

    /** [read] is called only when the file is about to be written, so the whole export is never held at once. */
    class Item(val name: String, val read: () -> ByteArray)

    class Failure(val name: String, val why: String)

    class Outcome(val total: Int, val landed: List<String>, val failed: List<Failure>) {
        val complete: Boolean get() = failed.isEmpty() && landed.size == total
    }

    /**
     * Write every item, then look at the target to confirm each one is really there at the right size.
     * A file that fails is tried once more before being reported. Reporting success requires [Outcome.complete].
     */
    fun copyAll(
        items: List<Item>,
        target: Target,
        onFile: (index: Int, total: Int, name: String) -> Unit = { _, _, _ -> },
    ): Outcome {
        val landed = ArrayList<String>()
        val failed = ArrayList<Failure>()
        for ((i, item) in items.withIndex()) {
            onFile(i + 1, items.size, item.name)
            var why: String? = null
            for (attempt in 1..2) {
                why = try {
                    val bytes = item.read()
                    when {
                        !target.write(item.name, bytes) -> "the folder refused the write"
                        else -> {
                            val size = target.sizeOf(item.name)
                            when {
                                size == null -> "it is not in the folder after writing"
                                size != bytes.size.toLong() -> "it arrived as $size bytes instead of ${bytes.size}"
                                else -> null
                            }
                        }
                    }
                } catch (t: Throwable) {
                    "${t.javaClass.simpleName}${t.message?.let { ": $it" } ?: ""}"
                }
                if (why == null) break
            }
            if (why == null) landed.add(item.name) else failed.add(Failure(item.name, why))
        }
        return Outcome(items.size, landed, failed)
    }
}
