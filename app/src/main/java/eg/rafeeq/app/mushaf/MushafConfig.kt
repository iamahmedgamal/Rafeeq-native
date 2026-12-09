package eg.rafeeq.app.mushaf

/**
 * Mushaf constants and source table.
 *
 * VERIFICATION STATUS — probed live with curl on 2026-12-09 (see MUSHAF_PLAN.md):
 *  - VERIFIED LIVE: the SVG page source (jsDelivr + raw GitHub, pinned commit
 *    ae5786ab08597f8123575dec4e774f1eca195e0f). HEAD/GET on 001.svg returned
 *    200 image/svg+xml with real SVG bytes on both hosts. This is the live path.
 *  - VERIFIED LIVE: AlQuran Cloud page API (ayah list per page, no coordinates).
 *  - VERIFIED LIVE: reciter audio (EveryAyah + quranicaudio.com per-ayah MP3).
 *  - VERIFIED LIVE (but NOT directly usable): the 1441 print as 604 Adobe
 *    Illustrator (.ai) files in one 466 MB ZIP on archive.org — a desktop
 *    conversion job, not a per-page download.
 *  - NOT VERIFIED / FAILED: every files.quran.app pattern probed (page-ZIP for
 *    all widths and editions, single-page PNG guesses, ayahinfo DB guesses —
 *    all 404), cdn.islamic.network page PNGs (403), android.quran.com (200 but
 *    an HTML catch-all, not a PNG), dm.qurancomplex.gov.sa (404).
 *
 * INSTINCT UPDATE 2026-12-09 (applied as-is, via Ahmed):
 *  - The page-by-page Mushaf link 404s for Instinct too. The working source
 *    on their side is a SINGLE pages archive read by byte-range:
 *    79,693,437 bytes total, verified on a real device returning 206 with
 *    the correct range — NOT an image per page.
 *  - The archive URL itself was NOT provided. It is not in the React repo,
 *    not in the Phase 1 tree, and not anywhere in this repo: the only
 *    archive.org URL here is the 466 MB .ai ZIP above, which is a different
 *    file (466,430,736 bytes of Illustrator sources, not page images).
 *    Until Instinct supplies the archive URL, the byte-range archive path
 *    is NOT wired: [PAGES_ARCHIVE_URL] is null, the SVG path above stays
 *    the live path, and no URL is guessed. See [PAGES_ARCHIVE_TOTAL_BYTES]
 *    and the notes in [MushafPageSource] / [MushafDownloader].
 *  - ayahinfo is confirmed NOT available: not with Instinct, not in the
 *    repo. No DB URL exists. Tap-on-image highlights and word highlighting
 *    are BLOCKED — see [MushafAyahinfo] and [ayahinfoCandidates]. The
 *    AlQuran Cloud ayah-list fallback is the live path for "play from this
 *    ayah".
 *
 * Rule enforced by [MushafPageSource]: a PNG/DB URL pattern is NEVER used
 * unless [MushafPageSource.probePng] has returned real PNG bytes for it in
 * this process (content-type image/png + PNG magic). The candidate lists
 * below exist so a future verified pattern is a one-line switch — they are
 * not, by themselves, a claim that any of them works.
 *
 * Ported from ~/workspace/rafeeq-phase1/src/utils/mushafCache.js
 * (MUSHAF_CDN_REF, MUSHAF_FOLDER, MUSHAF_PNG_EDITION, MUSHAF_PNG_WIDTHS,
 * MUSHAF_IMAGE_SOURCE, JUZ_START_PAGES, SURAH_START_PAGES).
 */
object MushafConfig {

    /** Madani Mushaf page count. */
    const val TOTAL_PAGES: Int = 604

