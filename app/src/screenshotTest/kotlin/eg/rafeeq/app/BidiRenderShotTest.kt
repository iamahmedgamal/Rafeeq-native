package eg.rafeeq.app

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

    /** The labs tab: one flagged result with a center, a note and a report photo, one unflagged. */
    private fun servicesWithLabs(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
            )
        )
        FamilyStore.writeLabs(
            store,
            listOf(
                eg.rafeeq.app.family.LabEntry(
                    id = "lb1", memberId = "c1", name = "Hb", value = "9.2", min = "11", max = "14",
                    date = "2026-12-04", center = "معمل المختبر", note = "أعيد التحليل بعد أسبوعين",
                    photo = reportPhoto
                ),
                eg.rafeeq.app.family.LabEntry(
                    id = "lb2", memberId = "c1", name = "CRP", value = "3", min = "", max = "5",
                    date = "2026-11-30", center = "معمل النيل", note = ""
                )
            )
        )
        return AppServices(store = store)
    }

    /** A real 120x160 JPEG as a data URL, so the row thumbnail decodes an image instead of a stub. */
    private val reportPhoto: String = "data:image/jpeg;base64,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"

    /**
     * A render has no Activity behind it, so the photo picker's registry has to be supplied by hand. The stub
     * launches nothing: a snapshot never picks a photo, it only draws the row that already has one.
     */
    private class StubRegistryOwner : androidx.activity.result.ActivityResultRegistryOwner {
        override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: androidx.activity.result.contract.ActivityResultContract<I, O>,
                input: I,
                options: androidx.core.app.ActivityOptionsCompat?
            ) = Unit
        }
    }

    private fun labsShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides StubRegistryOwner()
        ) {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                FamilyScreen(servicesWithLabs(), NavState(), initialSel = "c1", initialTab = "labs")
            }
        }
    }

    @Test fun labs320() = labsShot("labs_320", false)
    @Test fun labs320Dark() = labsShot("labs_320_dark", true)

    /** The same tab with nothing recorded, which is where the empty line has to show. */
    private fun labsEmptyShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides StubRegistryOwner()
        ) {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                val store = MemoryStore()
                FamilyStore.writeMembers(
                    store,
                    listOf(
                        FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                        FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
                    )
                )
                FamilyScreen(AppServices(store = store), NavState(), initialSel = "c1", initialTab = "labs")
            }
        }
    }

    /** First aid: the amber panel, the rose emergency pill (a dialer that can place a call), and the steps. */
    private fun firstAidShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            val store = MemoryStore()
            FamilyStore.writeMembers(
                store,
                listOf(
                    FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                    FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
                )
            )
            FamilyScreen(
                AppServices(store = store), NavState(),
                dialer = object : eg.rafeeq.app.family.ui.FamilyDialer {
                    override fun available(): Boolean = true
                    override suspend fun dial(number: String): Boolean = true
                },
                initialSel = "c1", initialTab = "firstaid"
            )
        }
    }

    /** Parenting Q&A: the age chips and the guide cards, as they ship. */
    private fun qaShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            val store = MemoryStore()
            FamilyStore.writeMembers(
                store,
                listOf(FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"))
            )
            FamilyScreen(AppServices(store = store), NavState(), initialSel = "self", initialTab = "qa")
        }
    }

    @Test fun qa320() = qaShot("qa_320", false)
    @Test fun qa320Dark() = qaShot("qa_320_dark", true)

    /** The unverified-edit sentence with its link, on a card surface. No bundled guide carries an edit. */
    private fun qaEditShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Box(
                Modifier.width(320.dp)
                    .background(if (dark) androidx.compose.ui.graphics.Color(0xFF0F292D) else androidx.compose.ui.graphics.Color.White)
                    .padding(12.dp)
            ) {
                eg.rafeeq.app.family.ui.QaEditNotice(
                    date = "2026-11-30",
                    url = "https://example.org/source",
                    color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.warning,
                    opener = eg.rafeeq.app.core.NoUrlOpener
                )
            }
        }
    }

    @Test fun qaEdit320() = qaEditShot("qa_edit_320", false)
    @Test fun qaEdit320Dark() = qaEditShot("qa_edit_320_dark", true)

    @Test fun firstAid320() = firstAidShot("firstaid_320", false)
    @Test fun firstAid320Dark() = firstAidShot("firstaid_320_dark", true)

    @Test fun labsEmpty320() = labsEmptyShot("labs_empty_320", false)
    @Test fun labsEmpty320Dark() = labsEmptyShot("labs_empty_320_dark", true)

    /** The vitals form: the date and time picker row and the note counter. */
    private fun vitalsShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(servicesWithVitals(), NavState(), initialSel = "self", initialTab = "vitals")
        }
    }

    /** Vitals with a red pressure reading, an ok one and a watch one, so the chips and the alert all draw. */
    private fun servicesWithVitals(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
            )
        )
        val base = 1_765_000_000_000L
        FamilyStore.writeVitals(
            store,
            listOf(
                eg.rafeeq.app.family.VitalReading(
                    id = "v3", memberId = "c1", type = "bp", at = base,
                    values = mapOf("sys" to 185.0, "dia" to 125.0), pulse = 104.0, ctx = "fasting", note = "بعد المجهود"
                ),
                eg.rafeeq.app.family.VitalReading(
                    id = "v2", memberId = "c1", type = "bp", at = base - 86_400_000L,
                    values = mapOf("sys" to 132.0, "dia" to 84.0), pulse = 88.0, ctx = "fasting"
                ),
                eg.rafeeq.app.family.VitalReading(
                    id = "v1", memberId = "c1", type = "bp", at = base - 172_800_000L,
                    values = mapOf("sys" to 118.0, "dia" to 76.0), pulse = 80.0, ctx = "fasting"
                ),
                eg.rafeeq.app.family.VitalReading(
                    id = "s1", memberId = "c1", type = "sugar", at = base - 3_600_000L,
                    values = mapOf("v" to 95.0), ctx = "fasting"
                ),
                // The same red pressure on the adult member, where the classifier's adult ranges apply.
                eg.rafeeq.app.family.VitalReading(
                    id = "a2", memberId = "self", type = "bp", at = base,
                    values = mapOf("sys" to 185.0, "dia" to 125.0), pulse = 104.0, ctx = "fasting", note = "بعد المجهود"
                ),
                eg.rafeeq.app.family.VitalReading(
                    id = "a1", memberId = "self", type = "bp", at = base - 86_400_000L,
                    values = mapOf("sys" to 128.0, "dia" to 82.0), pulse = 84.0, ctx = "fasting"
                )
            )
        )
        return AppServices(store = store)
    }

    @Test fun vitals320() = vitalsShot("vitals_320", false)
    @Test fun vitals320Dark() = vitalsShot("vitals_320_dark", true)

    /** The picker row on its own: the full vitals tab is taller than the frame, so the field gets its own shot. */
    private fun whenFieldShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            // On the surface the field actually sits on: a card in light, the dark card in dark.
            androidx.compose.material3.Surface(
                color = if (dark) eg.rafeeq.app.ui.theme.RafeeqThemes.all.getValue("classic").night2
                else androidx.compose.ui.graphics.Color.White
            ) {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.padding(12.dp)
                ) {
                    eg.rafeeq.app.family.ui.VitalsWhenField(
                        pickedMs = 1_765_000_000_000L,
                        onChange = {},
                        enabled = true,
                        error = false
                    )
                }
            }
        }
    }

    @Test fun vitalsWhenField320() = whenFieldShot("vitals_when_320", false)
    @Test fun vitalsWhenField320Dark() = whenFieldShot("vitals_when_320_dark", true)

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
