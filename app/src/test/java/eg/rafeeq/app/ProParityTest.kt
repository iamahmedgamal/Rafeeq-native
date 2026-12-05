package eg.rafeeq.app
import eg.rafeeq.app.pro.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Expected values are the output of the legacy proCopy.js and proLogic.js run in node (test/resources/pro_cases.json). Node runs with HEALTH_FEATURES true. */
class ProParityTest {
    private val o = JSONObject(javaClass.getResource("/pro_cases.json")!!.readText())

    /**
     * Two comparison rows are deliberately shorter than proCopy.js. Main ruled it on 5 Dec from the frame: the Pro
     * table's value column is narrow, «حد يومي أعلى» wrapped to two lines while its header did not, and the fix was
     * to shorten the value rather than shrink the type. Everything else still has to match the JS byte for byte.
     * The `ai` row is «حد أعلى» and not «حد يومي» because the Free cell in that row already says «حد يومي», and two
     * identical cells would stop the row comparing anything.
     */
    private val shortened = mapOf("ai" to "حد أعلى", "cards" to "ذهبي، زمردي، ليلي")
    private fun pol(i: Int) = if (i == 0) ProPolicy() else ProPolicy(3, 20, 3, 50, 6, 150, 5, 100, 30)

    @Test fun copyMatchesJs() {
        val a = o.getJSONArray("copy")
        for (n in 0 until a.length()) {
            val c = a.getJSONObject(n); val p = pol(c.getInt("i"))
            val rows = c.getJSONArray("rows")
            val mine = ProCopy.comparisonRows(p, true)
            assertEquals(rows.length(), mine.size)
            for (r in 0 until rows.length()) { val j = rows.getJSONObject(r); assertEquals(j.getString("id"), mine[r].id); assertEquals(j.getString("label"), mine[r].label); assertEquals(j.getString("free"), mine[r].free); assertEquals(shortened[j.getString("id")] ?: j.getString("pro"), mine[r].pro) }
            val msgs = c.getJSONArray("msgs")
            for (m in 0 until msgs.length()) { val t = msgs.getJSONArray(m); assertEquals("${t.getString(0)}/${t.getBoolean(1)}", t.getString(2), ProCopy.limitMessage(t.getString(0), p, true, t.getBoolean(1))) }
            val ben = c.getJSONArray("ben")
            assertEquals((0 until ben.length()).map { ben.getString(it) }, ProCopy.benefits(p.proDocuments, true))
            assertEquals(c.getString("note"), ProCopy.dataNote(p, true))
        }
    }

    @Test fun statusMatchesJs() {
        val a = o.getJSONArray("status")
        for (n in 0 until a.length()) {
            val c = a.getJSONObject(n); val s = c.optJSONObject("sub"); val e = c.getJSONObject("out")
            fun ms(k: String): Long? = if (s == null || s.isNull(k)) null else s.getLong(k)
            fun str(k: String): String? = if (s == null || s.isNull(k)) null else s.getString(k)
            val doc = s?.let { SubscriptionDoc(str("tier"), str("status"), ms("exp"), ms("gu"), ms("gf"), str("starts"), str("pkg"), str("code"), it.getBoolean("has")) }
            val r = ProLogic.computeSubscriptionStatus(doc, c.getLong("now"))
            val name = c.getString("n")
            assertEquals(name, e.getBoolean("isPro"), r.isPro); assertEquals(name, e.getString("tier"), r.tier)
            assertEquals(name, e.getInt("daysRemaining"), r.daysRemaining); assertEquals(name, e.getBoolean("isExpiringSoon"), r.isExpiringSoon)
            assertEquals(name, if (e.isNull("startsAt")) null else e.getString("startsAt"), r.startsAt)
            assertEquals(name, if (e.isNull("expiresAt")) null else e.getString("expiresAt"), r.expiresAt)
            assertEquals(name, e.getString("packageName"), r.packageName)
            assertEquals(name, e.optBoolean("inRenewalGrace", false), r.inRenewalGrace)
            assertEquals(name, e.optString("lastCode", ""), r.lastCode)
        }
    }

    @Test fun playBuildDropsHealthCopy() {
        val p = ProPolicy()
        assertEquals(listOf("documents", "ai", "edit", "report", "cards", "look"), ProCopy.comparisonRows(p, false).map { it.id })
        assertEquals(6, ProCopy.benefits(40, false).size)
        assertTrue(ProCopy.limitMessage("child", p, false).contains("مع الاشتراك"))
        assertTrue(ProCopy.shouldShowPayment(false)); assertFalse(ProCopy.shouldShowPayment(true)); assertTrue(ProCopy.shouldShowPayment(true, true))
    }
}
