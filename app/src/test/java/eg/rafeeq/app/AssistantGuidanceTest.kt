package eg.rafeeq.app
import eg.rafeeq.app.assistant.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Expected answers are from legacy assistantGuidance.js run in node on the real data (test/resources/assistant_cases.json). */
class AssistantGuidanceTest {
    private val o = JSONObject(javaClass.getResource("/assistant_cases.json")!!.readText())
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private val data: AssistantData get() {
        val d = o.getJSONObject("data")
        val em = d.getJSONArray("emergency")
        val sv = d.getJSONArray("services")
        return AssistantData(
            (0 until em.length()).map { em.getJSONArray(it).let { r -> r.getString(0) to r.getString(1) } },
            (0 until sv.length()).map { sv.getJSONObject(it).let { r ->
                ServiceBrief(r.getString("id"), r.getString("name"), if (r.isNull("checkedAt")) null else r.getString("checkedAt"), strs(r.getJSONArray("unresolved")), if (r.isNull("link")) null else r.getString("link")) } },
            strs(d.getJSONArray("metro")), strs(d.getJSONArray("bus")), strs(d.getJSONArray("schools")))
    }
    @Test fun answersAndMaskMatchJs() {
        val cases = o.getJSONArray("cases"); val d = data
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val q = c.getString("q")
            assertEquals("answer: $q", c.getString("a"), AssistantGuidance.localSmartAnswer(q, d, true))
            assertEquals("mask: $q", c.getString("m"), AssistantGuidance.maskPrivateQuestion(q))
        }
    }
}
