package org.gcap.core.nav

import org.gcap.core.ShpFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AirCallsTableTest {

    private fun table(
        fields: List<Pair<String, Int>> = listOf("CALL_ID" to 10, "X_Coor" to 14, "Y_Coor" to 14),
        rows: List<List<String>>,
    ) = ShpFormat.buildDbfFields(fields, rows)

    private fun parse(dbf: ByteArray) = AirCallsTable.parse(dbf, "Air_Calls_YR_4", "CALL_ID", "X_Coor", "Y_Coor")

    @Test fun everyRowBecomesACallInOnePass() {
        val r = parse(table(rows = listOf(
            listOf("001A", "500000.5", "5450000.25"),
            listOf("001", "500050", "5450000"),
            listOf("001B", "500100", "5450000"),
        )))
        assertNull(r.problem)
        assertEquals(listOf("001A", "001", "001B"), r.calls.map { it.name })
        assertEquals(500000.5, r.calls[0].e, 0.0)
        assertEquals(5450000.25, r.calls[0].n, 0.0)
        assertEquals(0, r.skipped)
    }

    @Test fun columnNamesIgnoreCaseAndOtherColumnsAreLeftAlone() {
        val r = AirCallsTable.parse(
            table(
                fields = listOf("OBJECTID" to 6, "call_id" to 10, "x_coor" to 14, "Y_COOR" to 14, "NOTE" to 20),
                rows = listOf(listOf("1", "007A", "1", "2", "hello")),
            ),
            "air", "CALL_ID", "X_Coor", "Y_Coor",
        )
        assertEquals(listOf("007A"), r.calls.map { it.name })
    }

    @Test fun rowsWithoutANameOrACoordinateAreSkippedAndCounted() {
        val r = parse(table(rows = listOf(
            listOf("001A", "500000", "5450000"),
            listOf("", "500010", "5450010"),
            listOf("002A", "n/a", "5450020"),
            listOf("003A", "500030", ""),
            listOf("004A", "NaN", "5450040"),
            listOf("  005A  ", " 500050 ", " 5450050 "),
        )))
        assertEquals(listOf("001A", "005A"), r.calls.map { it.name })
        assertEquals(4, r.skipped)
        assertNull(r.problem)
    }

    @Test fun aMissingColumnIsNamedInTheProblem() {
        val r = parse(table(fields = listOf("CALL_ID" to 10, "X_Coor" to 14), rows = listOf(listOf("001A", "1"))))
        assertTrue(r.calls.isEmpty())
        assertNotNull(r.problem)
        assertTrue(r.problem!!.contains("Y_Coor"), r.problem)
        assertTrue(!r.problem!!.contains("CALL_ID"), r.problem)
    }

    @Test fun anEmptyTableIsAProblemNotAnEmptySuccess() {
        val r = parse(table(rows = emptyList()))
        assertTrue(r.calls.isEmpty())
        assertTrue(r.problem!!.contains("No air calls"), r.problem)
    }

    @Test fun nothingUsableIsAProblemAndReportsTheSkips() {
        val r = parse(table(rows = listOf(listOf("", "", ""), listOf("x", "y", "z"))))
        assertTrue(r.calls.isEmpty())
        assertEquals(2, r.skipped)
        assertNotNull(r.problem)
    }

    @Test fun garbageBytesAreAProblemNotACrash() {
        val r = parse(ByteArray(10) { 7 })
        assertTrue(r.calls.isEmpty())
        assertNotNull(r.problem)
    }

    @Test fun aBigTableReadsInOnePassAndStaysInOrder() {
        val rows = (1..5000).map { listOf("%04dA".format(it), "${500000 + it}", "${5450000 + it}") }
        val r = parse(table(rows = rows))
        assertEquals(5000, r.calls.size)
        assertEquals("5000A", r.calls.last().name)
        assertEquals(505000.0, r.calls.last().e, 0.0)
    }
}
