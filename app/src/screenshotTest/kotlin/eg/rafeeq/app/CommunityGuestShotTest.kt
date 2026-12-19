package eg.rafeeq.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.community.ui.CommunityGuest
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The community's guest state (Muse, 2026-12-19): community mark, one sentence plus its continuation, a
 * full-width 50dp action, and a block that holds the screen instead of leaving its lower half dead.
 *
 * Framed inside the real [ScreenScaffold] so the 16dp page padding is the scaffold's own, not a second one.
 */
class CommunityGuestShotTest {

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1600))

    @Test fun guestLight() = paparazzi.snapshot("community_guest_light") {
        RafeeqTheme { Surface(Modifier.fillMaxSize()) { ScreenScaffold("المجتمع") { CommunityGuest(signInBusy = false) {} } } }
    }

    @Test fun guestDark() = paparazzi.snapshot("community_guest_dark") {
        RafeeqTheme(theme = "classic", forceDark = true) {
            Surface(Modifier.fillMaxSize()) { ScreenScaffold("المجتمع") { CommunityGuest(signInBusy = false) {} } }
        }
    }

    @Test fun guestBusy() = paparazzi.snapshot("community_guest_busy_light") {
        RafeeqTheme { Surface(Modifier.fillMaxSize()) { ScreenScaffold("المجتمع") { CommunityGuest(signInBusy = true) {} } } }
    }
}
