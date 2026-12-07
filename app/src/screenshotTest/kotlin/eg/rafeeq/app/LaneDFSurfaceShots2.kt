package eg.rafeeq.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.family.LabEntry
import eg.rafeeq.app.family.MedicalCard
import eg.rafeeq.app.family.VitalReading
import eg.rafeeq.app.family.ui.EmergencyTab
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.family.ui.FamilyUi
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.qr.QrCode
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.ui.SchoolsStateGallery
import eg.rafeeq.app.schools.ui.SchoolsUi
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * 320dp renders, batch 2 of the lane D and lane F ledger: labs, vitals, the emergency card with its code on
 * screen, first aid, parenting Q&A and the schools directory. Light and dark for each.
 *
 * Same device config and the same build-box command as batch 1:
 *   ./gradlew :app:testDebugUnitTest --tests 'eg.rafeeq.app.LaneDFSurfaceShots2'
 */
class LaneDFSurfaceShots2 {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2400, density = com.android.resources.Density.XHIGH
        )
    )

    private val self = FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21")
    private val child = FamilyMember(
        "c1", "سلمى", "طفل", birthDate = "2026-10-01", vaccines = listOf("bcg", "hepb1"),
        vacMeta = mapOf("bcg" to mapOf("date" to "2026-10-02"))
    )
    private val card = mapOf(
        "bloodType" to "O+", "allergies" to "حساسية من البنسلين", "conditions" to "",
        "medicines" to "باراسيتامول عند اللزوم", "contactName" to "أحمد", "contactPhone" to "01027345020"
    )

    private fun services(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(store, listOf(self, child.copy(medicalCard = card)))
        FamilyStore.writeLabs(
            store,
            listOf(
                LabEntry(
                    id = "l1", memberId = "c1", name = "سكر صائم", value = "92", min = "70", max = "100",
                    date = "2026-11-20", center = "معمل النيل", note = "", photo = "x.jpg"
                ),
                LabEntry(
                    id = "l2", memberId = "c1", name = "هيموجلوبين", value = "11.2", min = "11", max = "14",
                    date = "2026-11-20", center = "معمل النيل", note = "متابعة", photo = ""
                )
            )
        )
        FamilyStore.writeVitals(
            store,
            listOf(
                VitalReading(
                    id = "v1", memberId = "c1", type = "bp", at = 1_764_400_000_000L,
                    values = mapOf("sys" to 118.0, "dia" to 76.0), pulse = 88.0
                ),
                VitalReading(
                    id = "v2", memberId = "c1", type = "temp", at = 1_764_460_000_000L,
                    values = mapOf("v" to 37.2)
                ),
                VitalReading(
                    id = "v3", memberId = "c1", type = "spo2", at = 1_764_520_000_000L,
                    values = mapOf("v" to 98.0)
                )
            )
        )
        return AppServices(store = store)
    }

    private fun familyShot(name: String, dark: Boolean, tab: String) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            WithActivityResults { FamilyScreen(services(), NavState(), initialSel = "c1", initialTab = tab) }
        }
    }

    // Family — Labs tab
    @Test fun labsTab320() = familyShot("b2_labs_320", false, "labs")
    @Test fun labsTab320Dark() = familyShot("b2_labs_320_dark", true, "labs")

    // Family — Vitals tab
    @Test fun vitalsTab320() = familyShot("b2_vitals_320", false, "vitals")
    @Test fun vitalsTab320Dark() = familyShot("b2_vitals_320_dark", true, "vitals")

    // Family — Emergency QR (medical card with code)
    @Test fun emergencyQr320() = emergencyShot("b2_emergency_qr_320", false)
    @Test fun emergencyQr320Dark() = emergencyShot("b2_emergency_qr_320_dark", true)

    private fun emergencyShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            val p = LocalRafeeq.current
            val isDark = LocalIsDark.current
            val ui = FamilyUi.fromStored(listOf(self, child.copy(medicalCard = card)), "c1", "emergency")
            val qr = MedicalCard.buildQr(child.name, card, 1, System.currentTimeMillis())
            Column(Modifier.fillMaxSize().background(p.paper).padding(12.dp)) {
                EmergencyTab(
                    ui = ui,
                    ink = if (isDark) p.paper else p.ink,
                    onSave = {},
                    qr = { text -> QrCode(text) },
                    initialQr = qr
                )
            }
        }
    }

    // Family — First aid tab
    @Test fun firstAidTab320() = familyShot("b2_firstaid_320", false, "firstaid")
    @Test fun firstAidTab320Dark() = familyShot("b2_firstaid_320_dark", true, "firstaid")

    // Family — Parenting Q&A tab
    @Test fun qaTab320() = familyShot("b2_qa_320", false, "qa")
    @Test fun qaTab320Dark() = familyShot("b2_qa_320_dark", true, "qa")

    // Schools — Directory screen: search, filters, paging, school card, fees, sources, nearest block, states
    @Test fun schoolsDirectory320() = schoolsShot("b2_schools_320", false)
    @Test fun schoolsDirectory320Dark() = schoolsShot("b2_schools_320_dark", true)

    private fun schoolsShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            SchoolsStateGallery(SchoolsUi().loaded(schoolRows(), "2026-12-05"), NavState())
        }
    }

    private fun schoolRows() = listOf(
        SchoolsLogic.School(
            id = "s1", name = "مدرسة النيل الدولية", type = "إنترناشونال",
            area = "القاهرة · مدينة نصر", gov = "القاهرة", stages = listOf("الابتدائي", "الإعدادي")
        ),
        SchoolsLogic.School(
            id = "s2", name = "مدرسة المستقبل للغات", type = "لغات / خاص",
            area = "الجيزة · 6 أكتوبر", gov = "الجيزة", stages = listOf("الحضانة", "الابتدائي")
        ),
        SchoolsLogic.School(
            id = "s3", name = "مدرسة التكنولوجيا التطبيقية", type = "التكنولوجيا التطبيقية",
            area = "الإسكندرية · سموحة", gov = "الإسكندرية", stages = listOf("الثانوي")
        )
    )
}