    /** First page of each surah (index 0 = surah 1). Port of SURAH_START_PAGES. */
    val SURAH_START_PAGES: IntArray = intArrayOf(
        1, 2, 50, 77, 106, 128, 151, 177, 187, 208, 221, 235, 249, 255, 262, 267,
        282, 293, 305, 312, 322, 332, 342, 350, 359, 367, 377, 385, 396, 404,
        411, 415, 418, 428, 434, 440, 446, 453, 458, 467, 477, 483, 489, 496,
        499, 502, 507, 511, 515, 518, 520, 523, 526, 528, 531, 534, 537, 542,
        545, 549, 551, 553, 554, 556, 558, 560, 562, 564, 566, 568, 570, 572,
        574, 575, 577, 578, 580, 582, 583, 585, 586, 587, 587, 589, 590, 591,
        591, 592, 593, 594, 595, 595, 596, 596, 597, 597, 598, 598, 599, 599,
        600, 600, 601, 601, 601, 602, 602, 602, 603, 603, 603, 604, 604, 604
    )

    /** First page of each juz (index 0 = juz 1). Port of JUZ_START_PAGES. */
    val JUZ_START_PAGES: IntArray = intArrayOf(
        1, 22, 42, 62, 82, 102, 121, 142, 162, 182,
        201, 222, 242, 262, 282, 302, 322, 342, 362, 382,
        402, 422, 442, 462, 482, 502, 522, 542, 562, 582
    )

    fun surahForPage(page: Int): Int {
        var n = 1
        for (i in SURAH_START_PAGES.indices) {
            if (SURAH_START_PAGES[i] <= page) n = i + 1
        }
        return n
    }

    fun juzForPage(page: Int): Int {
        var j = 1
        for (i in JUZ_START_PAGES.indices) {
            if (JUZ_START_PAGES[i] <= page) j = i + 1
        }
        return j
    }

    fun pad3(n: Int): String = n.toString().padStart(3, '0')

    // ---- Live SVG page source (VERIFIED 2026-12-09) -------------------------
    // Pinned to an exact commit of the MushafDatabase repo (folder "SVG V1.01"),
    // served from Ahmed's own fork so upstream deletion cannot break downloads;
    // same commit hash, jsDelivr first with raw GitHub as fallback — same order
    // as Phase 1 (fetchAndCacheMushafPage tries raw first, jsDelivr second;
    // both are verified live, so either order works; jsDelivr is kept first
    // here because it is the faster CDN on most networks).
    const val SVG_CDN_REF: String = "ae5786ab08597f8123575dec4e774f1eca195e0f"
    const val SVG_FOLDER_ENCODED: String = "SVG%20V1.01"
    const val SVG_CDN_BASE: String =
        "https://cdn.jsdelivr.net/gh/iamahmedgamal/MushafDatabase-Ligature-Based-SVG@$SVG_CDN_REF/$SVG_FOLDER_ENCODED"
    const val SVG_RAW_BASE: String =
        "https://raw.githubusercontent.com/iamahmedgamal/MushafDatabase-Ligature-Based-SVG/$SVG_CDN_REF/$SVG_FOLDER_ENCODED"

    fun svgPageUrl(page: Int): String = "$SVG_CDN_BASE/${pad3(page)}.svg"
    fun svgPageFallbackUrl(page: Int): String = "$SVG_RAW_BASE/${pad3(page)}.svg"

    /** Minimum plausible size of a real page SVG; smaller = truncated. */
    const val MIN_SVG_BYTES: Int = 400

    // ---- Madani PNG page images (NOT VERIFIED — probe-gated, see above) -----
    const val PNG_EDITION: String = "madani_1441"
    val PNG_WIDTHS: IntArray = intArrayOf(1024, 1260, 1280, 1920)
    const val PNG_DEFAULT_WIDTH: Int = 1260

    /**
     * Width chosen by device screen width in px — same bands as Phase 1
     * mushafPngWidth() (which used CSS px: <=480 -> 1024, <=900 -> 1260,
     * <=1400 -> 1280, else 1920). Callers pass the screen width in px.
     */
    fun pngWidthForScreenWidthPx(screenWidthPx: Int): Int = when {
        screenWidthPx <= 0 -> PNG_DEFAULT_WIDTH
        screenWidthPx <= 480 -> 1024
        screenWidthPx <= 900 -> 1260
        screenWidthPx <= 1400 -> 1280
        else -> 1920
    }

