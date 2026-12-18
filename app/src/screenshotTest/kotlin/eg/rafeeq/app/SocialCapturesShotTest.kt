package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.android.resources.Density
import eg.rafeeq.app.assistant.AssistantData
import eg.rafeeq.app.assistant.ui.AskRafeeqSheet
import eg.rafeeq.app.assistant.ui.OfflineAi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.worship.ui.WorshipScreen
import eg.rafeeq.app.worship.ui.WorshipCache
import org.junit.Rule
import org.junit.Test

/**
 * Captures for the social lane, not review frames: 393dp at 2x, no debug overlay, and no invented data.
 *
 * The prayer capture carries a real Cairo schedule for 5 Dec 2026, the day it was taken, from the same API the app
 * reads (api.aladhan.com, method 5, Egyptian General Authority of Survey): Fajr 05:04, Sunrise 06:36, Dhuhr 11:46,
 * Asr 14:36, Maghrib 16:55, Isha 18:17, Africa/Cairo. The chat capture is the sheet's own welcome state with an empty
 * history, so nothing in it is made up.
 */
class SocialCapturesShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private val cairoDay = """
        {"dateKey":"2026-12-05","timezone":"Africa/Cairo","dateReadable":"5 ديسمبر 2026",
         "hijri":"25-06-1448",
         "timings":{"Fajr":"05:04","Sunrise":"06:36","Dhuhr":"11:46","Asr":"14:36","Maghrib":"16:55","Isha":"18:17"},
         "gov":"القاهرة","method":{"id":5,"name":"الهيئة المصرية العامة للمساحة"}}
    """.trimIndent()

    private fun store() = MemoryStore(
        mapOf(
            WorshipCache.SNAPSHOT_KEY to cairoDay,
            WorshipCache.CITY_KEY to "Cairo",
            WorshipCache.CITY_MODE_KEY to "manual"
        )
    )

    // The whole worship tab, not the inner PrayersScreen: that function emits its cards into the caller's
    // scroll slot and stacks them on top of each other when it is rendered on its own.
    @Test fun prayer() = paparazzi.snapshot("social_prayer") {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                WorshipScreen(AppServices(store = store()), NavState())
            }
        }
    }

    @Test fun chat() = paparazzi.snapshot("social_chat") {
        RafeeqTheme(theme = "classic") {
            Surface(color = Color(0x73091D20)) {
                Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.BottomCenter) {
                    AskRafeeqSheet(
                        AppServices(), OfflineAi,
                        AssistantData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
                        true, {}, startHistory = false, startChats = emptyList()
                    )
                }
            }
        }
    }
}
