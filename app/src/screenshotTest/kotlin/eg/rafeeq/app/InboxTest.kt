package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.inbox.InboxAgo
import eg.rafeeq.app.inbox.InboxBody
import eg.rafeeq.app.inbox.InboxMsg
import eg.rafeeq.app.inbox.InboxStore
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

class InboxTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1800))
    private val cairo = ZoneId.of("Africa/Cairo")

    @Test fun timeAgoMatchesTheLegacyHelper() {
        val cases = JSONObject(String(javaClass.getResourceAsStream("/inbox_ago_cases.json")!!.readBytes()))
        val now = cases.getLong("now")
        val arr = cases.getJSONArray("out")
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val ago = if (c.isNull("ago")) null else c.getLong("ago")
            val ts = ago?.let { now - it } ?: 0L
            assertEquals("case $i", c.getString("label"), InboxAgo.label(ts, now, cairo))
        }
    }

    @Test fun storeRoundTripAndSeen() {
        val store = MemoryStore()
        assertTrue(InboxStore.load(store).isEmpty())
        val msgs = listOf(
            InboxMsg("a", "عنوان", "نص", 100, from = "rafeeq", targetTab = "worship"),
            InboxMsg("b", "عنوان تاني", "نص تاني", 200, from = "community_mention", postId = "p1"),
        )
        InboxStore.save(store, msgs)
        val back = InboxStore.load(store)
        assertEquals(msgs, back)
        assertTrue(back[0].actionable); assertTrue(back[1].actionable)
        assertEquals(2, InboxStore.unread(back, InboxStore.seen(store)))
        InboxStore.markSeen(store, back)
        assertEquals(0, InboxStore.unread(back, InboxStore.seen(store)))
        // a non-actionable entry has no chevron
        assertFalse(InboxMsg("c", "t", "b", 1).actionable)
    }

    @Test fun emptyState() {
        val now = 1796421600L
        paparazzi.snapshot("inbox_empty") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { InboxBody(emptyList(), now) } } } }
        paparazzi.snapshot("inbox_empty_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { InboxBody(emptyList(), now) } } } }
    }

    @Test fun rows() {
        val now = 1796421600L
        val msgs = listOf(
            InboxMsg("1", "حان الآن وقت صلاة العصر", "حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.", now - 120, from = "rafeeq", targetTab = "worship"),
            InboxMsg("2", "رد جديد على منشورك", "سارة ردت على سؤالك في «اسأل مجرب».", now - 7200, from = "community_mention", postId = "p1", commentId = "c1"),
            InboxMsg("3", "تحديث رفيق", "نسخة جديدة متاحة بالمزايا والإصلاحات.", now - 200000),
        )
        paparazzi.snapshot("inbox_rows") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { InboxBody(msgs, now, zone = cairo) } } } }
        paparazzi.snapshot("inbox_rows_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { InboxBody(msgs, now, zone = cairo) } } } }
    }
}
