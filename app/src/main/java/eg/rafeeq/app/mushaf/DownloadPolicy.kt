package eg.rafeeq.app.mushaf

/**
 * When a surah download may start, and how its size is shown.
 *
 * The owner's decisions (2026-12-21, through the parent agent):
 *  1. the size is on the button BEFORE the press — nobody taps a button
 *     without knowing what it pulls;
 *  2. above 20 MB a Wi-Fi connection is the condition, and on mobile data the
 *     person gets the size and an explicit "download anyway" — never a silent
 *     block and never a silent allowance;
 *  3. nothing downloads by itself: only a press starts a download;
 *  4. a download can be cancelled at any moment, and the partial file is
 *     deleted and never counted as downloaded;
 *  5. there is no lighter quality to offer — the live API carries the original
 *     only, so nothing here invents a tier.
 *
 * This object is the rule, not the screen: it answers "what should the press
 * do" and "what does the size read as", and the screen renders the answer with
 * the app's own strings and colours.
 */
object DownloadPolicy {

    /** Above this, a metered connection needs a second, explicit press. */
    const val WIFI_ABOVE_BYTES: Long = 20L * 1024 * 1024

    /** What a press on the download control means right now. */
    enum class Decision {
        /** Start downloading. */
        START,

        /** Metered connection and the file is over the limit: show the size and "download anyway". */
        ASK_MOBILE_DATA,

        /** The CDN would not say the size: say so and let the person decide. */
        ASK_UNKNOWN_SIZE
    }

    /**
     * @param sizeBytes the probed size, or null when the CDN did not answer.
     * @param unmetered true on Wi-Fi (or ethernet), false on mobile data.
     */
    fun decide(sizeBytes: Long?, unmetered: Boolean): Decision = when {
        sizeBytes == null -> Decision.ASK_UNKNOWN_SIZE
        unmetered -> Decision.START
        sizeBytes > WIFI_ABOVE_BYTES -> Decision.ASK_MOBILE_DATA
        else -> Decision.START
    }

    /**
     * A size as the app shows it: Western digits (the app's rule outside the
     * Quran), one decimal only where it helps, and a unit word.
     * 191343486 -> "182.5 ميجا", 935074 -> "913 كيلوبايت", null -> "".
     */
    fun formatSize(sizeBytes: Long?): String {
        val bytes = sizeBytes ?: return ""
        if (bytes <= 0) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes >= mb -> {
                val value = bytes / mb
                val rounded = Math.round(value * 10.0) / 10.0
                val text = if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
                "$text ميجا"
            }
            // «كيلو» alone is a kilogram in Arabic; the size line says the unit in full (Ahmed, 23 Dec).
            bytes >= kb -> "${Math.round(bytes / kb)} كيلوبايت"
            else -> "$bytes بايت"
        }
    }
}

/**
 * The sizes the app has learned, kept so a surah shows its size again without
 * another probe. Filled at the first real download of each surah (and by the
 * probe when the screen opens), so the list of sizes builds itself over time.
 */
class SurahSizeLedger(private val store: MushafKeyValue) {

    fun key(recitationCode: String, surah: Int): String =
        "$recitationCode/${SurahAudioStore.pad3(surah)}"

    fun known(recitationCode: String, surah: Int): Long? = all()[key(recitationCode, surah)]

    fun record(recitationCode: String, surah: Int, bytes: Long) {
        if (bytes <= 0) return
        val next = all().toMutableMap()
        next[key(recitationCode, surah)] = bytes
        store.set(KEY, encode(next))
    }

    fun all(): Map<String, Long> {
        val raw = store.get(KEY) ?: return emptyMap()
        val parsed = Mp3QuranJson.parse(raw).asObj() ?: return emptyMap()
        return parsed.fields.mapNotNull { (k, v) -> v.asLong()?.let { k to it } }.toMap()
    }

    private fun encode(values: Map<String, Long>): String =
        values.entries.joinToString(separator = ",", prefix = "{", postfix = "}") { (k, v) ->
            "\"" + k.replace("\\", "\\\\").replace("\"", "\\\"") + "\":$v"
        }

    companion object {
        const val KEY = "rfq_surah_audio_sizes"
    }
}
