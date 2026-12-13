package org.gcap.core.nav

import org.gcap.core.ShpFormat

object AirCallsTable {
    /** [problem] is set when no usable calls came out; [skipped] counts rows left out for a missing name or coordinate. */
    class Read(val calls: List<AirCall>, val problem: String?, val skipped: Int = 0)

    /** One pass over the table, however many columns are wanted; the old reading parsed it once per column. */
    fun parse(dbf: ByteArray, layerName: String, idField: String, eField: String, nField: String): Read {
        val fields = try {
            ShpFormat.dbfHeader(dbf).fields
        } catch (e: Exception) {
            return Read(emptyList(), "$layerName.dbf could not be read (${e.message ?: e.javaClass.simpleName}).")
        }
        fun index(name: String) = fields.indexOfFirst { it.name.equals(name, ignoreCase = true) }
        val iId = index(idField)
        val iE = index(eField)
        val iN = index(nField)
        val missing = listOfNotNull(
            idField.takeIf { iId < 0 }, eField.takeIf { iE < 0 }, nField.takeIf { iN < 0 },
        )
        if (missing.isNotEmpty()) {
            return Read(emptyList(), "$layerName.dbf has no ${missing.joinToString(" / ")} column.")
        }
        val rows = try {
            ShpFormat.readDbfRows(dbf)
        } catch (e: Exception) {
            return Read(emptyList(), "$layerName.dbf could not be read (${e.message ?: e.javaClass.simpleName}).")
        }
        val calls = ArrayList<AirCall>(rows.size)
        var skipped = 0
        for (row in rows) {
            val name = row.values.getOrNull(iId)?.trim().orEmpty()
            val e = row.values.getOrNull(iE)?.trim()?.toDoubleOrNull()
            val n = row.values.getOrNull(iN)?.trim()?.toDoubleOrNull()
            if (name.isEmpty() || e == null || n == null || !e.isFinite() || !n.isFinite()) {
                skipped++
                continue
            }
            calls.add(AirCall(name, e, n))
        }
        if (calls.isEmpty()) return Read(emptyList(), "No air calls found in $layerName.dbf.", skipped)
        return Read(calls, null, skipped)
    }
}
