package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The family screen at 320dp with the child selected, not the self member. The child is two months old, so
 * this is the view that carries the infant card and the vaccine strip that used to clip at this width.
 * Tall device config so nothing is cut off at the bottom; light and dark.
 */
class Family320ChildShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2600, density = com.android.resources.Density.XHIGH
        )
    )

    private fun services(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
            )
        )
        return AppServices(store = store)
    }

    private fun shot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(services(), NavState(), initialSel = "c1")
        }
    }

    @Test fun child320() = shot("family_child_320", false)
    @Test fun child320Dark() = shot("family_child_320_dark", true)
}
