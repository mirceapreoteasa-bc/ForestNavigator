package org.forestnav.app.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfileTest {

    @Test
    fun eachInstallerRecognisesTheModelItsDeviceReports() {
        // Build.MODEL as the phones on the bench report it
        assertFalse(DeviceProfile.forFlavor("armor30", "", "Armor 30").isOtherDevice("Armor 30 Pro"))
        assertFalse(DeviceProfile.forFlavor("active8", "", "Active 8").isOtherDevice("Active 8 Pro"))
        assertFalse(DeviceProfile.forFlavor("bv5200", "", "BV5200").isOtherDevice("BV5200 Pro"))
        assertFalse(DeviceProfile.forFlavor("bv9800", "", "BV9800").isOtherDevice("BV9800_Pro"))
        assertTrue(DeviceProfile.forFlavor("armor30", "", "Armor 30").isOtherDevice("BV5200 Pro"))
    }

    @Test
    fun onlyTheBv9800ForcesTheTextScaleAndTheTabletGivesTheMapMoreRoom() {
        assertEquals(1.3f, DeviceProfile.forFlavor("bv9800", "", "").fontScale)
        assertNull(DeviceProfile.forFlavor("armor30", "", "").fontScale)
        assertTrue(DeviceProfile.forFlavor("active8", "", "").landscapePanelWeight < DeviceProfile.forFlavor("bv5200", "", "").landscapePanelWeight)
    }

    @Test
    fun theProfileMatchesTheFlavourThisTestWasBuiltFor() {
        assertEquals(DeviceFlavor.ID, DeviceProfile.current.id)
        assertTrue(DeviceProfile.current.label.isNotBlank())
    }
}
