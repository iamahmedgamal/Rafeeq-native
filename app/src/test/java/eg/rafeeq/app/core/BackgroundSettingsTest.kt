package eg.rafeeq.app.core

import eg.rafeeq.app.tutorial.PermsCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundSettingsTest {
    @Test fun everyKnownBrandHasItsOwnScreenFirst() {
        for (m in listOf("Xiaomi", "Redmi", "POCO", "samsung", "HUAWEI", "HONOR", "OPPO", "realme", "OnePlus"))
            assertTrue(m, BackgroundSettings.candidates(m).isNotEmpty())
        assertTrue(BackgroundSettings.candidates("Google").isEmpty())
    }

    @Test fun onlyAutostartBrandsAreToldAboutAutostart() {
        assertTrue(BackgroundSettings.hasAutostartGate("Xiaomi"))
        assertFalse(BackgroundSettings.hasAutostartGate("samsung"))
        assertFalse(BackgroundSettings.hasAutostartGate("Google"))
        assertNotEquals(PermsCopy.batteryRestrictedNote, PermsCopy.batteryNoteFor("Xiaomi"))
        assertEquals(PermsCopy.batteryRestrictedNote, PermsCopy.batteryNoteFor("samsung"))
    }
}
