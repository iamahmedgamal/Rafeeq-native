package eg.rafeeq.app.mushaf

import android.database.sqlite.SQLiteDatabase

/**
 * Ayah coordinates: the data that makes tap/long-press on an ayah and
 * word highlighting possible. The page image alone cannot do it — the
 * coordinates live in a separate ayahinfo database.
 *
 * Table shapes the [SqliteAyahinfoStore] below queries (verbatim from
 * the reference app's DEX SQL, see
 * ~/workspace/rafeeq-review/apk-quran/quran-apk-analysis.md §a):
 *  - ayah_glyphs:     page, line, sura, ayah, glyph_position, left, right, glyph_type ('word')
 *  - ayah_highlights: page, sura, ayah, line, left, right
 *  - ayah_markers:    page, sura, ayah, line, code_point, center_x, center_y
 *  - sura_headers:    page, sura, line, center_x, center_y
 *
 * REAL ARCHIVE DB SCHEMA — MISMATCH (determined 2026-12-10 by fetching
 * the DB's byte range from the pages archive, inflating it and opening
 * it with SQLite: CRC32 ok, SQLite magic ok). The real
 * `databases/ayahinfo_1280.db` has exactly ONE table:
 *  - glyphs: glyph_id INT, page_number INT, line_number INT,
 *    sura_number INT, ayah_number INT, position INT, min_x INT,
 *    max_x INT, min_y INT, max_y INT — 88,246 rows, all 604 pages,
 *    x in [23, 1256], y in [28, 2031] (i.e. 1280x2071 image px),
 *    6,236 distinct (page, sura, ayah); indexes sura_ayah_idx,
 *    page_idx. No other tables, no views.
 * NONE of the four tables above exists in the real DB, and no column
 * is named page/sura/ayah/left/right/glyph_position/glyph_type.
 * Consequence: [SqliteAyahinfoStore] pointed at the real DB would
 * return empty lists for everything (each rawQuery throws on the
 * missing table and is caught -> emptyList). Do NOT flip the flag
 * below until a `glyphs`-table adapter is written — the mapping is
 * spelled out in the comment on [ayahinfoBlocked], and no data is
 * faked or re-shaped in the meantime. The `glyphs` table is strictly
 * richer than the expected schema (full per-glyph boxes incl. min_y /
 * max_y), so the adapter is a query rewrite, not new data.
 * NOTE: the expected four-table schema came from the reference Quran
 * APK's own database (DEX SQL), not from quran.com — the quran.com
 * ayahinfo DB simply has a different, single-table schema.
 *
 * LIVE STATE (2026-12-10): the ayahinfo DB EXISTS and is fetchable —
 * it lives inside the pages archive (`databases/ayahinfo_1280.db`,
 * fetched by [MushafArchive.fetchAyahinfoDb] with CRC + SQLite-magic
 * verification). What is BLOCKED is using it: its schema is a single
 * `glyphs` table (see above), not the four tables
 * [SqliteAyahinfoStore] queries — so tap-on-image ayah highlights and
 * word-by-word highlighting are still BLOCKED, on schema, not on
 * availability. [downloadDb] still returns [DbDownload.Unverified]
 * without a network call (flag path, see [ayahinfoBlocked]), and the
 * module ships with the AlQuran Cloud fallback ([AyahListFallback]).
 *
 * BLOCKED — schema, 2026-12-10 (supersedes the 2026-12-09 "not
 * available anywhere" note: the DB was in the archive all along, which
 * contradicts Instinct's "ayahinfo is not with them" — the archive
 * itself carries it). Until a `glyphs` adapter exists, the reader must
 * be fully usable WITHOUT the DB (see the design rule below), and any UI
 * that offers tap-on-image highlighting must stay hidden/disabled: the
 * hit-test path ([AyahinfoStore.hitTest]) can only answer when a DB file
 * is actually on disk AND the store can read its schema, and neither is
 * true today.
 *
 * Design rule, matching Phase 1 (Worship.jsx: "the image view gets its own
 * explicit button" because "the ayahinfo coordinate DB is not downloadable
 * from a verified URL"): the reader must be fully usable WITHOUT the DB.
 * With the DB, an ayah is a tap target on the image and highlights follow
 * the words. Without it, the same actions exist as a list: the page's
 * ayahs in order, long-press an ayah row to play from it, and the
 * "play from the start of this page" button. The DB upgrades precision;
 * it never gates the feature.
 */
