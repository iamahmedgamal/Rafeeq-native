package eg.rafeeq.app.mushaf

import android.database.sqlite.SQLiteDatabase

/**
 * Ayah coordinates: the data that makes tap/long-press on an ayah and
 * word highlighting possible. The page image alone cannot do it — the
 * coordinates live in a separate ayahinfo database.
 *
 * Table shapes the [SqliteAyahinfoStore] USED to query (verbatim
 * from the reference app's DEX SQL, see
 * ~/workspace/rafeeq-review/apk-quran/quran-apk-analysis.md §a) —
 * superseded 2026-12-10 by the real single-table schema below:
 *  - ayah_glyphs:     page, line, sura, ayah, glyph_position, left, right, glyph_type ('word')
 *  - ayah_highlights: page, sura, ayah, line, left, right
 *  - ayah_markers:    page, sura, ayah, line, code_point, center_x, center_y
 *  - sura_headers:    page, sura, line, center_x, center_y
 *
 * REAL ARCHIVE DB SCHEMA (determined 2026-12-10 by fetching the
 * DB's byte range from the pages archive, inflating it and opening
 * it with SQLite: CRC32 ok, SQLite magic ok; re-verified 2026-12-10
 * by the adapter author with the same fetch). The real
 * `databases/ayahinfo_1280.db` has exactly ONE table:
 *  - glyphs: glyph_id INT, page_number INT, line_number INT,
 *    sura_number INT, ayah_number INT, position INT, min_x INT,
 *    max_x INT, min_y INT, max_y INT — 88,246 rows, all 604 pages,
 *    x in [23, 1256], y in [28, 2031] (i.e. 1280x2071 image px),
 *    6,236 distinct (page, sura, ayah); indexes sura_ayah_idx,
 *    page_idx. No other tables, no views.
 * NONE of the four tables listed above exists in the real DB, and no
 * column is named page/sura/ayah/left/right/glyph_position/glyph_type.
 * The `glyphs` table is strictly richer than the expected schema
 * (full per-glyph boxes incl. min_y / max_y), so the adapter below is
 * a query rewrite, not new data — see [SqliteAyahinfoStore].
 *
 * ADAPTED 2026-12-10: [SqliteAyahinfoStore] now queries the real
 * `glyphs` table (highlights via GROUP BY + MIN/MAX, glyphs via
 * SELECT, hit-test on the glyph boxes incl. the vertical span). The
 * DB is fetched from the pages archive by
 * [MushafArchive.fetchAyahinfoDb] into `ayahinfoFile(1280)` — see
 * [MushafWiring] — and [ayahinfoBlocked] is false. Tap-on-image ayah
 * highlights and word-by-word highlighting are live whenever the
 * file is on disk; without it the reader still works from the ayah
 * list ([AyahListFallback]).
 *
 * QUIRK FOUND IN THE REAL ROWS (2026-12-10, verified against the
 * fetched DB): 2,678 glyphs have min_x > max_x (by 1–38 px; never
 * min_y > max_y, no NULLs anywhere, no sura/ayah 0 rows). They are
 * narrow glyphs whose x edges are recorded inverted, not bad rows —
 * 2,438 (page, sura, ayah, line) groups consist of a single such
 * glyph. The adapter therefore reads every box through
 * MIN(min_x, max_x) / MAX(min_x, max_x) (and the same for y), so a
 * degenerate row still yields a correct box instead of left > right.
 * `position` is unique per (page, sura, ayah) across lines (it
 * continues across a line break, never restarts), so glyphs order by
 * sura, ayah, position is reading order; 4,700 ayahs span more than
 * one line. Neighbouring word boxes on a line overlap slightly in x
 * (2,589 adjacent pairs), so [AyahinfoStore.hitTest] breaks ties by
 * nearest glyph centre.
 *
 * NO EQUIVALENT — NOT INVENTED: `ayah_markers` / `sura_headers`
 * have no counterpart in the real DB, and no code path in the app
 * ever read those two tables (the store interface exposes no
 * marker/header query — only highlights, glyphs and hit-test), so
 * nothing is stubbed or faked for them. A feature that needs
 * markers or surah-header coordinates stays unavailable until a
 * source for them exists.
 *
 * NOTE: the expected four-table schema came from the reference Quran
 * APK's own database (DEX SQL), not from quran.com — the quran.com
 * ayahinfo DB simply has a different, single-table schema.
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
     * UNBLOCKED 2026-12-10, together with the `glyphs`-table adapter
     * in [SqliteAyahinfoStore] and the archive fetch wired in
     * [MushafWiring] ([MushafArchive.fetchAyahinfoDb] into
     * `ayahinfoFile(ARCHIVE_IMAGE_WIDTH)` = 1280, the DB's native
     * width). History: true while the store queried four tables that
     * do not exist in the real DB (see the file doc) — flipping it
     * then would have silently returned empty lists. The flag gates
     * only the per-URL probe path in [downloadDb]: that path is now a
     * fallback for a directly-hosted DB, and its candidates are still
     * known-dead 404s, so it still returns [DbDownload.Unverified]
     * in practice; the canonical fetch is the archive route, which
     * does NOT go through this flag. Deliberately a plain `val`, not
     * a `const`, so the probe body below stays compilable, reachable
     * code rather than flagged dead code.
     */
    private val ayahinfoBlocked: Boolean = false

    /** One ayah's highlight boxes on a page, in image-pixel coordinates. */
    data class AyahHighlight(
        val sura: Int,
        val ayah: Int,
        /** Boxes per line the ayah spans: (left, right) in image px, line number. */
        val lines: List<LineBox>
    ) {
        /**
         * One line's span on the page, in the ayahinfo image's own pixels (1280 x 2071).
         *
         * [top] and [bottom] are the line's vertical extent, from the same glyphs' min_y/max_y (Claude's review, item
         * 6). They default to 0 so a box built without them cannot be mistaken for a drawable one: the highlight
         * layer treats bottom <= top as "no extent" and draws nothing rather than a rectangle in the wrong place.
         */
        data class LineBox(val line: Int, val left: Float, val right: Float, val top: Float = 0f, val bottom: Float = 0f)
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
     * ADAPTER (2026-12-10): the real archive DB has exactly one table,
     * `glyphs` (glyph_id, page_number, line_number, sura_number,
     * ayah_number, position, min_x, max_x, min_y, max_y) — see the file
     * doc. The queries below are written against that table:
     *  - highlightsForPage: GROUP BY (sura_number, ayah_number,
     *    line_number) over `glyphs` WHERE page_number = ?;
     *    LineBox(line = line_number, left = MIN(min_x),
     *    right = MAX(max_x)).
     *  - glyphsForPage: SELECT sura_number, ayah_number, line_number,
     *    position, min_x, max_x WHERE page_number = ? ORDER BY
     *    sura_number, ayah_number, position; AyahGlyph.left = min_x,
     *    right = max_x. `position` runs across a line break, so this
     *    is reading order. min_y/max_y are in the table and are used
     *    by [hitTest]; [AyahGlyph] keeps its left/right shape, and a
     *    future word overlay can read the vertical span from the
     *    table when it needs it.
     *  - hitTest: a point is inside an ayah when it falls inside one
     *    of its glyph boxes — min_x <= x <= max_x AND
     *    min_y <= y <= max_y — strictly better than the old
     *    horizontal-only test, because the real table carries the
     *    vertical span too. Neighbouring word boxes overlap slightly,
     *    so ties go to the nearest glyph centre; a tap in a gap
     *    between words on a line falls back to that line's box.
     * Every box is read through MIN(min_x, max_x) / MAX(min_x,
     * max_x) (and the same for y): 2,678 real rows have min_x >
     * max_x by 1–38 px (see the file doc) and would otherwise yield
     * a left > right box.
     * `ayah_markers` / `sura_headers` have NO equivalent in this DB
     * and no query here pretends otherwise — nothing is invented for
     * them, and no code path reads them (the store interface never
     * exposed a marker/header query).
     *
     * [isAvailable] also checks the `glyphs` table exists, so a stray
     * file (e.g. a DB of another schema) never reports available.
     * Callers must still use [NoAyahinfoStore] / [AyahListFallback]
     * when no file is on disk — the reader is fully usable without
     * the DB; the DB only upgrades precision.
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

        /** The file is on disk, non-empty, and holds the `glyphs` table. */
        override fun isAvailable(): Boolean {
            if (!dbFile.isFile || dbFile.length() <= 0) return false
            val db = open() ?: return false
            try {
                db.rawQuery(
                    "SELECT COUNT(*) FROM sqlite_master " +
                        "WHERE type = 'table' AND name = 'glyphs'",
                    null
                ).use { c ->
                    return c.moveToFirst() && c.getInt(0) > 0
                }
            } catch (_: Exception) {
                return false
            } finally {
                try { db.close() } catch (_: Exception) { }
            }
        }

        override fun highlightsForPage(page: Int): List<AyahHighlight> {
            val db = open() ?: return emptyList()
            try {
                // One box per (ayah, line): the glyphs' horizontal span.
                // MIN/MAX of the normalised edges — see the class doc for
                // why min_x/max_x are not read raw (2,678 inverted rows).
                db.rawQuery(
                    "SELECT sura_number, ayah_number, line_number, " +
                        "MIN(MIN(min_x, max_x)), MAX(MAX(min_x, max_x)), " +
                        "MIN(MIN(min_y, max_y)), MAX(MAX(min_y, max_y)) " +
                        "FROM glyphs WHERE page_number = ? " +
                        "GROUP BY sura_number, ayah_number, line_number " +
                        "ORDER BY sura_number, ayah_number, line_number",
                    arrayOf(page.toString())
                ).use { c ->
                    val grouped = linkedMapOf<Pair<Int, Int>, MutableList<AyahHighlight.LineBox>>()
                    while (c.moveToNext()) {
                        val key = c.getInt(0) to c.getInt(1)
                        grouped.getOrPut(key) { mutableListOf() } +=
                            AyahHighlight.LineBox(
                                line = c.getInt(2),
                                left = c.getFloat(3),
                                right = c.getFloat(4),
                                top = c.getFloat(5),
                                bottom = c.getFloat(6)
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
                    "SELECT sura_number, ayah_number, line_number, position, " +
                        "MIN(min_x, max_x), MAX(min_x, max_x) " +
                        "FROM glyphs WHERE page_number = ? " +
                        "ORDER BY sura_number, ayah_number, position",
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
            // Stage 1 — glyph boxes: the point is inside an ayah when it
            // falls inside one of its glyphs (horizontal AND vertical
            // span). Boxes are normalised first (see the class doc);
            // neighbouring word boxes overlap slightly, so when the
            // point sits in more than one glyph the nearest glyph
            // centre wins — that is the word the finger is actually on,
            // including at an ayah boundary mid-line.
            val db = open() ?: return null
            try {
                db.rawQuery(
                    "SELECT sura_number, ayah_number, " +
                        "MIN(min_x, max_x), MAX(min_x, max_x), " +
                        "MIN(min_y, max_y), MAX(min_y, max_y) " +
                        "FROM glyphs WHERE page_number = ? " +
                        "AND MIN(min_x, max_x) <= ? AND MAX(min_x, max_x) >= ? " +
                        "AND MIN(min_y, max_y) <= ? AND MAX(min_y, max_y) >= ?",
                    arrayOf(
                        page.toString(), xPx.toString(), xPx.toString(),
                        yPx.toString(), yPx.toString()
                    )
                ).use { c ->
                    var best: AyahHit? = null
                    var bestDist = Float.MAX_VALUE
                    while (c.moveToNext()) {
                        val dx = (c.getFloat(2) + c.getFloat(3)) / 2f - xPx
                        val dy = (c.getFloat(4) + c.getFloat(5)) / 2f - yPx
                        val d = dx * dx + dy * dy
                        if (d < bestDist) {
                            bestDist = d
                            best = AyahHit(sura = c.getInt(0), ayah = c.getInt(1))
                        }
                    }
                    if (best != null) return best
                }
                // Stage 2 — line boxes: a tap in a gap between words on
                // a line is still a tap on that line's ayah. The line's
                // box is its glyphs' full span (horizontal + vertical),
                // grouped the same way as highlightsForPage; nearest
                // centre wins again. Without this stage, taps landing
                // between words would miss where the old highlight-based
                // test used to hit.
                db.rawQuery(
                    "SELECT sura_number, ayah_number, " +
                        "MIN(MIN(min_x, max_x)), MAX(MAX(min_x, max_x)), " +
                        "MIN(MIN(min_y, max_y)), MAX(MAX(min_y, max_y)) " +
                        "FROM glyphs WHERE page_number = ? " +
                        "GROUP BY sura_number, ayah_number, line_number " +
                        "HAVING MIN(MIN(min_x, max_x)) <= ? " +
                        "AND MAX(MAX(min_x, max_x)) >= ? " +
                        "AND MIN(MIN(min_y, max_y)) <= ? " +
                        "AND MAX(MAX(min_y, max_y)) >= ?",
                    arrayOf(
                        page.toString(), xPx.toString(), xPx.toString(),
                        yPx.toString(), yPx.toString()
                    )
                ).use { c ->
                    var best: AyahHit? = null
                    var bestDist = Float.MAX_VALUE
                    while (c.moveToNext()) {
                        val dx = (c.getFloat(2) + c.getFloat(3)) / 2f - xPx
                        val dy = (c.getFloat(4) + c.getFloat(5)) / 2f - yPx
                        val d = dx * dx + dy * dy
                        if (d < bestDist) {
                            bestDist = d
                            best = AyahHit(sura = c.getInt(0), ayah = c.getInt(1))
                        }
                    }
                    return best
                }
            } catch (_: Exception) {
                return null
            } finally {
                try { db.close() } catch (_: Exception) { }
            }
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
     * Downloads the ayahinfo DB for [width] from a directly-hosted URL —
     * but ONLY after a probe proves a candidate: HEAD/GET must return
     * 2xx with a SQLite magic header.
     *
     * UNBLOCKED 2026-12-10 (was: refused outright while the store
     * queried tables the real DB does not have — see the file doc).
     * In practice this path still returns [DbDownload.Unverified]:
     * every candidate in [MushafConfig.ayahinfoCandidates] is a
     * known-dead 404, and the canonical fetch is now the pages
     * archive ([MushafArchive.fetchAyahinfoDb], wired in
     * [MushafWiring]), which does NOT go through this function. This
     * function is kept as the fallback for the day a DB is hosted
     * directly — add its pattern to [MushafConfig.ayahinfoCandidates]
     * and it enables itself. To switch on a verified URL later, add
     * its pattern to [MushafConfig.ayahinfoCandidates] — one line.
     */
    fun downloadDb(http: MushafHttp, store: MushafFileStore, width: Int): DbDownload {
        val candidates = MushafConfig.ayahinfoCandidates(width)
        if (ayahinfoBlocked) {
            // Dormant since 2026-12-10 (flag flipped with the `glyphs`
            // adapter): the per-URL path is closed while the archive
            // route is canonical. Kept so the probe body below stays
            // compilable, reachable code rather than flagged dead code.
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
        // This used to answer null for every failure with no line anywhere (main, 25 Dec): a page whose meta never
        // arrived looked exactly like a page with no ayahs, and the long press went dead in silence. The reason is
        // now named in the log, and the reader carries the failure to the screen.
        return try {
            val res = http.get(MushafConfig.quranPageApiUrl(page), timeoutMs = 15_000)
            if (res.status !in 200..299) {
                android.util.Log.w("MushafAyahinfo", "page $page meta: HTTP ${res.status}")
                return null
            }
            val body = res.stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            if (body == null) {
                android.util.Log.w("MushafAyahinfo", "page $page meta: empty body")
                return null
            }
            val parsed = parsePageAyahs(page, body)
            if (parsed == null) {
                android.util.Log.w("MushafAyahinfo", "page $page meta: body did not parse (${body.length} chars)")
            }
            parsed
        } catch (e: Exception) {
            android.util.Log.w("MushafAyahinfo", "page $page meta: ${e.javaClass.simpleName}", e)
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
