package org.gcap.core

import java.io.File

/**
 * Where the real-data tests find the survey layers and write their exports. The data is not in the
 * repository, so each location can be set by an environment variable; tests skip when it is absent.
 */
object RealData {
    val root: File = File(System.getenv("FORNAV_ROOT") ?: File(System.getProperty("user.home"), "ForestNavigator").path)
    val dir: File = File(System.getenv("FORNAV_DATA") ?: File(root, "FOR_NAV").path)
    val export: File = File(System.getenv("FORNAV_EXPORT") ?: File(root, "flight_plan_export").path)
    val basemap: File = File(System.getenv("FORNAV_BASEMAP") ?: File(root, "basemap_build").path)
    val healingExport: File = File(root, "healing_export")

    fun file(name: String) = File(dir, name)
}