object MushafAyahinfo {

    /**
     * BLOCKED ON SCHEMA (2026-12-10): the DB bytes are fetchable from the
     * pages archive ([MushafArchive.fetchAyahinfoDb]), but the DB's schema
     * is a single `glyphs` table while [SqliteAyahinfoStore] queries four
     * tables that do not exist in it (`ayah_highlights`, `ayah_glyphs`,
     * `ayah_markers`, `sura_headers` — see the file doc for the exact
     * real columns). While this is true, [downloadDb] refuses to run
     * and the tap-highlight path has no usable data source. Deliberately
     * a plain `val`, not a `const`, so the disabled probe body below stays
     * compilable, reachable code rather than flagged dead code.
     *
     * DO NOT flip this to false by only fetching the DB: the store would
     * silently return empty lists. Flip it only together with a
     * `glyphs`-table adapter for [SqliteAyahinfoStore] (or a new store
     * over the real schema) AND a fetch via [MushafArchive.fetchAyahinfoDb]
     * into `ayahinfoFile(ARCHIVE_IMAGE_WIDTH)` (1280 — the DB's native
     * width; the current wiring builds the store over 1260, see
     * [MushafWiring]). The adapter mapping, verified against the real
     * rows (88,246 glyphs, all 604 pages):
     *  - highlightsForPage: GROUP BY (sura_number, ayah_number,
     *    line_number) over `glyphs` WHERE page_number = ?;
     *    LineBox(line = line_number, left = MIN(min_x),
     *    right = MAX(max_x)).
     *  - glyphsForPage: SELECT sura_number, ayah_number, line_number,
     *    position, min_x, max_x WHERE page_number = ? ORDER BY
     *    sura_number, ayah_number, position; AyahGlyph.left = min_x,
     *    right = max_x (min_y/max_y available for a tighter hit-test).
     *  - hitTest: a point is inside an ayah when min_x <= x <= max_x
     *    AND min_y <= y <= max_y for one of its glyphs — strictly
     *    better than the current horizontal-only test, because the real
     *    table carries the vertical span too.
     *  - No equivalent of `ayah_markers` / `sura_headers` exists in
     *    this DB: any feature reading those tables stays unavailable
     *    (nothing to adapt from — do not invent rows for them).
     */
    private val ayahinfoBlocked: Boolean = true

    /** One ayah's highlight boxes on a page, in image-pixel coordinates. */
    data class AyahHighlight(
        val sura: Int,
        val ayah: Int,
        /** Boxes per line the ayah spans: (left, right) in image px, line number. */
        val lines: List<LineBox>
    ) {
        data class LineBox(val line: Int, val left: Float, val right: Float)
    }

    /** One glyph (word) box, for word-by-word highlighting during playback. */
    data class AyahGlyph(
        val sura: Int,
        val ayah: Int,
        val line: Int,
        val position: Int,
        val left: Float,
        val right: Float
    )

    /** Hit-test result: which ayah (if any) sits at a point on the page image. */
    data class AyahHit(val sura: Int, val ayah: Int)

    /** Store interface; [SqliteAyahinfoStore] is the production implementation. */
    interface AyahinfoStore {
        fun isAvailable(): Boolean
        fun highlightsForPage(page: Int): List<AyahHighlight>
        fun glyphsForPage(page: Int): List<AyahGlyph>
        fun hitTest(page: Int, xPx: Float, yPx: Float): AyahHit?
    }

