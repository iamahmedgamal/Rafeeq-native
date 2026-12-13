package eg.rafeeq.app.worship

import eg.rafeeq.app.core.PermState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionPanelsTest {
    @Test fun refusedShowsThePanelNotTheLine() {
        val p = prayerPermissionPanels(cityChosen = false, hasFix = false, location = PermState.DENIED, notifications = PermState.UNKNOWN)
        assertTrue(p.locationRefused); assertFalse(p.locationNotGranted); assertFalse(p.notificationsRefused)
    }

    @Test fun notAskedYetShowsTheLine() {
        val p = prayerPermissionPanels(cityChosen = false, hasFix = false, location = PermState.UNKNOWN, notifications = PermState.GRANTED)
        assertFalse(p.locationRefused); assertTrue(p.locationNotGranted)
    }

    @Test fun grantedShowsNothingAboutLocation() {
        val p = prayerPermissionPanels(cityChosen = false, hasFix = true, location = PermState.GRANTED, notifications = PermState.GRANTED)
        assertFalse(p.locationRefused); assertFalse(p.locationNotGranted)
    }

    @Test fun aChosenCitySuppressesBothLocationNotices() {
        val p = prayerPermissionPanels(cityChosen = true, hasFix = false, location = PermState.DENIED, notifications = PermState.GRANTED)
        assertFalse(p.locationRefused); assertFalse(p.locationNotGranted)
    }

    @Test fun notificationsAreIndependentOfLocation() {
        val p = prayerPermissionPanels(cityChosen = true, hasFix = true, location = PermState.GRANTED, notifications = PermState.DENIED)
        assertTrue(p.notificationsRefused)
    }
}
