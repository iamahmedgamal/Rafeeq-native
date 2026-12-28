package eg.rafeeq.app
import eg.rafeeq.app.assistant.*
import eg.rafeeq.app.storage.MemoryStore
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class AssistantChatTest {
    /** historyForServer expected values: legacy function text extracted from AiAssistant.jsx and run in node. */
    @Test fun historyMatchesJs() {
        val a = JSONArray(javaClass.getResource("/history_cases.json")!!.readText())
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i); val ins = c.getJSONArray("in"); val out = c.getJSONArray("out")
            val msgs = (0 until ins.length()).map { ins.getJSONObject(it).let { m -> ChatMsg(m.getString("role"), m.getString("text"), m.optString("mode").ifEmpty { null }, null, m.optBoolean("error"), null, m.optBoolean("welcome")) } }
            val exp = (0 until out.length()).map { out.getJSONObject(it).let { m -> m.getString("role") to m.getString("text") } }
            assertEquals("case $i", exp, AssistantChat.historyForServer(msgs))
        }
    }

    // The next tests encode AiAssistant.jsx ask()/persist() as read from the source (hand-derived, not run in node: the logic lives inside the React component).
    private val base = listOf(AssistantChat.welcome(true), ChatMsg("user", "سؤال"))
    @Test fun replyBranches() {
        assertEquals("المساعد غير متاح حاليًا.", AssistantChat.nextFromReply(base, AiReply(reason = "section_disabled", answer = "x"), "L").last().text)
        val ai = AssistantChat.nextFromReply(base, AiReply(answer = "رد"), "L").last(); assertEquals("ai", ai.mode); assertEquals("رد", ai.text)
        val lim = AssistantChat.nextFromReply(base, AiReply(reason = "daily_limit"), "L").last()
        assertEquals("local", lim.mode); assertEquals("L", lim.text); assertEquals("وصلت للحد اليومي للأسئلة. الإرشاد ده من دليل رفيق المحفوظ.", lim.note)
        assertEquals("الرد الآلي مش مفعّل لسه. الإرشاد ده من دليل رفيق المحفوظ.", AssistantChat.nextFromReply(base, AiReply(reason = "no_key"), "L").last().note)
        assertEquals("boom الإرشاد ده من دليل رفيق المحفوظ.", AssistantChat.nextFromReply(base, AiReply(error = "boom"), "L").last().note)
        assertEquals("الرد الآلي مش متاح دلوقتي. الإرشاد ده من دليل رفيق المحفوظ.", AssistantChat.nextFromReply(base, AiReply(), "L").last().note)
    }
    @Test fun failures() {
        val t = AssistantChat.nextFromFailure(base, "q", true).last(); assertTrue(t.error); assertEquals("q", t.retryText); assertEquals("الرد اتأخر أكتر من اللازم.", t.text)
        assertEquals("مقدرتش أوصل للسيرفر. اتأكد من النت.", AssistantChat.nextFromFailure(base, "q", false).last().text)
    }
    @Test fun persistRules() {
        assertTrue(AssistantChat.persist(emptyList(), "a", listOf(AssistantChat.welcome(true)), 1).isEmpty())
        val long = "س".repeat(100)
        val one = AssistantChat.persist(emptyList(), "a", listOf(AssistantChat.welcome(true), ChatMsg("user", long), ChatMsg("assistant", "r", "ai")), 5)
        assertEquals(60, one[0].title.length); assertEquals(2, one[0].messages.size); assertEquals(5L, one[0].updatedAt)
        var list = emptyList<SavedChat>()
        for (i in 0 until 20) list = AssistantChat.persist(list, "c$i", listOf(ChatMsg("user", "q$i")), i.toLong())
        assertEquals(15, list.size); assertEquals("c19", list[0].id)
        list = AssistantChat.persist(list, "c10", listOf(ChatMsg("user", "again")), 99); assertEquals("c10", list[0].id); assertEquals(15, list.size)
        assertEquals(40, AssistantChat.persist(emptyList(), "z", (1..60).map { ChatMsg("user", "m$it") }, 1)[0].messages.size)
    }
    @Test fun staleReplyCannotReplaceAnotherConversationOrRepopulateDeletedHistory() {
        val existing = listOf(SavedChat("other", "B", 4L, listOf(ChatMsg("user", "B"))))
        val reply = listOf(ChatMsg("user", "A"), ChatMsg("assistant", "answer", "ai"))
        assertNull(AssistantChat.persistReply(existing, "first", "other", reply, 5L))
        assertNull(AssistantChat.persistReply(emptyList(), "first", "fresh", reply, 5L))
        val saved = AssistantChat.persistReply(existing, "first", "first", reply, 5L)!!
        assertEquals(existing.single(), saved.last())
        assertEquals(reply, saved.first().messages)
    }

    @Test fun localClearRequiresAnActualEmptyWrite() {
        val original = MemoryStore(mapOf(AssistantChat.STORE_KEY to "[{}]"))
        val blocked = object : eg.rafeeq.app.storage.KeyValueStore by original {
            override fun set(key: String, value: String) {}
        }
        assertFalse(AssistantChat.clearLocal(blocked))
        assertTrue(AssistantChat.clearLocal(original))
        assertEquals("[]", original.get(AssistantChat.STORE_KEY))
    }

    @Test fun ordinarySaveRequiresReadbackAndCanRetryWithoutAskingAgain() {
        val actual = MemoryStore()
        val chats = listOf(SavedChat("one", "A", 1L, listOf(ChatMsg("user", "hello"))))
        val blocked = object : eg.rafeeq.app.storage.KeyValueStore by actual {
            override fun set(key: String, value: String) {}
        }
        val throwing = object : eg.rafeeq.app.storage.KeyValueStore by actual {
            override fun set(key: String, value: String) { error("full") }
        }
        assertFalse(AssistantChat.save(blocked, chats))
        assertFalse(AssistantChat.save(throwing, chats))
        assertTrue(AssistantChat.save(actual, chats))
        assertEquals(chats, AssistantChat.load(actual))
    }

    @Test fun storeRoundTripAndGarbage() {
        val s = MemoryStore()
        val chats = listOf(SavedChat("a", "عنوان", 7, listOf(ChatMsg("user", "q"), ChatMsg("assistant", "e", error = true, retryText = "q"), ChatMsg("assistant", "r", "local", "n"))))
        AssistantChat.save(s, chats); assertEquals(chats, AssistantChat.load(s))
        s.set(AssistantChat.STORE_KEY, "garbage"); assertTrue(AssistantChat.load(s).isEmpty())
        s.set(AssistantChat.STORE_KEY, "{}"); assertTrue(AssistantChat.load(s).isEmpty())
    }
}
