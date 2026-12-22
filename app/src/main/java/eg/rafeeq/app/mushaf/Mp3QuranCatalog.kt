package eg.rafeeq.app.mushaf

/**
 * The reciter list, read from the mp3quran v4 catalogue instead of a table
 * typed into the source.
 *
 * The 39 rows in [MushafReciters] stay exactly as they are — they are what the
 * app plays today, with their EveryAyah folders and saved ids. This class adds
 * the other 280-odd recitations on top, read live, so the list can grow
 * without a release and without guessing a name: a reciter that appears here
 * is one the API vouches for.
 *
 * Two calls, in this order, never a fan-out:
 *  1. [reciters] — one request for the catalogue's reciter list (a search
 *     query narrows it), cached in the app's key/value store so the picker
 *     still opens offline after the first successful load.
 *  2. [recitationsOf] — one request per chosen reciter, for that reciter's
 *     recitations: riwayah, style, coverage, and whether it carries timings.
 *
 * A recitation becomes playable in the existing player only when its audio
 * template is the `{surah:03d}.mp3` shape that [MushafReciters.surahAudioUrls]
 * already builds; anything else is listed but marked not playable rather than
 * played from a URL this code invented.
 */
class Mp3QuranCatalog(
    private val api: Mp3QuranV4,
    private val store: MushafKeyValue
) {

    /** One recitation as the picker shows it. */
    data class Entry(
        val recitationCode: String,
        val reciterCode: String,
        val nameAr: String,
        val riwayahNameAr: String?,
        val style: String?,
        val surahCount: Int,
        val hasAyahTimings: Boolean,
        val playable: Boolean
    ) {
        /** True when this recitation can drive a timing highlight. */
        val timed: Boolean get() = playable && hasAyahTimings
    }

    /** Reciters for the picker: the live list when it answers, the cached one otherwise. */
    fun reciters(query: String? = null): Mp3QuranV4.Outcome<List<Mp3QuranV4.Reciter>> {
        val outcome = api.allReciters(query)
        if (outcome is Mp3QuranV4.Outcome.Ok) {
            if (query.isNullOrBlank()) store.set(KEY_RECITERS_JSON, encode(outcome.value))
            return outcome
        }
        if (!query.isNullOrBlank()) return outcome
        val cached = store.get(KEY_RECITERS_JSON)?.let { api.parseReciters(it) }.orEmpty()
        return if (cached.isEmpty()) outcome else Mp3QuranV4.Outcome.Ok(cached)
    }

    /** The recitations of one reciter, as picker entries. */
    fun recitationsOf(reciterCode: String): Mp3QuranV4.Outcome<List<Entry>> =
        when (val outcome = api.recitations(reciterCode)) {
            is Mp3QuranV4.Outcome.Failed -> outcome
            is Mp3QuranV4.Outcome.Ok -> Mp3QuranV4.Outcome.Ok(outcome.value.map(::entryOf))
        }

    /** The recitation the person picked last, if the catalogue still carries it. */
    var selectedRecitationCode: String?
        get() = store.get(KEY_SELECTED_RECITATION)?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) store.remove(KEY_SELECTED_RECITATION)
            else store.set(KEY_SELECTED_RECITATION, value)
        }

    /** Last successfully loaded reciter list, for a screen that wants to draw before any request. */
    fun cachedReciters(): List<Mp3QuranV4.Reciter> =
        store.get(KEY_RECITERS_JSON)?.let { api.parseReciters(it) }.orEmpty()

    /**
     * The reciter the chosen recitation belongs to. Kept next to [selectedRecitationCode] because the screen shows the
     * reciter's name in its own box: without this, a stored recitation left that box saying «اختار القارئ» while a
     * download ran with a real choice (main, 22 Dec, shots 76-78).
     *
     * The stored key is not the only evidence. A recitation stored before this key existed — an install upgrading, or
     * a device whose recitation was seeded by hand — has a code that already names its reciter: mp3quran builds a
     * recitation's code as `<reciter code>/<style>` (the six recitations in the live fixture all do, and
     * [Mp3QuranCatalogTest] pins it against that fixture). So the getter reads the reciter out of the recitation
     * rather than leaving the box empty while a download works with a real choice — the exact defect of shots 76-78.
     */
    var selectedReciterCode: String?
        get() = store.get(KEY_SELECTED_RECITER)?.takeIf { it.isNotBlank() }
            ?: reciterCodeOf(selectedRecitationCode)
        set(value) {
            if (value.isNullOrBlank()) store.remove(KEY_SELECTED_RECITER)
            else store.set(KEY_SELECTED_RECITER, value)
        }

    companion object {
        const val KEY_RECITERS_JSON = "rfq_mp3quran_reciters"
        const val KEY_SELECTED_RECITER = "rfq_mp3quran_reciter"
        const val KEY_SELECTED_RECITATION = "rfq_mp3quran_recitation"

        /**
         * The reciter a recitation code belongs to: mp3quran spells a recitation `<reciter>/<style>`. Null when the
         * code carries no reciter prefix, so an unexpected shape degrades to "no name" rather than to a wrong one.
         */
        fun reciterCodeOf(recitationCode: String?): String? =
            recitationCode?.substringBefore('/')?.takeIf { it.isNotBlank() && recitationCode.contains('/') }

        /** The one audio template [MushafReciters.surahAudioUrls] can build. */
        private const val TEMPLATE_3D = "{surah:03d}.mp3"

        fun entryOf(recitation: Mp3QuranV4.Recitation): Entry = Entry(
            recitationCode = recitation.code,
            reciterCode = recitation.reciterCode,
            nameAr = displayName(recitation),
            riwayahNameAr = recitation.riwayahNameAr,
            style = recitation.style,
            surahCount = if (recitation.complete) 114 else recitation.surahs.size,
            hasAyahTimings = recitation.hasAyahTimings,
            playable = playableBase(recitation) != null
        )

        /**
         * A [MushafReciters.Reciter] for the existing player, or null when the
         * API's audio template is not the shape that player builds. The id is
         * the recitation code, so a saved choice survives a restart.
         */
        fun asReciter(recitation: Mp3QuranV4.Recitation): MushafReciters.Reciter? {
            val base = playableBase(recitation) ?: return null
            return MushafReciters.Reciter(
                id = recitation.code,
                nameAr = displayName(recitation),
                surahBase = base,
                surahMirror = null,
                everyAyahFolder = null
            )
        }

        /**
         * The audio base without its trailing slash, so the existing
         * `"$base/$n.mp3"` builder lands on the exact URL the API returned
         * (`server13.mp3quran.net/husr/` + `001.mp3`, verified 2026-12-21).
         */
        fun playableBase(recitation: Mp3QuranV4.Recitation): String? {
            if (recitation.fileTemplate != TEMPLATE_3D) return null
            val base = recitation.audioBase?.trimEnd('/') ?: return null
            if (!base.startsWith("http")) return null
            return base
        }

        private fun displayName(recitation: Mp3QuranV4.Recitation): String {
            val riwayah = recitation.riwayahNameAr?.takeIf { it.isNotBlank() }
            val style = styleName(recitation.style)
            return when {
                riwayah != null && style != null -> "${recitation.reciterNameAr} — $riwayah ($style)"
                riwayah != null -> "${recitation.reciterNameAr} — $riwayah"
                style != null -> "${recitation.reciterNameAr} — $style"
                else -> recitation.reciterNameAr
            }
        }

        /** Only the styles the catalogue actually sends, in Arabic; anything else is shown raw. */
        private fun styleName(style: String?): String? = when (style?.lowercase()) {
            null, "" -> null
            "murattal" -> "مرتل"
            "mujawwad" -> "مجود"
            "muallim" -> "معلم"
            "mualim" -> "معلم"
            "haram" -> "الحرم"
            else -> style
        }

        private fun encode(rows: List<Mp3QuranV4.Reciter>): String = rows.joinToString(
            separator = ",",
            prefix = "{\"data\":[",
            postfix = "]}"
        ) { row ->
            "{\"code\":${quote(row.code)},\"name\":${quote(row.nameAr)}," +
                "\"name_latin\":${quote(row.nameLatin)},\"recitation_count\":${row.recitationCount}}"
        }

        private fun quote(value: String): String {
            val out = StringBuilder("\"")
            value.forEach { c ->
                when (c) {
                    '"' -> out.append("\\\"")
                    '\\' -> out.append("\\\\")
                    '\n' -> out.append("\\n")
                    '\r' -> out.append("\\r")
                    '\t' -> out.append("\\t")
                    else -> if (c < ' ') out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                    else out.append(c)
                }
            }
            return out.append('"').toString()
        }
    }
}
