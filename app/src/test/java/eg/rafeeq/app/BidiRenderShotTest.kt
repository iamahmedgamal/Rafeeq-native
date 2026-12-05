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

    /**
     * Eight measurements, the most the chart ever plots, with weights that do not rise in a straight line: a
     * flat month then a jump. A fresh raster at the current commit, and the cap exercised.
     */
    private fun servicesWithEight(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
            )
        )
        val weights = listOf(3.9 to 51.0, 4.3 to 53.0, 4.4 to 54.0, 4.4 to 55.0, 5.0 to 57.0, 5.6 to 59.0, 6.2 to 61.0, 6.9 to 63.0)
        FamilyStore.writeGrowth(
            store,
            weights.mapIndexed { index, (w, h) ->
                GrowthEntry("g$index", "c1", "2026-11-${(5 + index).toString().padStart(2, '0')}", w, h)
            }.reversed()
        )
        return AppServices(store = store)
    }

    private fun growthEightShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(servicesWithEight(), NavState(), initialSel = "c1", initialTab = "growth")
        }
    }

    @Test fun growthEight320() = growthEightShot("growth_eight_320", false)
    @Test fun growthEight320Dark() = growthEightShot("growth_eight_320_dark", true)

    /** The medication tab with a course and a supplement, so the chips, the ticks and the bar are all drawn. */
    private fun servicesWithMeds(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
            )
        )
        FamilyStore.writeMeds(
            store,
            listOf(
                eg.rafeeq.app.family.FamilyMed(
                    id = "m1", memberId = "c1", name = "أموكسيسيلين", dose = "5 مل", hrs = 8, days = 7,
                    total = 21, taken = 5, startAt = "2026-12-01T08:00:00Z", ongoing = false,
                    doctor = "منى عبد الرحمن", diag = "التهاب الأذن"
                ),
                eg.rafeeq.app.family.FamilyMed(
                    id = "m2", memberId = "c1", name = "فيتامين د", dose = "قطرة", hrs = 24, days = 30,
                    total = 30, taken = 12, startAt = "2026-12-01T08:00:00Z", ongoing = true,
                    doctor = "", diag = ""
                )
            )
        )
        return AppServices(store = store)
    }

    private fun medsShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(servicesWithMeds(), NavState(), initialSel = "c1", initialTab = "meds")
        }
    }

    @Test fun meds320() = medsShot("meds_320", false)
    @Test fun meds320Dark() = medsShot("meds_320_dark", true)

    /** The fever tab with a reading and a dose in the unified timeline. */
    private fun servicesWithFever(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
            )
        )
        FamilyStore.writeMeds(
            store,
            listOf(
                eg.rafeeq.app.family.FamilyMed(
                    id = "m1", memberId = "c1", name = "باراسيتامول", dose = "2.5 مل", hrs = 6, days = 3,
                    total = 12, taken = 2, startAt = "2026-12-04T08:00:00Z", ongoing = false,
                    doctor = "", diag = "", doseHistory = listOf("2026-12-05T06:30:00Z")
                )
            )
        )
        FamilyStore.writeFevers(
            store,
            listOf(
                eg.rafeeq.app.family.FeverEntry(
                    id = "fv1", memberId = "c1", temp = "38.4", note = "كمادات فاترة",
                    at = "2026-12-05T07:10:00Z", remindAt = null
                )
            )
        )
        return AppServices(store = store)
    }

    private fun feverShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(servicesWithFever(), NavState(), initialSel = "c1", initialTab = "fever")
        }
    }

    @Test fun fever320() = feverShot("fever_320", false)
    @Test fun fever320Dark() = feverShot("fever_320_dark", true)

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
