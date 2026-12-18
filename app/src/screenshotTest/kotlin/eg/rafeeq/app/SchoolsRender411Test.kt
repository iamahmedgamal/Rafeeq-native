package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.schools.ui.SchoolsStateGallery
import eg.rafeeq.app.schools.ui.SchoolsStates
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The spec's gate 3 for Schools: every one of the nineteen states from SchoolsStates.of, at
 * 411dp, light and dark, right to left (the app forces Arabic). Sample data only, from the lane's
 * own state constructors - nothing here is hand-drawn or mocked in place of a state.
 */
class SchoolsRender411Test {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 822, screenHeight = 1900, density = Density.XHIGH)
    )

    private fun shot(index: Int, dark: Boolean) {
        val (ui, section) = SchoolsStates.of(index)
        val name = "sch411_" + index.toString().padStart(2, '0') + if (dark) "_dark" else ""
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                Surface(Modifier.fillMaxSize()) { SchoolsStateGallery(ui, NavState(), section) }
            }
        }
    }

    @Test fun state01() {
        shot(1, dark = false)
        shot(1, dark = true)
    }

    @Test fun state02() {
        shot(2, dark = false)
        shot(2, dark = true)
    }

    @Test fun state03() {
        shot(3, dark = false)
        shot(3, dark = true)
    }

    @Test fun state04() {
        shot(4, dark = false)
        shot(4, dark = true)
    }

    @Test fun state05() {
        shot(5, dark = false)
        shot(5, dark = true)
    }

    @Test fun state06() {
        shot(6, dark = false)
        shot(6, dark = true)
    }

    @Test fun state07() {
        shot(7, dark = false)
        shot(7, dark = true)
    }

    @Test fun state08() {
        shot(8, dark = false)
        shot(8, dark = true)
    }

    @Test fun state09() {
        shot(9, dark = false)
        shot(9, dark = true)
    }

    @Test fun state10() {
        shot(10, dark = false)
        shot(10, dark = true)
    }

    @Test fun state11() {
        shot(11, dark = false)
        shot(11, dark = true)
    }

    @Test fun state12() {
        shot(12, dark = false)
        shot(12, dark = true)
    }

    @Test fun state13() {
        shot(13, dark = false)
        shot(13, dark = true)
    }

    @Test fun state14() {
        shot(14, dark = false)
        shot(14, dark = true)
    }

    @Test fun state15() {
        shot(15, dark = false)
        shot(15, dark = true)
    }

    @Test fun state16() {
        shot(16, dark = false)
        shot(16, dark = true)
    }

    @Test fun state17() {
        shot(17, dark = false)
        shot(17, dark = true)
    }

    @Test fun state18() {
        shot(18, dark = false)
        shot(18, dark = true)
    }

    @Test fun state19() {
        shot(19, dark = false)
        shot(19, dark = true)
    }
}
