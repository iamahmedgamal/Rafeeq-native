package eg.rafeeq.app.mushaf
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Tafsir for the Mushaf reader — port of Worship.jsx (tafsir state,
 * tafsir effect, tafsir modal).
 *
 * WHAT THE REACT APP DOES (~/workspace/rafeeq-phase1/src):
 *  - Editions (`TAFSIR_EDITIONS` in src/data/worship.js): `ar.muyassar`
 *    (التفسير الميسر — مجمع الملك فهد لطباعة المصحف الشريف) and
 *    `ar.jalalayn` (تفسير الجلالين — المحلي والسيوطي). The chosen
 *    edition persists under localStorage key `rafeeq_tafsir_ed`,
 *    default `ar.muyassar`.
 *  - Load: when the tafsir sheet opens, GET
 *    `{quranApi}/page/{page}/{edition}` (AlQuran Cloud, same base as
 *    the ayah list — [MushafConfig.QURAN_API_BASE]) and merge each
 *    tafsir entry with the page meta's Uthmani text by index
 *    (`meta.ayahs[idx].text`). Requires `code == 200` and a
 *    `data.ayahs` array; the tafsir text is each ayah's `text`.
 *  - Cache: the merged list is stored under
 *    `rafeeq_tafsir_{edition}_p_{page}` and re-read before any fetch,
 *    so a page read once works offline. The modal lists one card per
 *    ayah (surah · آية n, Uthmani text, tafsir text, an "استمع للآية"
 *    button that plays that ayah), with edition switcher and
 *    prev/next-page buttons.
 *  - Sources: the React modal ends with a Sources link, but the native
 *    rule (Ahmed, 2026-12-09 19:40 EET) puts ALL sources ONLY in the
 *    Profile «مصادر المعلومات» tab — and that tab already lists
 *    "والتفسير الميسر والجلالين" (SourcesPage.jsx). So this module
 *    carries no source line for display; the edition `sourceAr` below
 *    is kept for the Sources tab to consume, never rendered in the
 *    reader.
 *
 * THIS PORT keeps the same API, keys and merged shape (a JSON array of
 * `{n, sura, surahName, uthmani, tafsir}`), the same dependency-free
 * hand-rolled JSON scans as [MushafAyahinfo], and the same raw-Thread
 * + listener shape as [MushafReader]. No tafsir text is invented: a
 * page whose API call fails and has no cache reports [State.Error]
 * and the sheet says so (React's wording).
 *
 * NOT re-verified live in this task: the AlQuran Cloud page endpoint
 * itself was verified live 2026-12-09 for `quran-uthmani`; the tafsir
 * editions ride the same endpoint and the React app fetches them the
 * same way, but this task did not make a live tafsir call. Verify on a
 * real device (open the sheet on page 1, both editions) before
 * calling tafsir final.
 */
class MushafTafsirRepository(
    private val http: MushafHttp,
    private val store: MushafKeyValue,
    private val fetchPageMeta: (page: Int) -> MushafAyahinfo.PageMeta?
) {
    /** One tafsir edition, as listed in React's TAFSIR_EDITIONS. Names are
     * translated on every read: EDITIONS is built once, so translating in
     * the constructor would freeze them in the startup language. */
    data class TafsirEdition(
        val id: String,
        private val nameKey: String,
        private val sourceKey: String,
    ) {
        val nameAr: String get() = WorshipChrome.tr(nameKey)
        val sourceAr: String get() = WorshipChrome.tr(sourceKey)
    }

    /** One ayah's tafsir on a page, merged with its Uthmani text. */
    data class TafsirAyah(
        val sura: Int,
        val numberInSurah: Int,
        val surahNameAr: String,
        val uthmaniText: String,
        val tafsirText: String
    )

    sealed interface State {
        val page: Int
        val editionId: String
        val generation: Int
        data class Loading(override val page: Int, override val editionId: String, override val generation: Int) : State
        data class Ready(override val page: Int, override val editionId: String, override val generation: Int, val entries: List<TafsirAyah>) : State
        data class Error(override val page: Int, override val editionId: String, override val generation: Int) : State

        /** A listener is posted to the UI thread: until this exact request arrives, show loading,
         * never another page or edition's Ready (or its Error) under the new title. */
        fun forRequest(page: Int, editionId: String, generation: Int): State =
            if (this.page == page && this.editionId == editionId && this.generation == generation) this else Loading(page, editionId, generation)
    }

    interface Listener {
        fun onTafsirChanged(state: State)
    }

    companion object {
        /** Same key as React (`rafeeq_tafsir_ed`). */
        const val KEY_EDITION = "rafeeq_tafsir_ed"

        val EDITIONS: List<TafsirEdition> = listOf(
            TafsirEdition(
                id = "ar.muyassar",
                nameKey = "التفسير الميسر",
                sourceKey = "مجمع الملك فهد لطباعة المصحف الشريف"
            ),
            TafsirEdition(
                id = "ar.jalalayn",
                nameKey = "تفسير الجلالين",
                sourceKey = "تفسير الجلالين — المحلي والسيوطي"
            )
        )

        /** Versioned key; old by-position merges are not trusted. */
        fun cacheKey(editionId: String, page: Int): String =
            eg.rafeeq.app.worship.TafsirFetch.cacheKey(editionId, page)
    }

    /** The selected edition (persisted; default ar.muyassar, as in React). */
    @Volatile private var editionOverride: TafsirEdition? = null
    var edition: TafsirEdition
        get() = editionOverride ?: runCatching { EDITIONS.firstOrNull { it.id == store.get(KEY_EDITION) } }
            .getOrNull() ?: EDITIONS[0]
        set(value) {
            editionOverride = value
            // A storage failure must not crash a click or freeze the selected edition.
            runCatching { store.set(KEY_EDITION, value.id) }
        }

    @Volatile private var state: State = State.Loading(0, "", 0)
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<Listener>()

    // Same stale-load guard as MushafReader: switching page or edition
    // while a fetch is in flight must not let the older fetch overwrite
    // the sheet with the previous page's/edition's tafsir.
    @Volatile private var loadGeneration: Int = 0

    fun snapshot(): State = state

    fun addListener(l: Listener) {
        listeners += l
        l.onTafsirChanged(snapshot())
    }

    fun removeListener(l: Listener) {
        listeners -= l
    }

    private fun emit() {
        val s = snapshot()
        listeners.forEach { try { it.onTafsirChanged(s) } catch (_: Exception) { } }
    }

    /**
     * Loads the tafsir for [page] in the current edition: cache first
     * (same key as React), network if missing. Runs on a worker thread
     * and reports through [emit], like [MushafReader.openPage].
     */
    fun load(page: Int) {
        val p = page.coerceIn(1, MushafConfig.TOTAL_PAGES)
        val ed = edition
        val generation = synchronized(this) {
            (++loadGeneration).also { state = State.Loading(p, ed.id, it) }
        }
        emit()
        Thread {
            // A failed store read, metadata lookup, or JSON parse must lead to an Error
            // (or a successful fetch), not strand the sheet in Loading forever.
            val entries = try {
                val meta = fetchPageMeta(p)?.let(MushafAyahinfo::toTextPage)
                if (meta == null || meta.page != p) null
                else {
                    val cached = runCatching { readCached(ed.id, p) }.getOrNull()
                    val validCache = cached?.let { validateCached(it, meta, p) }
                    validCache ?: fetch(ed, p, meta)?.also { if (generation == loadGeneration) writeCached(ed.id, p, it) }
                }
            } catch (_: Exception) {
                null
            }
            val published = synchronized(this) {
                if (generation != loadGeneration) false else {
                    state = if (entries != null) State.Ready(p, ed.id, generation, entries) else State.Error(p, ed.id, generation)
                    true
                }
            }
            if (published) emit()
        }.start()
    }

    private fun validateCached(entries: List<TafsirAyah>, meta: eg.rafeeq.app.worship.MushafPage, page: Int): List<TafsirAyah>? =
        eg.rafeeq.app.worship.TafsirFetch.validate(entries.map {
            eg.rafeeq.app.worship.TafsirItem(it.numberInSurah, it.sura, it.surahNameAr, it.uthmaniText, it.tafsirText)
        }, meta, page).map { TafsirAyah(it.sura, it.n, it.surahName, it.uthmani, it.tafsir) }.ifEmpty { null }

    /** Tafsir endpoint for [page] in [edition] (AlQuran Cloud). */
    fun tafsirPageUrl(edition: TafsirEdition, page: Int): String =
        "${MushafConfig.QURAN_API_BASE}/page/$page/${edition.id}"

    private fun fetch(edition: TafsirEdition, page: Int, meta: eg.rafeeq.app.worship.MushafPage): List<TafsirAyah>? {
        return try {
            val res = http.get(tafsirPageUrl(edition, page), timeoutMs = 15_000)
            if (res.status !in 200..299) return null
            val body = res.stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: return null
            parseTafsirResponse(page, body, meta, edition.id)
        } catch (_: Exception) {
            null
        }
    }

    /** Identity-based merge shared with the text-only reader. */
    fun parseTafsirResponse(page: Int, json: String): List<TafsirAyah>? {
        val meta = try { fetchPageMeta(page)?.let(MushafAyahinfo::toTextPage) } catch (_: Exception) { null }
        return meta?.let { parseTafsirResponse(page, json, it, edition.id) }
    }

    private fun parseTafsirResponse(page: Int, json: String, meta: eg.rafeeq.app.worship.MushafPage, editionId: String): List<TafsirAyah>? {
        val body = try { org.json.JSONObject(json) } catch (_: Exception) { return null }
        return eg.rafeeq.app.worship.TafsirFetch.merge(body, meta, page, editionId).map {
            TafsirAyah(it.sura, it.n, it.surahName, it.uthmani, it.tafsir)
        }.ifEmpty { null }
    }

    // ---- Cache (merged JSON, same key + shape as React) ----------------------

    private fun readCached(editionId: String, page: Int): List<TafsirAyah>? {
        val raw = store.get(cacheKey(editionId, page)) ?: return null
        return parseCached(raw)
    }

    private fun writeCached(editionId: String, page: Int, entries: List<TafsirAyah>) {
        try {
            store.set(cacheKey(editionId, page), serialize(entries))
        } catch (_: Exception) {
            // Cache failure must never fail the read.
        }
    }

    /** Parses the cached merged array: [{n, sura, surahName, uthmani, tafsir}]. */
    fun parseCached(json: String): List<TafsirAyah>? = try {
        val rows = org.json.JSONArray(json)
        val entries = (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            val n = row.optInt("n", 0)
            val sura = row.optInt("sura", 0)
            val tafsir = row.optString("tafsir")
            require(n > 0 && sura in 1..114 && tafsir.isNotBlank())
            TafsirAyah(sura, n, row.optString("surahName"), row.optString("uthmani"), tafsir)
        }
        entries.takeIf { it.isNotEmpty() && it.distinctBy { row -> row.sura to row.numberInSurah }.size == it.size }
    } catch (_: Exception) { null }

    private fun serialize(entries: List<TafsirAyah>): String {
        val sb = StringBuilder()
        sb.append('[')
        entries.forEachIndexed { idx, e ->
            if (idx > 0) sb.append(',')
            sb.append("{\"n\":").append(e.numberInSurah)
                .append(",\"sura\":").append(e.sura)
                .append(",\"surahName\":").append(escapeJsonString(e.surahNameAr))
                .append(",\"uthmani\":").append(escapeJsonString(e.uthmaniText))
                .append(",\"tafsir\":").append(escapeJsonString(e.tafsirText))
                .append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    private fun escapeJsonString(s: String): String {
        val sb = StringBuilder(s.length + 2)
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> {
                    if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    // ---- Minimal JSON scans (same style as MushafAyahinfo) -------------------

    /**
     * Splits the top-level objects of the array found after [arrayKey]
     * (or of the first array in [json] when [arrayKey] is null),
     * honouring strings and nesting. Returns raw object substrings.
     */
    private fun splitArrayObjects(json: String, arrayKey: String?): List<String> {
        val keyAt = if (arrayKey == null) 0 else json.indexOf(arrayKey)
        if (keyAt < 0) return emptyList()
        val open = json.indexOf('[', keyAt)
        if (open < 0) return emptyList()
        val out = mutableListOf<String>()
        var depth = 0
        var objStart = -1
        var inString = false
        var escaped = false
        var i = open
        while (i < json.length) {
            val c = json[i]
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') inString = false
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> {
                        if (depth == 0) objStart = i
                        depth++
                    }
                    '}' -> {
                        depth--
                        if (depth == 0 && objStart >= 0) {
                            out.add(json.substring(objStart, i + 1))
                            objStart = -1
                        }
                    }
                    ']' -> if (depth == 0) break
                }
            }
            i++
        }
        return out
    }

    private fun intField(obj: String, key: String, after: Int = 0): Int? {
        val at = obj.indexOf(key, after)
        if (at < 0) return null
        val colon = obj.indexOf(':', at + key.length)
        if (colon < 0) return null
        var i = colon + 1
        while (i < obj.length && obj[i].isWhitespace()) i++
        val start = i
        if (i < obj.length && (obj[i] == '-' || obj[i] == '+')) i++
        while (i < obj.length && obj[i].isDigit()) i++
        if (i == start) return null
        return obj.substring(start, i).toIntOrNull()
    }

    private fun stringField(obj: String, key: String, after: Int = 0): String? {
        val at = obj.indexOf(key, after)
        if (at < 0) return null
        val colon = obj.indexOf(':', at + key.length)
        if (colon < 0) return null
        var i = colon + 1
        while (i < obj.length && obj[i].isWhitespace()) i++
        if (i >= obj.length || obj[i] != '"') return null
        i++
        val sb = StringBuilder()
        while (i < obj.length) {
            val c = obj[i]
            if (c == '\\' && i + 1 < obj.length) {
                when (obj[i + 1]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        val hex = obj.substring(i + 2, minOf(i + 6, obj.length))
                        sb.append(hex.toIntOrNull(16)?.toChar() ?: '?')
                        i += 4
                    }
                    else -> sb.append(obj[i + 1])
                }
                i += 2
            } else if (c == '"') {
                return sb.toString()
            } else {
                sb.append(c)
                i++
            }
        }
        return null
    }
}
