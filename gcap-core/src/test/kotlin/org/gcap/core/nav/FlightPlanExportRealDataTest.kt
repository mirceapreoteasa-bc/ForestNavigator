package org.gcap.core.nav

import org.gcap.core.ShpFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** The new flight-plan path on the real survey layers, with the exact column names the app uses. */
class FlightPlanExportRealDataTest {

    @TempDir
    lateinit var tmp: File

    private val dir = File(System.getenv("FORNAV_DATA") ?: File(System.getProperty("user.home"), "ForestNavigator/FOR_NAV").path)
    private val dbf get() = File(dir, "Air_Calls_YR_4.dbf")
    private val prjFile get() = File(dir, "Air_Calls_YR_4.prj")

    private fun need() = assumeTrue(
        dbf.exists() && prjFile.exists() && File(dir, "flight_path.shp").exists(),
        "survey layers are not in $dir",
    )

    private fun table() = AirCallsTable.parse(dbf.readBytes(), "Air_Calls_YR_4", "CALL_ID", "X_Coor", "Y_Coor")

    private fun path(): List<DoubleArray> {
        val bytes = File(dir, "flight_path.shp").readBytes()
        val h = ShpFormat.shpHeader(bytes)!!
        return ShpFormat.readShp(bytes, h.xmin, h.ymin, h.xmax, h.ymax).flatMap { s ->
            s.parts.map { part -> DoubleArray(part.size * 2).also { f -> part.forEachIndexed { i, p -> f[i * 2] = p[0]; f[i * 2 + 1] = p[1] } } }
        }.filter { it.size >= 4 }
    }

    @Test fun theAirCallsTableReadsInOnePassWithTheAppsColumnNames() {
        need()
        val t0 = System.nanoTime()
        val r = table()
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("REALEXPORT air calls: ${r.calls.size} read, ${r.skipped} skipped, problem=${r.problem}, in $ms ms")
        assertNull(r.problem)
        assertTrue(r.calls.size > 100)
    }

    @Test fun theRealPrjPassesTheZoneCheckAndAWrongZoneDoesNot() {
        need()
        val prj = prjFile.readText()
        val declared = Utm.declaredZone(prj)
        println("REALEXPORT air_calls.prj declares zone $declared")
        assertTrue(declared != null)
        assertTrue(FlightPlanExport.checkZone("Air_Calls_YR_4", prj, declared) is FlightPlanExport.ZoneCheck.Ok)
        val wrong = if (declared == 10) 9 else 10
        assertTrue(FlightPlanExport.checkZone("Air_Calls_YR_4", prj, wrong) is FlightPlanExport.ZoneCheck.Refused)
        assertTrue(FlightPlanExport.checkZone("Air_Calls_YR_4", null, declared) is FlightPlanExport.ZoneCheck.Refused)
    }

    @Test fun theRealSurveyBuildsOnTheFlownLineAndExportsEveryFile() {
        need()
        val calls = table().calls
        val b = FlightPlanBuilder.build(calls, path())
        println("REALEXPORT plan: ${b::class.simpleName}, ${b.plan.segments.size} legs, " +
            "${b.plan.segments.count { it.traced }} traced")
        assertTrue(b is PlanBuild.Flown, "the real survey must not fall back to straight lines: $b")
        val out = File(tmp, "out").also { it.mkdirs() }
        val prj = prjFile.readText()
        val w = FlightPlanWriter(b.plan, calls)
        w.writeLegs(out, "real_legs", prj); w.writeCalls(out, "real_calls", prj); w.writeContinuous(out, "real", prj)
        FlightPlanWriter.writeFlightPlanGpx(b.plan, calls, out, "real", prj)
        val dest = File(tmp, "dest").also { it.mkdirs() }
        val target = object : FlightPlanExport.Target {
            override fun write(name: String, bytes: ByteArray): Boolean { File(dest, name).writeBytes(bytes); return true }
            override fun sizeOf(name: String) = File(dest, name).takeIf { it.exists() }?.length()
        }
        val o = FlightPlanExport.copyAll(
            out.listFiles()!!.sortedBy { it.name }.map { f -> FlightPlanExport.Item(f.name) { f.readBytes() } }, target,
        )
        println("REALEXPORT export: ${o.total} files, ${dest.listFiles()!!.sumOf { it.length() } / 1024} kB, complete=${o.complete}")
        assertTrue(o.complete)
        assertEquals(out.listFiles()!!.size, dest.listFiles()!!.size)
    }

    @Test fun anUnusablePathOnTheRealCallsIsReportedAsStraightLines() {
        need()
        val calls = table().calls
        val b = FlightPlanBuilder.build(calls, null, "flight_path.shp is not in the project folder")
        assertTrue(b is PlanBuild.StraightFallback)
        assertTrue(b.plan.segments.none { it.traced })
        assertEquals(FlightPlan.build(calls).segments.size, b.plan.segments.size)
    }
}