    /**
     * Candidate per-page PNG URL templates. "{page}" is a 3-digit page,
     * "{width}" is the PNG width. NONE of these is verified live (all probed
     * patterns under files.quran.app returned 404 on 2026-12-09; the
     * android.quran.com entry returns 200 with an HTML page, not a PNG).
     * [MushafPageSource.probePng] must prove one before it is ever used.
     * To switch on a verified URL later, add its pattern here — one line.
     */
    fun pngPageCandidates(page: Int, width: Int): List<String> {
        val p = pad3(page)
        return listOf(
            "https://files.quran.app/hafs/madani/madani_$PNG_EDITION/$width/$p.png",
            "https://files.quran.app/hafs/madani/$width/$p.png",
            "https://android.quran.com/images/$PNG_EDITION/$width/$p.png"
        )
    }

    /** Reconstructed whole-edition ZIP pattern — 404 on every width probed. */
    fun pngEditionZipUrl(width: Int): String =
        "https://files.quran.app/hafs/madani/zips/${PNG_EDITION}_$width.zip"

    // ---- Single pages archive, byte-range (URL STILL NEEDED — Instinct) ----
    /**
     * Instinct, 2026-12-09 (via Ahmed): the working Mushaf page source on
     * their side is a SINGLE pages archive read by byte-range — NOT an
     * image per page (that link 404s for them too). Verified on a real
     * device: the archive answers 206 with the correct range, total size
     * 79,693,437 bytes.
     *
     * The archive URL was NOT provided, and it was NOT found anywhere
     * searched on 2026-12-09: not in the local Phase 1 tree
     * (~/workspace/rafeeq-phase1/src/utils/mushafCache.js), not in the
     * React repo (GitHub code search for "79693437" and for byte-range /
     * archive terms in iamahmedgamal/Rafeeq: 0 results; the "integration"
     * branch ref did not resolve), and not in this repo — the only
     * archive.org URL here is the 466 MB .ai ZIP below, a different file.
     * DO NOT guess a URL: a wrong archive URL would silently serve the
     * wrong pages. When Instinct provides the real URL, set
     * [PAGES_ARCHIVE_URL] to it (one line) and wire the archive path in
     * [MushafPageSource] / [MushafDownloader]:
     *  - HEAD the archive first and require Content-Length to equal
     *    [PAGES_ARCHIVE_TOTAL_BYTES] (79,693,437); a different total
     *    means a different archive — refuse it.
     *  - Fetch each page with an HTTP Range request ([MushafHttpClient]
     *    already supports rangeStart/rangeEnd) and require status 206.
     *  - Validate the returned bytes with PNG magic before storing, the
     *    same rule as the PNG path today.
     *  - Keep the SVG path above as the fallback: a page the archive
     *    cannot serve must still load from SVG, never fail the reader.
     * The page-offset table inside the archive (which byte range holds
     * which page) is also still needed from Instinct — it is not in any
     * repo either — so the archive path cannot be built from the URL
     * alone.
     */
    const val PAGES_ARCHIVE_TOTAL_BYTES: Long = 79693437L

    /** The byte-range pages archive URL — null until Instinct provides it. */
    val PAGES_ARCHIVE_URL: String? = null

    /** True once [PAGES_ARCHIVE_URL] is set to a real URL. */
    fun hasPagesArchive(): Boolean = PAGES_ARCHIVE_URL != null

