package eg.rafeeq.app

import eg.rafeeq.app.notif.AdviceTemplate
import eg.rafeeq.app.notif.AdviceTemplates
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replays cases produced by running the legacy pickAdviceTemplates in node (app/src/test/resources/advice_cases.json). */
class AdviceTemplatesTest {
    @Test fun matchesLegacyJs() {
        val cases = JSONObject(String(javaClass.getResourceAsStream("/advice_cases.json")!!.readBytes())).getJSONArray("cases")
        assertTrue("no cases", cases.length() > 0)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val arr = c.getJSONArray("templates")
            val list = (0 until arr.length()).map { k -> val o = arr.getJSONObject(k); AdviceTemplate(o.getString("id"), o.getString("cat"), o.getInt("weekday")) }
            val expected = c.getJSONArray("keep").let { k -> (0 until k.length()).map { k.getString(it) } }
            assertEquals("case $i", expected, AdviceTemplates.pick(list, c.getInt("max")).map { it.id })
        }
    }
}
