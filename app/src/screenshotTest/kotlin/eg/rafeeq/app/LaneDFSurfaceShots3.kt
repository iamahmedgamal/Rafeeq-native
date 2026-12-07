package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.FileExportIo
import eg.rafeeq.app.core.Flags
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * 320dp renders, batch 3: the three export surfaces on the family screen. They only exist when the build can
 * write a file, so the snapshots run with a fake export seam that reports itself available - the same shape
 * AndroidFileExportIo has on a device, minus the file.
 *
 *   ./gradlew :app:testDebugUnitTest --tests 'eg.rafeeq.app.LaneDFSurfaceShots3'
 */
class LaneDFSurfaceShots3 {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2400, density = com.android.resources.Density.XHIGH
        )
    )

    /** A seam that says yes without touching the disk, so the controls render. */
    private object FakeExportIo : FileExportIo {
        override fun available(): Boolean = true
        override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray): Boolean = true
    }

    private val self = FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21")
    private val child = FamilyMember("c1", "سلمى", "طفل", birthDate = "2026-10-01", vaccines = listOf("bcg"))

    private fun services(pro: Boolean): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(store, listOf(self, child))
        FamilyStore.writeMeds(
            store,
            listOf(
                FamilyMed(
                    id = "d1", memberId = "c1", name = "باراسيتامول", dose = "2.5 مل", hrs = 6,
                    days = 5, total = 20, taken = 3, startAt = "2026-12-01T06:30:00.000Z",
                    ongoing = true, doctor = "د. سارة", diag = "حرارة"
                )
            )
        )
        // The Pro answer now comes from the account, not the build flag: hand the screen the state it is meant to show.
        return AppServices(
            store = store,
            flags = Flags(pro = pro),
            exportIo = FakeExportIo,
            entitlements = eg.rafeeq.app.core.FixedEntitlements(pro),
        )
    }

    private fun shot(name: String, dark: Boolean, tab: String, pro: Boolean = false) =
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                FamilyScreen(services(pro), NavState(), initialSel = "c1", initialTab = tab)
            }
        }

    // Family — Medications Excel export (one member's medications, in the member's own actions)
    @Test fun medsExport320() = shot("b3_meds_export_320", false, "meds")
    @Test fun medsExport320Dark() = shot("b3_meds_export_320_dark", true, "meds")

    // Family — Family health Excel export (the whole family, its own section at the end of the screen)
    @Test fun familyExport320() = shot("b3_family_export_320", false, "qa")
    @Test fun familyExport320Dark() = shot("b3_family_export_320_dark", true, "qa")

    // Family — Pro report (the Pro-only PDF report button, same section)
    @Test fun proReport320() = shot("b3_pro_report_320", false, "qa", pro = true)
    @Test fun proReport320Dark() = shot("b3_pro_report_320_dark", true, "qa", pro = true)
}