    /**
     * SQLite implementation over a downloaded ayahinfo_*.db file, opened
     * read-only. Uses android.database.sqlite directly — no Room, no new
     * dependency. Coordinates are stored per image width, so the store is
     * bound to the width the DB was built for; the caller must pass the
     * matching image width when converting to screen coordinates.
     *
     * NOTE (BLOCKED ON SCHEMA, 2026-12-10): this class is inert today
     * for two stacked reasons — no DB file can be downloaded through
     * [downloadDb], AND the real archive DB's schema (single `glyphs`
     * table) does not contain the four tables queried here, so even a
     * downloaded file would yield empty lists (missing-table exceptions
     * are caught per query and return emptyList). It is kept intact for
     * the day a `glyphs` adapter is written (mapping in the comment on
     * [ayahinfoBlocked]); do not wire it into the reader UI until then.
     * Callers must use [NoAyahinfoStore] and the [AyahListFallback] below.
     */
    class SqliteAyahinfoStore(private val dbFile: java.io.File) : AyahinfoStore {
        private fun open(): SQLiteDatabase? = try {
            if (!dbFile.isFile) null
            else SQLiteDatabase.openDatabase(
                dbFile.path, null, SQLiteDatabase.OPEN_READONLY
            )
        } catch (_: Exception) {
            null
        }

        override fun isAvailable(): Boolean = dbFile.isFile && dbFile.length() > 0

        override fun highlightsForPage(page: Int): List<AyahHighlight> {
            val db = open() ?: return emptyList()
            try {
                db.rawQuery(
                    "SELECT sura, ayah, line, left, right FROM ayah_highlights " +
                        "WHERE page = ? ORDER BY sura, ayah, line",
                    arrayOf(page.toString())
                ).use { c ->
                    val grouped = linkedMapOf<Pair<Int, Int>, MutableList<AyahHighlight.LineBox>>()
                    while (c.moveToNext()) {
                        val key = c.getInt(0) to c.getInt(1)
                        grouped.getOrPut(key) { mutableListOf() } +=
                            AyahHighlight.LineBox(
                                line = c.getInt(2),
                                left = c.getFloat(3),
                                right = c.getFloat(4)
                            )
                    }
                    return grouped.map { (key, lines) ->
                        AyahHighlight(sura = key.first, ayah = key.second, lines = lines)
                    }
                }
            } catch (_: Exception) {
                return emptyList()
            } finally {
                try { db.close() } catch (_: Exception) { }
            }
        }

        override fun glyphsForPage(page: Int): List<AyahGlyph> {
            val db = open() ?: return emptyList()
            try {
                db.rawQuery(
                    "SELECT sura, ayah, line, glyph_position, left, right FROM ayah_glyphs " +
                        "WHERE page = ? AND glyph_type = 'word' ORDER BY sura, ayah, glyph_position",
                    arrayOf(page.toString())
                ).use { c ->
                    val out = mutableListOf<AyahGlyph>()
                    while (c.moveToNext()) {
                        out += AyahGlyph(
                            sura = c.getInt(0), ayah = c.getInt(1), line = c.getInt(2),
                            position = c.getInt(3), left = c.getFloat(4), right = c.getFloat(5)
                        )
                    }
                    return out
                }
            } catch (_: Exception) {
                return emptyList()
            } finally {
                try { db.close() } catch (_: Exception) { }
            }
        }

        override fun hitTest(page: Int, xPx: Float, yPx: Float): AyahHit? {
            // A point is inside an ayah when it falls between the left/right
            // of one of its highlight lines. Line (vertical) is not filtered
            // here: highlight rows carry no top/bottom, so the tightest
            // correct test with this schema is the horizontal span; the
            // caller narrows by line using glyphs when word precision exists.
            val hits = highlightsForPage(page)
            for (h in hits) {
                for (line in h.lines) {
                    if (xPx >= line.left && xPx <= line.right) {
                        return AyahHit(sura = h.sura, ayah = h.ayah)
                    }
                }
            }
            return null
        }
    }

    /** A store that is never available — used until a DB URL verifies. */
    class NoAyahinfoStore : AyahinfoStore {
        override fun isAvailable(): Boolean = false
        override fun highlightsForPage(page: Int): List<AyahHighlight> = emptyList()
        override fun glyphsForPage(page: Int): List<AyahGlyph> = emptyList()
        override fun hitTest(page: Int, xPx: Float, yPx: Float): AyahHit? = null
    }

