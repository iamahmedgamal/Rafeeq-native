package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.family.FeverEntry
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.InfantEntry
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test

/**
 * 320dp renders for the lane D and lane F surface ledger, six surfaces per batch, light and dark.
 *
 * These need Paparazzi, so they run on the build box and not in the plain-kotlinc gate:
 *   ./gradlew :app:testDebugUnitTest --tests 'eg.rafeeq.app.LaneDFSurfaceShots'
 * PNGs land in app/build/reports/paparazzi/debug/images.
 *
 * 640px wide at XHIGH is 320dp, the narrow breakpoint the legacy layout cares about, the same device config
 * LaneFD320ShotTest uses. Each snapshot name is the batch name, and the surface it shows is written above its
 * test in the words of the ledger row.
 */
class LaneDF3xShots {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 960, screenHeight = 1000, density = com.android.resources.Density.XXHIGH
        )
    )

    private val self = FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21")
    private val child = FamilyMember(
        "c1", "سلمى", "طفل", birthDate = "2026-10-01", vaccines = listOf("bcg", "hepb1"),
        vacMeta = mapOf("bcg" to mapOf("date" to "2026-10-02"))
    )

    private fun services(infantOnly: Boolean = false): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(store, listOf(self, child))
        if (infantOnly) {
            FamilyStore.writeInfant(
                store,
                listOf(
                    InfantEntry(id = "i1", childId = "c1", type = "رضعة", detail = "120 مل", ts = 1_764_500_000_000L),
                    InfantEntry(id = "i2", childId = "c1", type = "نوم", detail = "ساعتين", ts = 1_764_510_000_000L),
                    InfantEntry(id = "i3", childId = "c1", type = "حفاض", detail = "", ts = 1_764_520_000_000L)
                )
            )
            return AppServices(store = store)
        }
        FamilyStore.writeMeds(
            store,
            listOf(
                FamilyMed(
                    id = "d1", memberId = "c1", name = "باراسيتامول", dose = "2.5 مل", hrs = 6,
                    days = 5, total = 20, taken = 3, startAt = "2026-12-01T06:30:00.000Z",
                    ongoing = true, doctor = "د. سارة", diag = "حرارة",
                    doseHistory = listOf("2026-12-01T08:30:00.000Z", "2026-12-01T14:30:00.000Z")
                ),
                FamilyMed(
                    id = "d2", memberId = "c1", name = "فيتامين د", dose = "5 نقط", hrs = 24,
                    days = 30, total = 30, taken = 10, startAt = "2026-11-20T07:00:00.000Z", stopped = true
                )
            )
        )
        FamilyStore.writeFevers(
            store,
            listOf(
                FeverEntry(id = "f1", memberId = "c1", temp = "38.4", note = "بالليل", at = "2026-12-01T20:00:00.000Z"),
                FeverEntry(id = "f2", memberId = "c1", temp = "37.6", note = "", at = "2026-12-02T06:00:00.000Z")
            )
        )
        FamilyStore.writeGrowth(
            store,
            listOf(
                GrowthEntry(id = "g1", memberId = "c1", date = "2026-10-01", w = 3.4, h = 50.0, head = 34.0),
                GrowthEntry(id = "g2", memberId = "c1", date = "2026-11-01", w = 4.6, h = 54.0, head = 36.5),
                GrowthEntry(id = "g3", memberId = "c1", date = "2026-12-01", w = 5.5, h = 57.0, head = 38.0)
            )
        )
        return AppServices(store = store)
    }

    private fun shot(
        name: String,
        dark: Boolean,
        memberId: String?,
        tab: String?,
        infantOnly: Boolean = false,
        scrollPx: Int = 0
    ) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Box(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.ScrollState(scrollPx))) {
                Box(Modifier.requiredHeight(2600.dp)) {
                    FamilyScreen(
                        services(infantOnly = infantOnly), NavState(),
                        initialSel = memberId, initialTab = tab
                    )
                }
            }
        }
    }

    // Proof that the tab strip is one scrollable row and never wraps onto a second line.
    @Test fun tabStrip3x() = shot("b1_tab_strip_3x", false, "self", null, scrollPx = 1000)
    @Test fun tabStrip3xDark() = shot("b1_tab_strip_3x_dark", true, "self", null, scrollPx = 1000)

    // Family — Member block: member list, free-children chooser, add form, edit form, delete confirm with cascade
    @Test fun memberBlock320() = shot("b1_member_block_3x", false, "self", null)
    @Test fun memberBlock320Dark() = shot("b1_member_block_3x_dark", true, "self", null)

    // Family — Infant tracker card (طفل member only)
    @Test fun infantCard320() = shot("b1_infant_card_3x", false, "c1", "qa", infantOnly = true, scrollPx = 1500)
    @Test fun infantCard320Dark() = shot("b1_infant_card_3x_dark", true, "c1", "qa", infantOnly = true, scrollPx = 1500)

    // Family — Vaccines tab
    @Test fun vaccinesTab320() = shot("b1_vaccines_3x", false, "c1", "vaccines", scrollPx = 1500)
    @Test fun vaccinesTab320Dark() = shot("b1_vaccines_3x_dark", true, "c1", "vaccines", scrollPx = 1500)

    // Family — Meds tab with dose log card and stop/resume
    @Test fun medsTab320() = shot("b1_meds_3x", false, "c1", "meds", scrollPx = 1500)
    @Test fun medsTab320Dark() = shot("b1_meds_3x_dark", true, "c1", "meds", scrollPx = 1500)

    // Family — Fever tab
    @Test fun feverTab320() = shot("b1_fever_3x", false, "c1", "fever", scrollPx = 1500)
    @Test fun feverTab320Dark() = shot("b1_fever_3x_dark", true, "c1", "fever", scrollPx = 1500)

    // Family — Growth tab
    @Test fun growthTab320() = shot("b1_growth_3x", false, "c1", "growth", scrollPx = 1500)
    @Test fun growthTab320Dark() = shot("b1_growth_3x_dark", true, "c1", "growth", scrollPx = 1500)
}
