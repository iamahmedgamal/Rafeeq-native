package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.community.NoBackendCommunityRepository
import eg.rafeeq.app.community.ui.PostComposer
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * Test renders, not device shots: the ask-and-share composer as an admin sees it, and as a member sees it.
 *
 * Why a render and not a device screenshot: the community screen swaps itself for the sign-in gateway for anyone
 * who is not signed in (CommunityFeedScreen), and the emulator the harness runs has no Google account - so the
 * composer and the «النشر كحساب رفيق الرسمي» toggle cannot be photographed there at all. These two frames prove
 * the layout without an account.
 *
 * What a render cannot prove: the keyboard state. Paparazzi draws without an IME, so the composer's behaviour
 * with the keyboard open (the white gap above it) is not exercised here - that one still needs a device.
 */
class CommunityComposerShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1600, density = Density.XHIGH)
    )

    private fun shot(name: String, isAdmin: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize()) {
                PostComposer(
                    repo = NoBackendCommunityRepository,
                    health = true,
                    isPro = true,
                    isAdmin = isAdmin,
                    onDone = {},
                    onMessage = {},
                )
            }
        }
    }

    /** The admin composer: the «النشر كحساب رفيق الرسمي» switch is present. */
    @Test fun adminComposer() = shot("community_composer_admin", isAdmin = true)

    /** The same form for a member: no official switch, everything else identical. */
    @Test fun memberComposer() = shot("community_composer_member", isAdmin = false)
}
