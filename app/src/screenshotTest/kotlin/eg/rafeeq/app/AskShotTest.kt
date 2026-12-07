package eg.rafeeq.app
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.assistant.*
import eg.rafeeq.app.assistant.ui.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class AskShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private val data = AssistantData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    private fun both(name: String, c: @Composable () -> Unit) {
        val wrap: @Composable (@Composable () -> Unit) -> Unit = { inner -> androidx.compose.material3.Surface(color = androidx.compose.ui.graphics.Color(0x73091D20)) { Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.BottomCenter) { inner() } } }
        paparazzi.snapshot("ask_$name") { RafeeqTheme { wrap(c) } }
        paparazzi.snapshot("ask_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { wrap(c) } }
    }
    private fun sheet(history: Boolean = false, msgs: List<ChatMsg>? = null, chats: List<SavedChat>? = null, busy: Boolean = false): @Composable () -> Unit = {
        AskRafeeqSheet(AppServices(), OfflineAi, data, true, {}, startHistory = history, startMessages = msgs, startChats = chats ?: emptyList(), startBusy = busy)
    }
    @Test fun welcome() = both("welcome", sheet())
    @Test fun convo() = both("convo", sheet(msgs = listOf(AssistantChat.welcome(true), ChatMsg("user", "أقرب مترو لرمسيس"),
        ChatMsg("assistant", "محطة «الشهداء» بتخدم ميدان رمسيس. راجع تفاصيل المسار والتعريفة في قسم المواصلات.", "local", "الإجابات الذكية مش مفعّلة لسه. الإرشاد ده من دليل رفيق المحفوظ."),
        ChatMsg("user", "اشرحلي طريقة استخراج بطاقة"), ChatMsg("assistant", "رد ذكي تجريبي لأغراض العرض فقط.", "ai"),
        ChatMsg("user", "تاني"), ChatMsg("assistant", "مقدرتش أوصل للسيرفر. اتأكد من النت.", error = true, retryText = "تاني"))))
    @Test fun historyEmpty() = both("history_empty", sheet(history = true))
    @Test fun historyList() = both("history_list", sheet(history = true, chats = listOf(SavedChat("a", "أقرب مترو لرمسيس", 1796378400000, listOf(ChatMsg("user", "q"), ChatMsg("assistant", "r"))), SavedChat("b", "", 1796335200000, listOf(ChatMsg("user", "q"))))))
    @Test fun busy() = both("busy", sheet(msgs = listOf(AssistantChat.welcome(true), ChatMsg("user", "سؤال")), busy = true))
}
