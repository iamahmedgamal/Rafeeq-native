package eg.rafeeq.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.qr.QrCode
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.ui.SchoolsStateGallery
import eg.rafeeq.app.schools.ui.SchoolsUi
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * 320dp renders, the schools directory from the lane D and lane F ledger. Light and dark.
 *
 * The lane D half of this file (labs, vitals, the emergency card, first aid and the parenting Q&A tab)
 * went with the family section (Ahmed, 15 Dec 2026), so only the schools shots are left.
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
