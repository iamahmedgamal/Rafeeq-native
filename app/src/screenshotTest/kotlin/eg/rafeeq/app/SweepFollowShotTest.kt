package eg.rafeeq.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.assistant.AssistantChat
import eg.rafeeq.app.assistant.AssistantData
import eg.rafeeq.app.assistant.ChatMsg
import eg.rafeeq.app.assistant.ui.AskRafeeqSheet
import eg.rafeeq.app.assistant.ui.OfflineAi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.pro.ui.SubscriptionCard
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.ui.ListenCopy
import eg.rafeeq.app.worship.ui.ListenScreen
import org.junit.Rule
import org.junit.Test

/**
 * Frames for the two things a colour change cannot be verified without: a failure that only exists at runtime, and
 * the Pro comparison table at the narrowest width the app runs at.
 *
 * The listening screen's radio error is a `startRadioError` the real screen accepts, so the message is drawn by the
 * product code and not by a fixture that invents the state. Ask Rafeeq's error bubble already has its frame in
 * AskShotTest (`ask_convo`), which carries a failed message with its «حاول تاني» retry.
 */
class SweepFollowShotTest {
    @get:Rule val paparazzi = Paparazzi(
        // 393dp at 1x: the whole listening screen fits under 1000px, so Paparazzi does not downscale the frame and
        // the error line is legible at its real size.
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 393, screenHeight = 1000, density = Density.MEDIUM)
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }

    /**
     * The ask sheet with a failed message at the top of the list, so its «حاول تاني» retry is in frame: it wore the
     * action green. AskShotTest's `ask_convo` carries the same message but the list is longer than the frame, so the
     * failure sits below the fold and shows nothing.
     */
    @Test fun askFailure() {
        val msgs = listOf(
            AssistantChat.welcome(true),
            ChatMsg("user", "أقرب مترو لرمسيس"),
            ChatMsg("assistant", "مقدرتش أوصل للسيرفر. اتأكد من النت.", error = true, retryText = "تاني"),
        )
        both("ask_fail") {
            AskRafeeqSheet(AppServices(), OfflineAi, AssistantData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()), true, {}, startMessages = msgs)
        }
    }

    /** The radio refusing to play, in the colour a failure wears: it was the action green. */
    @Test fun radioFailure320() = both("radio_fail_320") {
        ListenScreen(AppServices(store = MemoryStore()), startRadioError = ListenCopy.RADIO_TIMEOUT)
    }
}

/** The Pro comparison table at 320dp: the width where a shortened value still has to fit on one line. */
class ProTable320ShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 320, screenHeight = 1000, density = Density.MEDIUM)
    )

    private fun shot(name: String, dark: Boolean = false) = paparazzi.snapshot(name) {
        val content: @Composable () -> Unit = {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SubscriptionCard(status = null, loading = false, viaFamily = false, startExpanded = true, onOpenPlayStore = {})
                }
            }
        }
        if (dark) RafeeqTheme(theme = "classic", forceDark = true) { content() } else RafeeqTheme { content() }
    }

    @Test fun proTable320() = shot("pro_table_320")
    @Test fun proTable320Dark() = shot("pro_table_320_dark", dark = true)
}
