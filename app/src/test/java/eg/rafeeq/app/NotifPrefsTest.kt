package eg.rafeeq.app

import eg.rafeeq.app.profile.NotifPrefsStore
import eg.rafeeq.app.storage.MemoryStore
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replays cases produced by running the legacy utils/notificationPrefs.js in node (app/src/test/resources/notif_cases.json). */
class NotifPrefsTest {
    /** Stable rendering with sorted keys, so key order in the stored JSON string is not compared. */
    private fun canon(o: Any?): String = when (o) {
        is JSONObject -> o.keys().asSequence().sorted().joinToString(",", "{", "}") { "${JSONObject.quote(it)}:${canon(o.get(it))}" }
        is org.json.JSONArray -> (0 until o.length()).joinToString(",", "[", "]") { canon(o.get(it)) }
        else -> JSONObject.wrap(o).toString()
    }

    /** Canonical form of a raw stored string: parsed as JSON when it parses, otherwise compared as text. */
    private fun canonRaw(raw: String?): String = raw?.let { r ->
        try { canon(JSONTokener(r).nextValue()) } catch (e: Exception) { "text:$r" }
    } ?: "null"

    @Test fun matchesLegacyJs() {
        val cases = JSONObject(String(javaClass.getResourceAsStream("/notif_cases.json")!!.readBytes()))
        val n = cases.getJSONArray("cases").length()
        assertTrue("no cases", n > 0)
        for (i in 0 until n) {
            val c = cases.getJSONArray("cases").getJSONObject(i)
            val store = MemoryStore()
            val input = c.getJSONObject("store")
            input.keys().forEach { k -> store.set(k, input.getString(k)) }
            val expected = JSONObject(c.get("prefs").toString())
            val actual = JSONObject(NotifPrefsStore.get(store).toJson().toString())
            assertEquals("case $i prefs ${input}", canon(expected), canon(actual))
            val after = c.getJSONObject("after")
            after.keys().forEach { k ->
                assertEquals("case $i after $k", canonRaw(after.getString(k)), canonRaw(store.get(k)))
            }
            assertEquals("case $i keys after", after.keys().asSequence().toSet(), store.map.keys)
        }
    }
}
