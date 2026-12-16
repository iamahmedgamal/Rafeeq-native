package eg.rafeeq.app.widget

import android.content.Context
import android.util.Base64
import eg.rafeeq.app.R
import eg.rafeeq.app.datapacks.DataPacks
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * The dashboard-chosen prayer-card background, on the device (Muse, 16 Dec).
 *
 * The dashboard publishes it as the `prayerCard` pack (preset id or an uploaded
 * WebP data URL, plus dated rows for Ramadan/Eid). Until now nothing native
 * read that pack: the card always drew the bundled Azhar picture and the
 * widget read a KEY_BG preference nobody wrote, so a dashboard change reached
 * neither surface. [sync] is the writer: it resolves today's active row
 * (newest live dated row, else the standing default, else Azhar), stores it
 * in the widget prefs, and both the card and the widget draw from that one
 * stored choice — they can never disagree.
 */
object PrayerCardBackground {

    val PRESETS: Map<String, Int> = mapOf(
        "al-azhar-night" to R.drawable.al_azhar_night,
        "muhammad-ali" to R.drawable.prayer_bg_muhammad_ali,
        "sultan-rifai" to R.drawable.prayer_bg_sultan_rifai,
        "qaitbay" to R.drawable.prayer_bg_qaitbay,
    )

    /** Drawable for a stored "preset:<id>" value, or null. */
    fun presetDrawable(stored: String): Int? =
        if (stored.startsWith("preset:")) PRESETS[stored.removePrefix("preset:")] else null

    /** The stored choice the card and widget both draw: "preset:<id>", "file:<path>", or "". */
    fun stored(context: Context): String =
        context.getSharedPreferences(PrayerWidgetProvider.PREFS, Context.MODE_PRIVATE)
            .getString(PrayerWidgetProvider.KEY_BG, "").orEmpty().trim()

    /**
     * Resolve the published pack into the stored choice. Called on app
     * foreground; cheap and local (the pack diff arrives via DataPackUpdater).
     * Any unreadable pack leaves the previous choice standing.
     */
    fun sync(context: Context) {
        val text = DataPacks.readInstalledText(context, "prayerCard") ?: return
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return
        val doc = root.optJSONObject("document") ?: root
        if (doc.optInt("schemaVersion", -1) != 1) return
        val today = LocalDate.now(ZoneId.of("Africa/Cairo")).toString()
        var chosen: JSONObject? = null
        var chosenFrom = ""
        val scheduled = doc.optJSONArray("scheduled")
        if (scheduled != null) {
            for (i in 0 until scheduled.length()) {
                val row = scheduled.optJSONObject(i) ?: continue
                val from = row.optString("from", "")
                val to = row.optString("to", "")
                if ((from.isEmpty() || today >= from) && (to.isEmpty() || today <= to) && from >= chosenFrom) {
                    chosen = row; chosenFrom = from
                }
            }
        }
        if (chosen == null) chosen = doc.optJSONObject("default")
        val value: String = when {
            chosen == null -> ""
            chosen.optString("preset", "").isNotEmpty() ->
                if (PRESETS.containsKey(chosen.optString("preset"))) "preset:${chosen.optString("preset")}" else return
            chosen.optString("image", "").startsWith("data:image/webp;base64,") -> {
                val bytes = runCatching {
                    Base64.decode(chosen.optString("image").substringAfter(","), Base64.DEFAULT)
                }.getOrNull() ?: return
                if (bytes.isEmpty() || bytes.size > 60 * 1024) return
                val file = File(context.filesDir, "prayer-card-bg.webp")
                runCatching { file.writeBytes(bytes) }.getOrElse { return }
                "file:${file.absolutePath}"
            }
            else -> return
        }
        if (value != stored(context)) {
            context.getSharedPreferences(PrayerWidgetProvider.PREFS, Context.MODE_PRIVATE)
                .edit().putString(PrayerWidgetProvider.KEY_BG, value).apply()
            PrayerWidgetProvider.refreshAll(context)
        }
    }

    /** Pack gate: same shape the dashboard validator publishes, nothing else installs. */
    fun isValidPack(json: JSONObject): Boolean {
        val doc = json.optJSONObject("document") ?: json
        if (doc.optInt("schemaVersion", -1) != 1) return false
        fun rowOk(row: JSONObject?): Boolean {
            if (row == null) return true
            val preset = row.optString("preset", "")
            val image = row.optString("image", "")
            if (preset.isNotEmpty() && image.isNotEmpty()) return false
            if (preset.isNotEmpty()) return PRESETS.containsKey(preset)
            return image.startsWith("data:image/webp;base64,") && image.length <= 70_000
        }
        if (!rowOk(doc.optJSONObject("default"))) return false
        val scheduled = doc.optJSONArray("scheduled") ?: return true
        if (scheduled.length() > 12) return false
        val dateRe = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        for (i in 0 until scheduled.length()) {
            val row = scheduled.optJSONObject(i)
            if (!rowOk(row)) return false
            // A scheduled row with no window would apply forever in sync();
            // the web validator refuses it, so refuse it here too.
            val from = row?.optString("from", "").orEmpty()
            val to = row?.optString("to", "").orEmpty()
            if (from.isEmpty() && to.isEmpty()) return false
            if (from.isNotEmpty() && !dateRe.matches(from)) return false
            if (to.isNotEmpty() && !dateRe.matches(to)) return false
            if (from.isNotEmpty() && to.isNotEmpty() && from > to) return false
        }
        return true
    }
}
