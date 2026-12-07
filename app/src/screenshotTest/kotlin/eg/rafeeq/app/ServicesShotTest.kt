package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.services.ui.ServicesScreen
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * ورقك: the services directory as it opens, built from the catalog in app/src/main/assets/data/services.json.
 *
 * Paparazzi serves this module's own assets - the transit intercity snapshot proves it, because it draws rows that
 * exist only in a JSON asset and in nothing else - so the directory loads here the way it loads on a phone rather
 * than falling through to «بيانات الخدمات مش متاحة».
 *
 * A snapshot test only: nothing in the app is touched, and the file lives in the screenshotTest source set, which
 * ships in no build.
 */
class ServicesShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))

    @Test fun directory() {
        paparazzi.snapshot("services_directory") {
            RafeeqTheme { ServicesScreen(AppServices(), NavState(), null) }
        }
    }

    @Test fun directoryDark() {
        paparazzi.snapshot("services_directory_dark") {
            RafeeqTheme(theme = "classic", forceDark = true) { ServicesScreen(AppServices(), NavState(), null) }
        }
    }
}
