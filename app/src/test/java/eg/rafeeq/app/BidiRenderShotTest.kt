package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.profile.AdvicePolicy
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.profile.NotifSheetBody
import eg.rafeeq.app.profile.PfSheetPanel
import eg.rafeeq.app.profile.QuietHours
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The two bidi sites main asked to see rather than only assert, rendered at 320dp in light and dark:
 * the WHO weight and height ranges on the growth tab, and the quiet-hours times in the notification sheet.
 */
class BidiRenderShotTest {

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

    private fun growthShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(services(), NavState(), initialSel = "c1", initialTab = "growth")
        }
    }

    @Test fun growth320() = growthShot("bidi_growth_320", false)
    @Test fun growth320Dark() = growthShot("bidi_growth_320_dark", true)

    /** The chart needs two measurements before it draws at all, so this is the view with the line and its labels. */
    private fun servicesWithGrowth(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
            )
        )
        FamilyStore.writeGrowth(
            store,
            listOf(
                GrowthEntry("g5", "c1", "2026-11-28", 5.4, 58.0),
                GrowthEntry("g4", "c1", "2026-11-21", 5.1, 57.0),
                GrowthEntry("g3", "c1", "2026-11-14", 4.8, 56.0),
                GrowthEntry("g2", "c1", "2026-11-07", 4.5, 55.0),
                GrowthEntry("g1", "c1", "2026-10-31", 4.1, 53.5)
            )
        )
        return AppServices(store = store)
    }

    private fun growthChartShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(servicesWithGrowth(), NavState(), initialSel = "c1", initialTab = "growth")
        }
    }

    @Test fun growthChart320() = growthChartShot("growth_chart_320", false)
    @Test fun growthChart320Dark() = growthChartShot("growth_chart_320_dark", true)

    private val prefs = NotifPrefs(
        mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "silent", "Maghrib" to "adhan", "Isha" to "off"),
        "voice", "cairo_abdulbasit", "tone2", true, true, true, true, false,
        QuietHours(true, "23:00", "06:30"),
        mapOf("smartAdhkar" to "sound", "smartFasting" to "silent", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "silent")
    )
    private val policy = AdvicePolicy(true, 3, true, QuietHours(), mapOf("smartAdhkar" to "silent", "smartFasting" to "silent", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "off"), "")

    private fun notifShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            PfSheetPanel("تنبيهات الصلاة والنغمات", {}, scrollable = false) {
                NotifSheetBody(prefs, policy, null, "", false, false, {})
            }
        }
    }

    @Test fun notif320() = notifShot("bidi_notif_320", false)
    @Test fun notif320Dark() = notifShot("bidi_notif_320_dark", true)
}
