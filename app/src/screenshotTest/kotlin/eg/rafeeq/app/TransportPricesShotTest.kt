package eg.rafeeq.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.app.transit.TransportPriceSource
import eg.rafeeq.app.transit.TransportPrices
import eg.rafeeq.app.transit.ui.TransportPricesPanel
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * The dated price panel on the trains and intercity tabs, shot from the snapshot the app ships: the source below
 * reads the same gzipped assets out of the project tree, so no row in these renders is invented.
 *
 * The pickers need a tap, so the picked states come through the panel's render entry points
 * (initiallyOpen/initialFrom/initialTo), the same kind of entry point the community card uses for its add form.
 */
class TransportPricesShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = com.android.resources.Density.XXHIGH))

    private class AssetSource : TransportPriceSource {
        private fun text(path: String): String {
            val f = listOf("src/main/assets/", "app/src/main/assets/").map { File(it + path) }.firstOrNull { it.exists() }
                ?: error("missing bundled asset $path")
            return GZIPInputStream(f.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }

        override fun index() = TransportPrices.index(MiniJson.parse(text(TransportPrices.INDEX_ASSET)))!!

        override fun rows(mode: String, file: String): List<JMap> =
            (MiniJson.parse(text(TransportPrices.chunkAsset(mode, file))) as List<*>).filterIsInstance<JMap>()
    }

    private fun shot(dark: Boolean, content: @Composable () -> Unit) {
        paparazzi.snapshot {
            if (dark) RafeeqTheme(theme = "classic", forceDark = true) { content() } else RafeeqTheme { content() }
        }
    }

    private fun panel(kind: String, open: Boolean, from: String = "", to: String = "", dark: Boolean) = shot(dark) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            TransportPricesPanel(kind, AssetSource(), initiallyOpen = open, initialFrom = from, initialTo = to)
        }
    }

    // 1. Collapsed: the summary line carries the snapshot day, so the date is visible without opening anything.
    @Test fun transportPricesTrainClosedLight() { panel("train", false, dark = false) }
    @Test fun transportPricesTrainClosedDark() { panel("train", false, dark = true) }

    // 2. Open with nothing picked: sources, the dated sample note and the two pickers.
    @Test fun transportPricesTrainOpenLight() { panel("train", true, dark = false) }
    @Test fun transportPricesTrainOpenDark() { panel("train", true, dark = true) }

    // 3. A train origin and destination picked: the rows, each with its own price label and dates.
    @Test fun transportPricesTrainRowsLight() { panel("train", true, from = "ابوتشت", to = "القاهره", dark = false) }
    @Test fun transportPricesTrainRowsDark() { panel("train", true, from = "ابوتشت", to = "القاهره", dark = true) }

    // 4. The same panel on the intercity tab, with the bus rows and the English station line.
    @Test fun transportPricesBusRowsLight() { panel("bus", true, from = "اسنا", to = "القاهرة", dark = false) }
    @Test fun transportPricesBusRowsDark() { panel("bus", true, from = "اسنا", to = "القاهرة", dark = true) }
}
