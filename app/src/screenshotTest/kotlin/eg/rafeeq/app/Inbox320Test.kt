package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.inbox.InboxBody
import eg.rafeeq.app.inbox.InboxMsg
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

/** The inbox card at 320dp, the narrow layout the legacy breakpoints care about. */
class Inbox320Test {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1400, density = com.android.resources.Density.XHIGH))
    private val now = 1796421600L
    private val cairo = ZoneId.of("Africa/Cairo")

    @Test fun row() = paparazzi.snapshot("inbox_320") {
        RafeeqTheme { Surface(Modifier.fillMaxSize()) { Box(Modifier.padding(16.dp)) {
            InboxBody(listOf(InboxMsg("1", "حان الآن وقت صلاة العصر", "حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.", now - 120, from = "rafeeq", targetTab = "worship")), now, zone = cairo)
        } } }
    }

    @Test fun rowDark() = paparazzi.snapshot("inbox_320_dark") {
        RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { Box(Modifier.padding(16.dp)) {
            InboxBody(listOf(InboxMsg("1", "حان الآن وقت صلاة العصر", "حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.", now - 120, from = "rafeeq", targetTab = "worship")), now, zone = cairo)
        } } }
    }

    @Test fun empty() = paparazzi.snapshot("inbox_320_empty") {
        RafeeqTheme { Surface(Modifier.fillMaxSize()) { Box(Modifier.padding(16.dp)) { InboxBody(emptyList(), now) } } }
    }

    @Test fun emptyDark() = paparazzi.snapshot("inbox_320_empty_dark") {
        RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { Box(Modifier.padding(16.dp)) { InboxBody(emptyList(), now) } } }
    }
}
