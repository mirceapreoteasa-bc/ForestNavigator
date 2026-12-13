package org.gcap.core.nav

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** The whole export chain on real files: write the plan, copy it across, check what arrived. */
class FlightPlanExportFilesTest {

    @TempDir
    lateinit var tmp: File

    private val prj = """PROJCS["NAD_1983_UTM_Zone_10N",GEOGCS["GCS_North_American_1983"],PROJECTION["Transverse_Mercator"],UNIT["Meter",1.0]]"""

    private val calls = listOf(
        AirCall("001A", 500000.0, 5450000.0), AirCall("001", 500050.0, 5450000.0), AirCall("001B", 500100.0, 5450000.0),
        AirCall("002A", 501000.0, 5450000.0), AirCall("002", 501050.0, 5450000.0), AirCall("002B", 501100.0, 5450000.0),
    )

    private val path: List<DoubleArray> = run {
        val pts = ArrayList<Double>()
        var x = 499_800.0
        while (x <= 501_300.0) { pts.add(x); pts.add(5_450_000.0); x += 25.0 }
        listOf(pts.toDoubleArray())
    }

    /** A folder on disk standing in for the project folder. */
    private class DiskFolder(val dir: File) : FlightPlanExport.Target {
        override fun write(name: String, bytes: ByteArray): Boolean { File(dir, name).writeBytes(bytes); return true }
        override fun sizeOf(name: String): Long? = File(dir, name).takeIf { it.exists() }?.length()
    }

    private fun prepare(name: String): File {
        val plan = (FlightPlanBuilder.build(calls, path) as PlanBuild.Flown).plan
        val out = File(tmp, "prepared").also { it.mkdirs() }
        val w = FlightPlanWriter(plan, calls)
        w.writeLegs(out, "${name}_legs", prj)
        w.writeCalls(out, "${name}_calls", prj)
        w.writeContinuous(out, name, prj)
        FlightPlanWriter.writeFlightPlanGpx(plan, calls, out, name, prj)
        return out
    }

    private fun items(dir: File) = dir.listFiles()!!.filter { it.isFile }.sortedBy { it.name }
        .map { f -> FlightPlanExport.Item(f.name) { f.readBytes() } }

    @Test fun theWholePreparedSetArrivesAndIsChecked() {
        val out = prepare("fp")
        val dest = File(tmp, "project/fp").also { it.mkdirs() }
        val told = ArrayList<String>()
        val o = FlightPlanExport.copyAll(items(out), DiskFolder(dest)) { i, n, name -> told.add("$i/$n $name") }
        assertTrue(o.complete, "failed: ${o.failed.map { it.name + ": " + it.why }}")
        val names = dest.listFiles()!!.map { it.name }.toSet()
        for (stem in listOf("fp_legs", "fp_calls", "fp")) {
            for (ext in listOf("shp", "shx", "dbf", "prj")) assertTrue("$stem.$ext" in names, "missing $stem.$ext in $names")
        }
        assertTrue("fp.gpx" in names)
        assertEquals(out.listFiles()!!.size, o.total)
        assertEquals("1/${o.total}", told.first().substringBefore(' '))
        assertEquals("${o.total}/${o.total}", told.last().substringBefore(' '))
        println("FlightPlanExport: ${o.total} files written and checked: ${told.joinToString { it.substringAfter(' ') }}")
    }

    @Test fun theExportedFilesAreTaggedWithTheAirCallsOwnPrjAndCarryEveryPoint() {
        val out = prepare("fp")
        assertEquals(prj, File(out, "fp.prj").readText())
        assertEquals(prj, File(out, "fp_calls.prj").readText())
        val gpx = File(out, "fp.gpx").readText()
        assertTrue(Regex("<trkpt").findAll(gpx).count() >= 3, "the GPX must hold the plan's points")
    }

    @Test fun aFileGoneMissingFromTheFolderStopsTheExportBeingCalledComplete() {
        val out = prepare("fp")
        val dest = File(tmp, "project/fp").also { it.mkdirs() }
        val flaky = object : FlightPlanExport.Target {
            val real = DiskFolder(dest)
            override fun write(name: String, bytes: ByteArray) = if (name == "fp.gpx") true else real.write(name, bytes)
            override fun sizeOf(name: String) = real.sizeOf(name)
        }
        val o = FlightPlanExport.copyAll(items(out), flaky)
        assertFalse(o.complete)
        assertEquals(listOf("fp.gpx"), o.failed.map { it.name })
        // the prepared copy is untouched, so a retry has everything it needs
        assertTrue(File(out, "fp.gpx").exists())
        val retry = FlightPlanExport.copyAll(items(out).filter { it.name == "fp.gpx" }, DiskFolder(dest))
        assertTrue(retry.complete)
        assertTrue(File(dest, "fp.gpx").exists())
    }
}
