package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.ui.SchoolsStateGallery
import eg.rafeeq.app.schools.ui.SchoolsUi
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * 320dp renders for the schools directory (lane F). Light and dark.
 *
 * The lane D half of this file (the family screen with a child on it) went with the family section
 * (Ahmed, 15 Dec 2026), so only the schools shots are left.
 *
 * These need Paparazzi, so they run on the build box and not in the plain-kotlinc gate:
 *   ./gradlew :app:testDebugUnitTest --tests 'eg.rafeeq.app.LaneFD320ShotTest'
 * PNGs land in app/build/reports/paparazzi/debug/images.
 *
 * 640px wide at XHIGH is 320dp, the narrow breakpoint the legacy layout cares about, the same device
 * config Home320ShotTest uses.
 */
class LaneFD320ShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2200, density = com.android.resources.Density.XHIGH
        )
    )

    private val rows = listOf(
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

    private fun schoolsShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            SchoolsStateGallery(SchoolsUi().loaded(rows, "2026-12-05"), NavState())
        }
    }

    @Test fun schools320() = schoolsShot("schools_320", false)
    @Test fun schools320Dark() = schoolsShot("schools_320_dark", true)
}