    // ---- Ayahinfo coordinate DB (BLOCKED — confirmed unavailable) -----------
    /**
     * BLOCKED (Instinct, 2026-12-09, via Ahmed): ayahinfo is confirmed NOT
     * available — not with Instinct, not in the repo. No DB URL exists, so
     * tap-on-image ayah highlights and word highlighting cannot be switched
     * on from any URL. The candidate patterns below are retained ONLY as a
     * record of what was probed and 404'd on 2026-12-09 (including the
     * width-named files); [MushafAyahinfo.downloadDb] returns Unverified
     * without a network call and must stay that way until a DB is supplied
     * by some other route (e.g. bundled with the app or hosted by Ahmed).
     * Until then the module runs on the AlQuran Cloud fallback (ayah list
     * per page, no coordinates) — see [MushafAyahinfo.AyahListFallback].
     */
    fun ayahinfoCandidates(width: Int): List<String> = listOf(
        "https://files.quran.app/hafs/madani/databases/ayahinfo/ayahinfo_$width.db",
        "https://files.quran.app/hafs/madani/databases/ayahinfo/AyahInfo_$width.db",
        "https://files.quran.app/hafs/madani/databases/ayahinfo/ayahinfo.db",
        "https://files.quran.app/hafs/databases/ayahinfo_$width.db"
    )

    // ---- 1441 print source files (VERIFIED LIVE, desktop conversion only) ---
    /**
     * The King Fahd Complex 1441H print as 604 Adobe Illustrator (.ai) files
     * in one 466,430,736-byte ZIP, mirrored on archive.org (the Complex's own
     * dm.qurancomplex.gov.sa link now 404s). Verified 2026-12-09: HTTP 206,
     * content-type application/zip, PK magic, central directory lists 604
     * ".ai" entries (001___Hafs39__DM.ai … 604___Hafs39__DM.ai).
     * This is NOT a per-page download: the app cannot render .ai files.
     * It is the source for a one-off desktop conversion (Illustrator /
     * Inkscape) into per-page PNG/SVG that the app could then host — see
     * MUSHAF_PLAN.md §5. Do not point the in-app downloader at it.
     * NOTE: this is NOT Instinct's 79,693,437-byte pages archive — different
     * file, different size, different purpose.
     */
    const val PRINT_1441_AI_ZIP_URL: String =
        "https://archive.org/download/MushafMadinaHafsGreen1441/1441-AI-hafs.zip"
    const val PRINT_1441_AI_ZIP_BYTES: Long = 466430736L

    // ---- Ayah list fallback (VERIFIED LIVE 2026-12-09) ----------------------
    // AlQuran Cloud: GET /v1/page/{n}/quran-uthmani returns code 200 with the
    // page's ayahs (numberInSurah, surah number/name, text). No coordinates,
    // so it powers "play from this ayah" via the ayah list, not tap-on-image.
    // Port of WORSHIP_META.quranApi + WORSHIP_META.quranEdition.
    const val QURAN_API_BASE: String = "https://api.alquran.cloud/v1"
    const val QURAN_EDITION: String = "quran-uthmani"
    fun quranPageApiUrl(page: Int): String = "$QURAN_API_BASE/page/$page/$QURAN_EDITION"

    // ---- Attribution (Ahmed's sources rule, 2026-12-09 19:40 EET) -------------
    // ALL sources live ONLY in the «مصادر المعلومات» tab in the Profile — no
    // source line on any other page, including the Mushaf screens and their
    // settings. These constants are therefore consumed ONLY by the Profile
    // Sources tab; the Mushaf reader/settings UI must never render them.
    // The quran.com-images licence note requires a link to the data source in
    // the app (About/Sources) and in the store description — the Sources tab
    // satisfies the in-app half. Port of MUSHAF_IMAGE_SOURCE (Phase 1 showed
    // it on the Mushaf screen; the native port moves it to Sources only).
    const val IMAGE_SOURCE_NAME: String = "quran.com-images"
    const val IMAGE_SOURCE_URL: String = "https://github.com/quran/quran.com-images"
    const val IMAGE_SOURCE_TEXT_AR: String =
        "صور صفحات مصحف المدينة (طبعة 1441هـ) من مشروع quran.com-images — مجمع الملك فهد لطباعة المصحف الشريف"
}
