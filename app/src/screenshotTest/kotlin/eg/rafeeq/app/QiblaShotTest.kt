package eg.rafeeq.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.qibla.HeadingSource
import eg.rafeeq.app.worship.qibla.Qibla
import eg.rafeeq.app.worship.qibla.QiblaScreen
import org.junit.Rule
import org.junit.Test

/**
 * «اتجاه القبلة» — the screen had no shot at all, so nobody could see it without a phone. Three honest states, and
 * the one that matters most is the third: no location must print «مش عارفين موقعك» and never a bearing.
 *
 * The heading is fixed here, so the needle is drawn at a known angle: the sensor is the only thing the device adds,
 * and the bearing itself is computed by [Qibla] from the coordinates below (Cairo).
 */
class QiblaShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1400)
    )

    /** Cairo, the user's own city; the bearing comes from the app's own maths, not from a number written here. */
    private val cairoLat = 30.0444
    private val cairoLng = 31.2357

    private class FixedHeading(private val deg: Float?) : HeadingSource {
        @Composable
        override fun headingDeg(): State<Float?> = remember { mutableStateOf(deg) }
    }

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { c() } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { c() } }
    }

    @Test
    fun aligned() = both("qibla_aligned") {
        // The phone is turned so that the qibla is dead ahead: needle at zero, aligned state.
        val bearing = Qibla.bearingDeg(cairoLat, cairoLng)
        QiblaScreen(cairoLat, cairoLng, "القاهرة", FixedHeading(bearing.toFloat()))
    }

    @Test
    fun turnedAway() = both("qibla_turned") {
        val bearing = Qibla.bearingDeg(cairoLat, cairoLng)
        QiblaScreen(cairoLat, cairoLng, "القاهرة", FixedHeading((bearing + 90).toFloat()))
    }

    @Test
    fun noLocation() = both("qibla_no_location") {
        // No coordinates: the screen must say it does not know, and invent nothing.
        QiblaScreen(null, null, null, FixedHeading(null))
    }
}
