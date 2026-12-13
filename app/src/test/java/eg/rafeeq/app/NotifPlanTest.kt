package eg.rafeeq.app

import eg.rafeeq.app.notif.AdviceTemplate
import eg.rafeeq.app.notif.NotifPlan
import eg.rafeeq.app.profile.QuietHours
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Replays cases produced by running the legacy isWithinQuietHours and advice plan in node (notif_plan_cases.json). */
class NotifPlanTest {
    private val cases = JSONObject(String(javaClass.getResourceAsStream("/notif_plan_cases.json")!!.readBytes()))

    @Test fun quietHours() {
        val arr = cases.getJSONArray("quiet")
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val q = c.getJSONObject("qh")
            val qh = QuietHours(if (q.has("enabled")) q.getBoolean("enabled") else null, q.getString("from"), q.getString("to"))
            assertEquals("quiet case $i", c.getBoolean("inside"), NotifPlan.quietContains(c.getInt("h"), c.getInt("m"), qh))
        }
    }

    @Test fun advicePlan() {
        val arr = cases.getJSONArray("plans")
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val tl = c.getJSONArray("list")
            val list = (0 until tl.length()).map { k ->
                val o = tl.getJSONObject(k)
                AdviceTemplate(o.getString("id"), o.getString("cat"), o.getInt("weekday"), o.getInt("hour"), o.getInt("minute"), o.getBoolean("enabled"))
            }
            val p = c.getJSONObject("prefs")
            val smart = listOf("smartAdhkar", "smartFasting", "smartServices", "smartFamily", "smartGeneral").associateWith { p.getString(it) }
            val q = p.getJSONObject("quietHours")
            val quiet = QuietHours(q.getBoolean("enabled"), q.getString("from"), q.getString("to"))
            val expected = c.getJSONArray("out").let { a -> (0 until a.length()).map { val o = a.getJSONObject(it); "${o.getInt("id")}:${o.getString("template")}:${o.getBoolean("silent")}" } }
            val actual = NotifPlan.advicePlan(list, smart, c.getBoolean("policyEnabled"), c.getInt("max"), quiet).map { "${it.id}:${it.template}:${it.silent}" }
            assertEquals("plan case $i", expected, actual)
        }
    }
}
