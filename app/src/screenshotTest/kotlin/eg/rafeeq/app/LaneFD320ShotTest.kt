package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.ui.SchoolsStateGallery
import eg.rafeeq.app.schools.ui.SchoolsUi
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * 320dp renders for the two lanes this branch owns: the schools directory (lane F) and the family screen
 * with a child on it, which is where the infant card sits (lane D). Light and dark for each.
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

    private fun familyServices(): AppServices {
        val store = MemoryStore()
        FamilyStore.writeMembers(
            store,
            listOf(
                FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
                FamilyMember("c1", "طفل", "طفل", birthDate = "2026-10-01")
            )
        )
        return AppServices(store = store)
    }

    private fun familyShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            FamilyScreen(familyServices(), NavState())
        }
    }

    @Test fun schools320() = schoolsShot("schools_320", false)
    @Test fun schools320Dark() = schoolsShot("schools_320_dark", true)
    @Test fun family320() = familyShot("family_320", false)
    @Test fun family320Dark() = familyShot("family_320_dark", true)
}
