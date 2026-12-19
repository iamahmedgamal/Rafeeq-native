package eg.rafeeq.app.worship

import android.content.Context
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.core.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.time.Instant
import java.time.LocalDate

/**
 * Reads the published Dar al-Ifta month file — the same
 * `GET /api/account?action=hijri_months` document the web syncs from
 * (src/utils/hijriMonthsSync.js) — so a newly announced month reaches an
 * installed app without a release. Rows are re-validated here exactly as
 * web normalizeMonthRow does: a malformed or hostile payload is dropped,
 * never repaired, and stored rows are only replaced by a usable payload.
 */
object HijriMonthsSync {
    const val PATH = "/api/account?action=hijri_months"
    private const val PREFS = "hijri_months"
    private const val KEY_ROWS = "rfq_hijri_egypt"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000
    private const val MAX_ROWS = 60

    /** Load stored rows into [HijriEgypt] (call before first home render), then refresh if due. */
    fun startAsync(context: Context) {
        val appContext = context.applicationContext
        runCatching { parseRows(storedJson(appContext))?.let { HijriEgypt.setPublished(it) } }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { sync(appContext, AndroidHttp()) }
        }
    }

    suspend fun sync(context: Context, http: Http, nowMs: Long = System.currentTimeMillis()): Boolean {
        // Sealed like the rest of the local stores: no preferences file keeps a string in the clear.
        val prefs = eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)
        if (nowMs - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) return false
        val payload = http.getJson(PATH) ?: return false
        val rows = parseRows(payload.optJSONArray("rows")?.toString()) ?: return false
        if (rows.isEmpty()) return false
        prefs.putString(KEY_ROWS, payload.optJSONArray("rows").toString())
        prefs.putLong(KEY_LAST_CHECK, nowMs)
        HijriEgypt.setPublished(rows)
        return true
    }

    private fun storedJson(context: Context): String? =
        eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS).getStringOrNull(KEY_ROWS)

    /** Valid rows only, or null when the payload is not a row list at all. */
    fun parseRows(json: String?): List<HijriEgypt.Start>? {
        val array = runCatching { JSONArray(json ?: return null) }.getOrNull() ?: return null
        if (array.length() > MAX_ROWS) return null
        val rows = mutableListOf<HijriEgypt.Start>()
        for (i in 0 until array.length()) {
            normalize(array.optJSONObject(i))?.let { rows.add(it) }
        }
        return rows
    }

    // Mirror of web normalizeMonthRow: announced rows need their statement
    // URL, manual rows may stand on the person's decision alone.
    private fun normalize(input: JSONObject?): HijriEgypt.Start? {
        if (input == null) return null
        val hy = input.optInt("hy", 0)
        val hm = input.optInt("hm", 0)
        if (hy !in 1300..1600 || hm !in 1..12) return null
        val start = input.optString("start")
        val date = runCatching { LocalDate.parse(start) }.getOrNull() ?: return null
        if (date.toString() != start) return null
        val sourceKind = input.optString("sourceKind")
        if (sourceKind != "announced" && sourceKind != "manual") return null
        val confirmedBy = input.optString("confirmedBy").trim()
        if (confirmedBy.isEmpty() || confirmedBy.length > 120 ||
            confirmedBy.any { it == '<' || it == '>' || it.code < 0x20 }) return null
        val confirmedAtMs = runCatching { Instant.parse(input.optString("confirmedAt")).toEpochMilli() }
            .getOrNull() ?: return null
        val source = input.optString("source").trim()
        if (source.isNotEmpty()) {
            val uri = runCatching { URI(source) }.getOrNull() ?: return null
            if (uri.scheme != "https" || uri.userInfo != null || uri.host.isNullOrEmpty()) return null
        }
        if (sourceKind == "announced" && source.isEmpty()) return null
        return HijriEgypt.Start(hy, hm, start, source, sourceKind, confirmedAtMs)
    }
}
