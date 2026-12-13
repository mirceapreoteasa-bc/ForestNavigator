package org.forestnav.app.map

/**
 * What differs between the field devices, chosen by the installer that was built for each (see the flavours in
 * `app/build.gradle.kts`). The layout itself still adapts to the screen; this holds only the choices a screen size
 * alone does not settle.
 */
data class DeviceProfile(
    /** Installer flavour: bv9800, bv5200, active8, armor30. */
    val id: String,
    val label: String,
    /** Part of the `Build.MODEL` that the device reports, to warn when an installer is on the wrong device. */
    val model: String,
    /**
     * Text scale forced inside the app, or null to follow the system. The BV9800 runs its system text at 1.0 and
     * the others at 1.3; every size in the app is in sp, so the BV9800 gets 1.3 here and only this app changes.
     */
    val fontScale: Float?,
    /** Share of the width the button panel takes in landscape: less on the 10-inch tablet, where the map needs it. */
    val landscapePanelWeight: Float,
) {
    /** True when this installer is running on a device it was not built for. */
    fun isOtherDevice(buildModel: String): Boolean =
        !buildModel.replace('_', ' ').contains(model, ignoreCase = true)

    companion object {
        fun forFlavor(id: String, label: String, model: String): DeviceProfile = when (id) {
            "bv9800" -> DeviceProfile(id, label, model, fontScale = 1.3f, landscapePanelWeight = 0.42f)
            "active8" -> DeviceProfile(id, label, model, fontScale = null, landscapePanelWeight = 0.30f)
            else -> DeviceProfile(id, label, model, fontScale = null, landscapePanelWeight = 0.42f)
        }

        val current: DeviceProfile by lazy {
            forFlavor(DeviceFlavor.ID, DeviceFlavor.LABEL, DeviceFlavor.MODEL)
        }
    }
}
