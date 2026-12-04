package eg.rafeeq.app.ui.home

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** HomeHub.jsx:153-166 (nextMed, nextTrip, nextVac) from the stored lists. Inputs are the raw JSON strings of rfq_fam_meds, rfq_fam_members, rfq_trips. */
object TodayData {
    private val ZONE = ZoneId.of("Africa/Cairo")
    data class Stage(val label: String, val months: Int, val required: List<String>)

    fun stages(json: String): List<Stage> {
        val a = JSONArray(json)
        return (0 until a.length()).map { i ->
            val s = a.getJSONObject(i); val m = s.getJSONArray("mandatory")
            Stage(s.getString("label"), s.getInt("months"), (0 until m.length()).map { m.getJSONObject(it) }.filter { !it.getBoolean("supplement") }.map { it.getString("id") })
        }
    }
    private fun arr(json: String?): JSONArray? = try { JSONArray(json ?: "[]") } catch (e: Exception) { null }
    /** Date-only strings (UTC midnight, like JS) and full ISO instants. Anything else counts as invalid, where JS would try its looser parser. */
    private fun birth(s: String): LocalDate? = try {
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(s)) LocalDateTime.ofInstant(LocalDate.parse(s).atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), ZONE).toLocalDate()
        else LocalDateTime.ofInstant(Instant.parse(s), ZONE).toLocalDate()
    } catch (e: Exception) { null }

    fun nextMed(medsJson: String?): NextMed? {
        val a = arr(medsJson) ?: return null
        for (i in 0 until a.length()) {
            val m = a.opt(i)
            val o = m as? JSONObject
            val taken = (o?.opt("taken") as? Number)?.toDouble()?.takeIf { it != 0.0 } ?: 0.0
            val total = (o?.opt("total") as? Number)?.toDouble()?.takeIf { it != 0.0 } ?: 1.0
            if (o != null && taken < total) return NextMed(o.opt("name")?.takeIf { it != JSONObject.NULL }?.toString() ?: "", o.opt("dose")?.takeIf { it != JSONObject.NULL }?.toString() ?: "")
            if (o == null) continue
        }
        return null
    }
    fun nextTrip(tripsJson: String?): NextTrip? {
        val a = arr(tripsJson) ?: return null
        if (a.length() == 0) return null
        val first = a.opt(0)
        return NextTrip((first as? JSONObject)?.opt("name")?.takeIf { it != JSONObject.NULL && it != "" && it != false }?.toString())
    }
    fun nextVac(membersJson: String?, stages: List<Stage>, now: Instant): NextVaccine? {
        val a = arr(membersJson) ?: return null
        val n = LocalDateTime.ofInstant(now, ZONE)
        for (i in 0 until a.length()) {
            val mm = a.optJSONObject(i) ?: continue
            val bd = (mm.opt("birthDate") as? String)?.takeIf { it.isNotEmpty() } ?: continue
            val b = birth(bd) ?: continue
            val months = maxOf(0, (n.year - b.year) * 12 + (n.monthValue - 1 - (b.monthValue - 1)))
            val got = mm.optJSONArray("vaccines")?.let { v -> (0 until v.length()).map { v.opt(it) } } ?: emptyList()
            val due = stages.firstOrNull { st -> st.months >= months && st.required.any { it !in got } }
            if (due != null) return NextVaccine(mm.opt("name")?.takeIf { it != JSONObject.NULL }?.toString() ?: "", maxOf(0, due.months - months))
        }
        return null
    }
}
