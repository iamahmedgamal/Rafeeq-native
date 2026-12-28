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
        eg.rafeeq.app.storage.SealedPrefs.of(context, PrayerWidgetProvider.PREFS)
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
        var imageChanged = false
        val scheduled = doc.optJSONArray("scheduled")
        if (scheduled != null) {
            for (i in 0 until scheduled.length()) {
                val row = scheduled.optJSONObject(i) ?: continue
                val from = row.optString("from", "")
                val to = row.optString("to", "")
                if ((from.isEmpty() || (isRealDate(from) && today >= from)) &&
                    (to.isEmpty() || (isRealDate(to) && today <= to)) && from >= chosenFrom) {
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
                if (bytes.size > 60 * 1024 || !isWebP(bytes)) return
                val file = File(context.filesDir, "prayer-card-bg.webp")
                val previous = runCatching { if (file.isFile) file.readBytes() else null }.getOrNull()
                imageChanged = previous == null || !previous.contentEquals(bytes)
                if (imageChanged) {
                    // Write beside the target, then rename: a reader never sees
                    // a half-written background, and a failed write keeps the old one.
                    val tmp = File(context.filesDir, "prayer-card-bg.webp.tmp")
                    val written = runCatching {
                        tmp.writeBytes(bytes)
                        if (!tmp.renameTo(file)) {
                            tmp.copyTo(file, overwrite = true)
                            tmp.delete()
                        }
                    }
                    if (written.isFailure) {
                        runCatching { tmp.delete() }
                        return
                    }
                }
                "file:${file.absolutePath}"
            }
            else -> return
        }
        // Ahmed's decision (27 Dec): the widget draws the card unless the dashboard opts the picture back in, so the
        // pack's `onWidget` flag is stored beside the picture and the widget reads both. Absent means the drawn card.
        val onWidget = if (doc.optBoolean("onWidget", false)) "1" else ""
        val prefs = eg.rafeeq.app.storage.SealedPrefs.of(context, PrayerWidgetProvider.PREFS)
        val flagChanged = prefs.getString(WidgetBackgroundChoice.KEY_ON_WIDGET, "").orEmpty() != onWidget
        // The uploaded-image path is constant, so a changed image with the
        // same stored value must still refresh the widget.
        if (value != stored(context) || imageChanged || flagChanged) {
            prefs.putString(PrayerWidgetProvider.KEY_BG, value)
            prefs.putString(WidgetBackgroundChoice.KEY_ON_WIDGET, onWidget)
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
        for (i in 0 until scheduled.length()) {
            val row = scheduled.optJSONObject(i)
            if (!rowOk(row)) return false
            // A scheduled row with no window would apply forever in sync();
            // the web validator refuses it, so refuse it here too.
            val from = row?.optString("from", "").orEmpty()
            val to = row?.optString("to", "").orEmpty()
            if (from.isEmpty() && to.isEmpty()) return false
            if (from.isNotEmpty() && !isRealDate(from)) return false
            if (to.isNotEmpty() && !isRealDate(to)) return false
            if (from.isNotEmpty() && to.isNotEmpty() && from > to) return false
        }
        return true
    }

    private fun isRealDate(value: String): Boolean =
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value) &&
            runCatching { LocalDate.parse(value) }.isSuccess

    /** RIFF....WEBP magic — a data URL claiming WebP is not proof of one. */
    private fun isWebP(bytes: ByteArray): Boolean =
        bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
}
