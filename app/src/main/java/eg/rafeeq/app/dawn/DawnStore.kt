package eg.rafeeq.app.dawn

import android.content.Context
import eg.rafeeq.app.storage.SealedPrefs
import eg.rafeeq.app.storage.seal.LocalSealProvider
import org.json.JSONArray
import org.json.JSONObject

/**
 * One morning's end, recorded so a skipped morning is visible in the app instead of silent.
 *
 * [via] says which way the ladder ended - `photo`, `puzzle` or `none` - for the log and for anything that later wants
 * to show how a week went. It is deliberately NOT a different kind of verified: Ahmed's decision (28 Dec 2026) was
 * «لو وصل لمرحلة المسألة يبقى متحقق», so a puzzle morning counts exactly like a photo morning and nothing may mark it
 * down. The streak counts both the same.
 */
data class DawnAttempt(
    val day: String,
    val proved: Boolean,
    val via: String,
    val atMs: Long,
    val ringingMs: Long,
) {
    companion object {
        const val VIA_PHOTO = "photo"
        const val VIA_PUZZLE = "puzzle"
        const val VIA_NONE = "none"
    }
}

/**
 * The morning log, kept apart from storage so it can be tested without Android.
 *
 * One rule matters: **a corrupt string is an empty log, never an exception.** This runs inside a ringing alarm, and
 * throwing there would take the ringing down with it. An entry written by an older build without `via` reads as
 * `none` instead of vanishing.
 */
object DawnCodec {
    /** How many mornings are kept. A month is enough to see a pattern without the file growing forever. */
    const val MAX_ATTEMPTS = 31

    fun encodeAttempts(attempts: List<DawnAttempt>): String {
        val array = JSONArray()
        for (a in attempts) {
            array.put(
                JSONObject()
                    .put("day", a.day)
                    .put("proved", a.proved)
                    .put("via", a.via)
                    .put("at", a.atMs)
                    .put("ring", a.ringingMs),
            )
        }
        return array.toString()
    }

    fun decodeAttempts(raw: String?): List<DawnAttempt> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = ArrayList<DawnAttempt>(array.length())
        for (i in 0 until array.length()) {
            val a = try {
                val o = array.getJSONObject(i)
                DawnAttempt(
                    day = o.getString("day"),
                    proved = o.getBoolean("proved"),
                    via = o.optString("via", DawnAttempt.VIA_NONE),
                    atMs = o.getLong("at"),
                    ringingMs = o.getLong("ring"),
                )
            } catch (e: Exception) {
                null
            }
            if (a != null) out.add(a)
        }
        return if (out.size > MAX_ATTEMPTS) out.subList(out.size - MAX_ATTEMPTS, out.size) else out
    }
}

/**
 * The morning log, sealed on disk.
 *
 * It goes through [SealedPrefs] for the same reason the widget snapshot does: whether someone got up for Fajr is
 * personal, and it was otherwise readable in `/data/data/eg.rafeeq.app/shared_prefs`. The file is its own, so a write
 * from inside the alarm never touches the store the rest of the app is reading.
 *
 * Nothing here throws: the alarm calls it while ringing, and a storage failure must degrade to "no log" rather than
 * to a crash on the one screen that has to stay up.
 */
class DawnStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = SealedPrefs(
        app.getSharedPreferences(FILE, Context.MODE_PRIVATE),
    ) { LocalSealProvider.of(app) }

    fun recordAttempt(attempt: DawnAttempt): Boolean = try {
        val kept = DawnCodec.decodeAttempts(prefs.getStringOrNull(KEY_ATTEMPTS))
        val next = (kept + attempt).takeLast(DawnCodec.MAX_ATTEMPTS)
        prefs.putString(KEY_ATTEMPTS, DawnCodec.encodeAttempts(next), commit = true)
    } catch (e: Exception) {
        false
    }

    fun attempts(): List<DawnAttempt> = DawnCodec.decodeAttempts(prefs.getStringOrNull(KEY_ATTEMPTS))

    companion object {
        const val FILE = "rfq_dawn"
        private const val KEY_ATTEMPTS = "attempts"
    }
}