    /**
     * Downloads the ayahinfo DB for [width] — but ONLY after a probe proves
     * a candidate: HEAD/GET must return 2xx with a SQLite magic header.
     * Today every candidate 404s, so this returns [DbDownload.Unverified]
     * and downloads nothing. To switch on a verified URL later, add its
     * pattern to [MushafConfig.ayahinfoCandidates] — one line — and this
     * function enables itself.
     *
     * BLOCKED ON SCHEMA (2026-12-10): the DB is fetchable from the pages
     * archive ([MushafArchive.fetchAyahinfoDb] — same byte-range +
     * inflate pipeline, CRC + SQLite magic verified), but its schema is
     * a single `glyphs` table, not the four tables [SqliteAyahinfoStore]
     * queries (see the file doc for the exact mismatch). So this function
     * still returns [DbDownload.Unverified] immediately, WITHOUT a network
     * call — fetching the bytes today would only land a file the store
     * cannot read. The probe body below is retained (disabled by
     * [ayahinfoBlocked]) so the per-URL download path can be restored
     * the day it is needed; the archive route does NOT go through this
     * function — it goes through [MushafArchive.fetchAyahinfoDb], and
     * both routes stay closed until the `glyphs` adapter exists.
     */
    fun downloadDb(http: MushafHttp, store: MushafFileStore, width: Int): DbDownload {
        val candidates = MushafConfig.ayahinfoCandidates(width)
        if (ayahinfoBlocked) {
            // BLOCKED ON SCHEMA (2026-12-10): the DB bytes are fetchable
            // from the pages archive, but its single-`glyphs`-table schema
            // is not what SqliteAyahinfoStore queries (see the file doc).
            // Return Unverified without touching the network — the
            // candidates are known-dead 404s, and a download attempt
            // would only waste a request and pretend the feature is near.
            return DbDownload.Unverified(candidates)
        }
        for (url in candidates) {
            try {
                val res = http.get(url, rangeStart = 0, rangeEnd = 15, timeoutMs = 10_000)
                val stream = res.stream ?: continue
                val head = ByteArray(16)
                var read = 0
                try {
                    while (read < 16) {
                        val n = stream.read(head, read, 16 - read)
                        if (n < 0) break
                        read += n
                    }
                } finally {
                    try { stream.close() } catch (_: Exception) { }
                }
                if (res.status in 200..299 && MushafHttpClient.isSqliteMagic(head)) {
                    // Verified header: download the full file, then re-check
                    // the magic on disk before trusting it.
                    val target = store.ayahinfoFile(width)
                    val full = http.get(url, timeoutMs = 60_000)
                    val fullStream = full.stream ?: continue
                    try {
                        target.parentFile?.mkdirs()
                        val tmp = java.io.File(target.parentFile, "${target.name}.tmp")
                        fullStream.use { input ->
                            java.io.FileOutputStream(tmp).use { out -> input.copyTo(out) }
                        }
                        if (!tmp.renameTo(target)) {
                            tmp.delete()
                            continue
                        }
                    } finally {
                        try { fullStream.close() } catch (_: Exception) { }
                    }
                    return if (SqliteAyahinfoStore(target).isAvailable()) {
                        DbDownload.Downloaded(url, target)
                    } else {
                        target.delete()
                        DbDownload.Corrupt(url)
                    }
                }
            } catch (_: Exception) {
                continue
            }
        }
        return DbDownload.Unverified(candidates)
    }

    sealed interface DbDownload {
        data class Downloaded(val url: String, val file: java.io.File) : DbDownload
        data class Unverified(val attempted: List<String>) : DbDownload
        data class Corrupt(val url: String) : DbDownload
    }

