package eg.rafeeq.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.inbox.InboxBody
import eg.rafeeq.app.inbox.InboxMsg
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The inbox behind the bell, at 3x: four entries of the kinds legacy can produce (a community reply, a prayer
 * reminder pointing at a tab, an entry with a post, and an older one that falls back to a date), and the empty
 * state. Sample rows live in this test only.
 */
class InboxReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        // 393dp, the real phone width. Paparazzi downsizes any frame over 1000 px in either direction, and 393dp at
        // 3x is 1179 px, so a 3x frame here would arrive shrunk. At 2x it is 786 px and arrives at its own size.
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private val now = 1_764_600_000L

    private val msgs = listOf(
        InboxMsg("m1", "رد جديد على منشورك", "كتب أحمد: جزاك الله خيراً على النصيحة", now - 40, from = "community", postId = "p1"),
        InboxMsg("m2", "تذكير الصلاة", "حان الآن وقت صلاة العصر", now - 900, targetTab = "worship"),
        InboxMsg("m3", "منشورك وصل 50 تفاعل", "شكراً لمشاركتك في المجتمع", now - 7_200, from = "community", postId = "p2"),
        InboxMsg("m4", "تحديث رفيق", "تحسينات في مواقيت الصلاة والأذكار", now - 260_000)
    )

    private fun shot(name: String, dark: Boolean, c: @Composable () -> Unit) {
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) { Surface(Modifier.fillMaxSize()) { c() } }
        }
    }

    @Test fun list() = shot("inbox_list", false) { InboxBody(msgs, now, onOpenMsg = {}) }
    @Test fun listDark() = shot("inbox_list_dark", true) { InboxBody(msgs, now, onOpenMsg = {}) }
    @Test fun empty() = shot("inbox_empty", false) { InboxBody(emptyList(), now, onOpenMsg = {}) }
}
