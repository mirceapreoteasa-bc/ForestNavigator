package org.forestnav.app.map

import java.io.File

/**
 * The repository root (for the ODS design files) and the survey folder, which is not in the
 * repository: set FORNAV_DATA or FORNAV_ROOT to point at it; tests skip when it is absent.
 */
object RealData {
    val project: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }
    val root: File = File(System.getenv("FORNAV_ROOT") ?: File(System.getProperty("user.home"), "ForestNavigator").path)
    val dir: File = File(System.getenv("FORNAV_DATA") ?: File(root, "FOR_NAV").path)
}
