package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.FixedEntitlements
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.profile.ThemesSheetBody
import eg.rafeeq.app.pro.ui.ProWall
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.vault.ui.VaultScreen
import org.junit.Rule
import org.junit.Test

/**
 * The Pro walls, rendered: the three places where something is actually withheld (a second child's records, a vault
 * backup bigger than the plan, a locked colour theme). Each one is the account screen's own card, not a new visual, so
 * these images are the check that it reads as one product away from «حسابي».
 *
 * The entitlement answer is fixed false here on purpose: a wall only exists for a free account.
 *
 *   ./gradlew :app:testDebugUnitTest -Ppaparazzi=true --tests 'eg.rafeeq.app.ProWallShots'
 */
class ProWallShots {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2400, density = com.android.resources.Density.XHIGH
        )
    )

    private fun free() = AppServices(store = MemoryStore(), entitlements = FixedEntitlements(false))

    private val self = FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21")
    private val first = FamilyMember("c1", "سلمى", "طفل", birthDate = "2026-10-01")
    private val second = FamilyMember("c2", "يوسف", "طفل", birthDate = "2023-04-12")

    @Test fun proWallAlone() = paparazzi.snapshot("pro_wall_320") {
        RafeeqTheme { ProWall(free(), "بيانات كل الأطفال", "الباقة المجانية بتفتح بيانات طفل واحد.") }
    }

    @Test fun proWallAloneDark() = paparazzi.snapshot("pro_wall_320_dark") {
        RafeeqTheme(theme = "classic", forceDark = true) {
            ProWall(free(), "بيانات كل الأطفال", "الباقة المجانية بتفتح بيانات طفل واحد.")
        }
    }

    @Test fun familyWall() {
        val store = MemoryStore()
        FamilyStore.writeMembers(store, listOf(self, first, second))
        paparazzi.snapshot("pro_wall_family") {
            RafeeqTheme {
                FamilyScreen(
                    AppServices(store = store, entitlements = FixedEntitlements(false)),
                    NavState(), initialSel = "c1", initialTab = "meds"
                )
            }
        }
    }

    @Test fun vaultWall() = paparazzi.snapshot("pro_wall_vault") {
        RafeeqTheme {
            VaultScreen(free(), NavState(), startUnlocked = true, startProWall = true)
        }
    }

    @Test fun themesWall() = paparazzi.snapshot("pro_wall_themes") {
        RafeeqTheme {
            ThemesSheetBody(
                appTheme = "classic", isPro = false, grantedThemes = emptySet(),
                message = "هذه السمة متاحة للمشتركين فقط.", onPick = {}, onLockedTap = {},
                proWall = { ProWall(free(), "ثيمات الألوان", "الثيمات الحصرية ضمن رفيق برو.") },
                startWall = true,
            )
        }
    }
}