    /**
     * The no-coordinates fallback (the mode the app ships in today).
     * AlQuran Cloud page API — verified live 2026-12-09 (200, code 200,
     * 7 ayahs for page 1) — gives the page's ayahs in order with surah
     * numbers and text. That is enough for: the ayah list, "play from this
     * ayah" (long-press a row), and following playback ayah by ayah. It
     * cannot do tap-on-image or word highlighting — those wait for the DB.
     * The JSON parsing here is intentionally dependency-free (no Moshi /
     * Gson / kotlinx-serialization added): the response shape is tiny and
     * fixed, and a hand-rolled parse keeps the module at zero new deps.
     * If the app already has a JSON library, replace [parsePageAyahs]
     * with it — the [PageAyah] model is the contract, not the parser.
     */
    data class PageAyah(
        val numberInSurah: Int,
        val sura: Int,
        val surahNameAr: String,
        val globalNumber: Int,
        val text: String
    )

    data class PageMeta(
        val page: Int,
        val juz: Int,
        val firstSurah: Int,
        val firstSurahNameAr: String,
        val ayahs: List<PageAyah>
    )

    fun fetchPageMeta(http: MushafHttp, page: Int): PageMeta? {
        return try {
            val res = http.get(MushafConfig.quranPageApiUrl(page), timeoutMs = 15_000)
            if (res.status !in 200..299) return null
            val body = res.stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: return null
            parsePageAyahs(page, body)
        } catch (_: Exception) {
            null
        }
    }

    /** Minimal parser for the AlQuran Cloud page response (see class doc). */
    fun parsePageAyahs(page: Int, json: String): PageMeta? {
        // The response nests ayahs under data.ayahs; each ayah carries
        // numberInSurah, number, text, and surah{number,name}. Pull the
        // fields with small targeted scans instead of a full JSON parser.
        if (!json.contains("\"code\":200") && !json.contains("\"code\": 200")) return null
        val ayahObjs = splitTopLevelObjects(json, "\"ayahs\"")
        val ayahs = ayahObjs.mapNotNull { obj ->
            val n = intField(obj, "numberInSurah") ?: return@mapNotNull null
            val global = intField(obj, "\"number\"") ?: 0
            val sura = intField(obj, "\"number\"", after = obj.indexOf("\"surah\""))
                ?: MushafConfig.surahForPage(page)
            val name = stringField(obj, "\"name\"", after = obj.indexOf("\"surah\"")) ?: ""
            val text = stringField(obj, "\"text\"") ?: ""
            PageAyah(
                numberInSurah = n, sura = sura,
                surahNameAr = name, globalNumber = global, text = text
            )
        }
        if (ayahs.isEmpty()) return null
        val first = ayahs.first()
        return PageMeta(
            page = page,
            juz = first.let { MushafConfig.juzForPage(page) },
            firstSurah = first.sura,
            firstSurahNameAr = first.surahNameAr,
            ayahs = ayahs
        )
    }

    private fun splitTopLevelObjects(json: String, arrayKey: String): List<String> {
        val start = json.indexOf(arrayKey)
        if (start < 0) return emptyList()
        val open = json.indexOf('[', start)
        if (open < 0) return emptyList()
        val out = mutableListOf<String>()
        var depth = 0
        var objStart = -1
        var i = open
        while (i < json.length) {
            when (json[i]) {
                '{' -> {
                    if (depth == 0) objStart = i
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && objStart >= 0) {
                        out += json.substring(objStart, i + 1)
                        objStart = -1
                    }
                }
                ']' -> if (depth == 0) break
            }
            i++
        }
        return out
    }

    private fun intField(obj: String, key: String, after: Int = 0): Int? {
        val idx = obj.indexOf(key, after.coerceAtLeast(0))
        if (idx < 0) return null
        val colon = obj.indexOf(':', idx + key.length)
        if (colon < 0) return null
        val num = obj.substring(colon + 1).trimStart()
            .takeWhile { it.isDigit() || it == '-' }
        return num.toIntOrNull()
    }

    private fun stringField(obj: String, key: String, after: Int = 0): String? {
        val idx = obj.indexOf(key, after.coerceAtLeast(0))
        if (idx < 0) return null
        val colon = obj.indexOf(':', idx + key.length)
        if (colon < 0) return null
        val quote = obj.indexOf('"', colon + 1)
        if (quote < 0) return null
        val end = obj.indexOf('"', quote + 1)
        if (end < 0) return null
        return obj.substring(quote + 1, end)
    }
}
