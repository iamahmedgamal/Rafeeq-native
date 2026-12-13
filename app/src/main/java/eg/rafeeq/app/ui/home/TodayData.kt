package eg.rafeeq.app.ui.home

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** HomeHub.jsx:153-166 (nextTrip) from the stored list. Input is the raw JSON string of rfq_trips. */
object TodayData {
    private val ZONE = ZoneId.of("Africa/Cairo")
    private fun arr(json: String?): JSONArray? = try { JSONArray(json ?: "[]") } catch (e: Exception) { null }
    /** Date-only strings (UTC midnight, like JS) and full ISO instants. Anything else counts as invalid, where JS would try its looser parser. */
    private fun birth(s: String): LocalDate? = try {
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(s)) LocalDateTime.ofInstant(LocalDate.parse(s).atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), ZONE).toLocalDate()
        else LocalDateTime.ofInstant(Instant.parse(s), ZONE).toLocalDate()
    } catch (e: Exception) { null }

    fun nextTrip(tripsJson: String?): NextTrip? {
        val a = arr(tripsJson) ?: return null
        if (a.length() == 0) return null
        val first = a.opt(0)
        return NextTrip((first as? JSONObject)?.opt("name")?.takeIf { it != JSONObject.NULL && it != "" && it != false }?.toString())
    }
}
