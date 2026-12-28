package eg.rafeeq.app.dawn

import android.content.Context
import eg.rafeeq.app.storage.SealedPrefs
import eg.rafeeq.app.storage.seal.LocalSealProvider
import org.json.JSONArray
import org.json.JSONObject

/**
 * One registered place, with the morning it was taken.
 *
 * [takenAtMs] is the only thing that orders registrations, so a device whose clock moved backwards keeps a
 * stable history instead of reordering itself.
 */
data class DawnRegistration(val descriptor: DawnDescriptor, val takenAtMs: Long)

/**
 * The serialized form of the registered places, kept apart from storage so it can be tested without Android.
 *
 * Three rules, each of them a way the alarm could otherwise fail on a real phone:
 *
 *  - **A registration from another recipe is dropped, not reinterpreted.** [DawnDescriptor.VERSION] travels with
 *    every entry; a descriptor built by an older recipe would score against a new one with no meaning at all,
 *    and the phone would call the person's own bathroom "another place".
 *  - **A corrupt string is an empty history, never an exception.** This runs inside an alarm: throwing here
 *    would take the ringing down with it. An unreadable history means "no reference yet", which the first
 *    morning already knows how to handle.
 *  - **The newest [MAX_REFERENCES] survive.** One reference makes a season of changing light look like a
 *    different room; the history is what stops a moved chair locking someone out of their own bathroom.
 */
object DawnCodec {
    /** How many registered places are kept. Three mornings of light, not three rooms. */
    const val MAX_REFERENCES = 3

    fun encode(registrations: List<DawnRegistration>): String {
        val array = JSONArray()
        for (r in registrations) {
            val d = r.descriptor
            array.put(
                JSONObject()
                    .put("v", d.version)
                    .put("at", r.takenAtMs)
                    .put("cells", d.cells)
                    .put("hue", d.hueBins)
                    .put("sat", d.satBins)
                    .put("hist", floatsToJson(d.histograms))
                    .put("edge", floatsToJson(d.edgeDensity))
                    .put("grid", floatsToJson(d.gridLuma))
                    .put("hash", d.dHash.toString()),
            )
        }
        return array.toString()
    }

    /**
     * The stored history, newest first. Anything that cannot be read is skipped on its own: one damaged entry
     * must not cost the person the references that are still intact.
     */
    fun decode(raw: String?): List<DawnRegistration> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = ArrayList<DawnRegistration>(array.length())
        for (i in 0 until array.length()) {
            val entry = entryAt(array, i)
            if (entry != null) out.add(entry)
        }
        out.sortByDescending { it.takenAtMs }
        return if (out.size > MAX_REFERENCES) out.subList(0, MAX_REFERENCES) else out
    }

    /** One stored entry, or null when it cannot be read or was written by another recipe. Never throws. */
    private fun entryAt(array: JSONArray, index: Int): DawnRegistration? = try {
        val o = array.getJSONObject(index)
        if (o.optInt("v", -1) != DawnDescriptor.VERSION) {
            null
        } else {
            DawnRegistration(
                DawnDescriptor(
                    cells = o.getInt("cells"),
                    hueBins = o.getInt("hue"),
                    satBins = o.getInt("sat"),
                    histograms = floatsFromJson(o.getJSONArray("hist")),
                    edgeDensity = floatsFromJson(o.getJSONArray("edge")),
                    dHash = o.getString("hash").toLong(),
                    gridLuma = floatsFromJson(o.getJSONArray("grid")),
                    version = o.getInt("v"),
                ),
                o.getLong("at"),
            )
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Adds one registration and keeps the newest [MAX_REFERENCES].
     *
     * A descriptor from another recipe replaces the history instead of joining it: the old entries cannot be
     * compared with it, and keeping them would leave the alarm scoring against a recipe it no longer has.
     */
    fun withRegistration(
        existing: List<DawnRegistration>,
        descriptor: DawnDescriptor,
        takenAtMs: Long,
    ): List<DawnRegistration> {
        val kept = if (descriptor.version != DawnDescriptor.VERSION) emptyList() else existing
        val merged = (kept + DawnRegistration(descriptor, takenAtMs))
            .sortedByDescending { it.takenAtMs }
        return if (merged.size > MAX_REFERENCES) merged.subList(0, MAX_REFERENCES) else merged
    }

    /** How many mornings are kept. A month is enough to see a pattern without the file growing forever. */
    const val MAX_ATTEMPTS = 31

    fun encodeAttempts(attempts: List<DawnAttempt>): String {
        val array = JSONArray()
        for (a in attempts) {
            array.put(
                JSONObject()
                    .put("day", a.day)
                    .put("proved", a.proved)
                    .put("escaped", a.escaped)
                    .put("at", a.atMs)
                    .put("ring", a.ringingMs),
            )
        }
        return array.toString()
    }

    /** Never throws: a damaged log is an empty log, and a ringing alarm is not the place to surface a parse error. */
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
                    escaped = o.getBoolean("escaped"),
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

    /**
     * Exact round-trip without Base64 (API 24 has no java.util.Base64): a Float widens to a Double and narrows
     * back to the same Float, so the stored fingerprint is bit-identical to the one that was taken.
     */
    private fun floatsToJson(values: FloatArray): JSONArray {
        val array = JSONArray()
        for (v in values) array.put(v.toDouble())
        return array
    }

    private fun floatsFromJson(array: JSONArray): FloatArray {
        val out = FloatArray(array.length())
        for (i in 0 until array.length()) out[i] = array.getDouble(i).toFloat()
        return out
    }
}

/**
 * The registered places, sealed on disk.
 *
 * It goes through [SealedPrefs] for the same reason the widget snapshot does: a fingerprint of someone's home is
 * personal, and it was otherwise readable in `/data/data/eg.rafeeq.app/shared_prefs`. The file is its own, so a
 * write from inside the alarm never touches the store the rest of the app is reading.
 *
 * Nothing here throws: the alarm calls it while ringing, and a storage failure must degrade to "no reference
 * yet", which the first-morning path already handles.
 */
class DawnStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = SealedPrefs(
        app.getSharedPreferences(FILE, Context.MODE_PRIVATE),
    ) { LocalSealProvider.of(app) }

    /** Newest first. Empty means no morning has been registered yet. */
    fun references(): List<DawnRegistration> = DawnCodec.decode(prefs.getStringOrNull(KEY_REFERENCES))

    /**
     * Registers the place this morning was proved against, or enrols the first one.
     * Returns true when the write landed; the caller may still treat the morning as proved when it did not,
     * because a storage failure is not the person's fault - but the alarm must not claim a reference it lacks.
     */
    fun register(descriptor: DawnDescriptor, takenAtMs: Long = System.currentTimeMillis()): Boolean = try {
        val next = DawnCodec.withRegistration(references(), descriptor, takenAtMs)
        // commit = true: the registration has to be on disk before the alarm screen closes, or the next
        // morning compares against nothing.
        prefs.putString(KEY_REFERENCES, DawnCodec.encode(next), commit = true)
    } catch (e: Exception) {
        false
    }

    /** True when there is at least one usable reference, so the screen knows which morning it is in. */
    fun hasReference(): Boolean = references().isNotEmpty()

    /**
     * Records how a morning ended. A morning that ended without a photo has to leave a mark the person can see;
     * a silent skip is the one outcome this feature cannot allow itself.
     */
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
        private const val KEY_REFERENCES = "references"
        private const val KEY_ATTEMPTS = "attempts"
    }
}
