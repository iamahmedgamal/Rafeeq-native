package eg.rafeeq.app.mushaf

import android.graphics.ColorMatrix

/**
 * Mushaf reader settings: brightness, reading mode, resume position,
 * bookmarks. Persisted in [MushafKeyValue] under the same keys Phase 1
 * used in localStorage, so a user moving from the React build keeps their
 * place (keys: rafeeq_mushaf_bright, rafeeq_mushaf_mode,
 * rafeeq_last_mushaf_page, rafeeq_last_mushaf_surah, rafeeq_mushaf_bookmarks).
 * The brightness key changed on dec10 (Worship.jsx: the old
 * `rafeeq_mushaf_brightness` is still read once as a fallback and migrated).
 *
 * Port of the settings in ~/workspace/rafeeq-phase1/src/components/Worship.jsx
 * (mushafBrightness/setBrightness/pageImgFilter, readerMode, lastPage,
 * bookmarks) and ~/workspace/rafeeq-phase1/src/utils/wirdResume.js
 * (readWirdResume / wirdResumePage / markWirdRead).
 *
 * SOURCES RULE (Ahmed, 2026-12-09 19:40 EET): no source line is rendered
 * anywhere in the Mushaf UI — not on the reader, not in these settings.
 * The image-source attribution lives ONLY in the Profile «مصادر المعلومات»
 * tab. Nothing in this file holds source text for display.
 */
class MushafSettings(
    private val store: MushafKeyValue,
    private val clock: MushafClock = SystemMushafClock()
) {
    /** The module's key-value seam: the reader's bookmark star writes the store the home reads. */
    internal val keyValue: MushafKeyValue get() = store

    enum class ReaderMode { DAY, SEPIA, NIGHT }

    companion object {
        /** dec10 key (Worship.jsx lines 154–162): brightness 60–130%, step 5. */
        const val KEY_BRIGHTNESS = "rafeeq_mushaf_bright"
        /** The pre-dec10 key, read once as a fallback and migrated. */
        const val KEY_BRIGHTNESS_LEGACY = "rafeeq_mushaf_brightness"
        const val KEY_MODE = "rafeeq_mushaf_mode"
        const val KEY_LAST_PAGE = "rafeeq_last_mushaf_page"
        const val KEY_LAST_SURAH = "rafeeq_last_mushaf_surah"
        const val KEY_BOOKMARKS = "rafeeq_mushaf_bookmarks"
        const val KEY_READ = "rafeeq_wird_read"
        const val KEY_AUDIO_RESUME = "rafeeq_audio_resume"
        /** The reciter the Mushaf section select saves (MushafScreen). The
         *  reader MUST read this same key — before 2026-12-15 it never did,
         *  so the select changed nothing audible and every ayah played in
         *  the default voice. */
        const val KEY_RECITER = "rafeeq_reciter"
        /** Canonical wird-resume record the Mushaf section / home shortcut
         *  read (WirdResumeReader.READ_KEY, JSON). markRead writes BOTH
         *  this and the legacy pipe record under [KEY_READ]: before
         *  2026-12-15 the reader wrote only its own key, so page turns
         *  inside the reader never moved the section's «كمّل من هنا». */
        const val KEY_WIRD_READ = "rfq_wird_last_read"

        const val BRIGHTNESS_MIN = 60
        const val BRIGHTNESS_MAX = 130
        const val BRIGHTNESS_DEFAULT = 100
        const val BRIGHTNESS_STEP = 5
    }

    // ---- Brightness (60–130%, persisted, step 5) ---------------------------
    // dec10 (Worship.jsx 154–162): the range is 60–130% — the page can be
    // brightened past 100% in a dark room, and never dimmed below 60%.
    // A value stored under the old key (50–100%) is read once, coerced into
    // 60–130, and re-saved under the new key, so nobody's brightness jumps.
    var brightness: Int
        get() {
            val stored = store.get(KEY_BRIGHTNESS)?.toIntOrNull()
            if (stored != null) return stored.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
            val legacy = store.get(KEY_BRIGHTNESS_LEGACY)?.toIntOrNull()
            if (legacy != null) {
                val migrated = legacy.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
                store.set(KEY_BRIGHTNESS, migrated.toString())
                return migrated
            }
            return BRIGHTNESS_DEFAULT
        }
        set(value) {
            val n = value.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
            store.set(KEY_BRIGHTNESS, n.toString())
        }

    // ---- Reading mode (night is the default: a white page at night was the
    // complaint that started this; «day» is a choice, not the default) -------
    /**
     * The mode the reader opens on. A stored choice is the person's own and always wins. With nothing stored the
     * reader follows the app's theme (main, 29 Dec 2026, from the harness pass: the app was light at brightness
     * 0.767 and the reader opened at 0.162, i.e. dark, because night was the hard default). «ليلي» stays a real
     * choice - it is just no longer the assumption.
     */
    fun modeFollowingAppTheme(appIsDark: Boolean): ReaderMode = when (store.get(KEY_MODE)) {
        "day" -> ReaderMode.DAY
        "sepia" -> ReaderMode.SEPIA
        "night" -> ReaderMode.NIGHT
        else -> if (appIsDark) ReaderMode.NIGHT else ReaderMode.DAY
    }

    var mode: ReaderMode
        get() = when (store.get(KEY_MODE)) {
            "day" -> ReaderMode.DAY
            "sepia" -> ReaderMode.SEPIA
            "night" -> ReaderMode.NIGHT
            else -> ReaderMode.NIGHT
        }
        set(value) {
            store.set(KEY_MODE, value.name.lowercase())
        }

    // ---- Reciter (the Mushaf section select, [KEY_RECITER]) -----------------
    // One source of truth for «القارئ المختار»: the select writes this key,
    // the reader reads it fresh on every play (so changing it while the
    // reader module is already built still takes effect), and an unset or
    // unknown id resolves to [MushafReciters.default] — the same default
    // the select now displays, never a different voice than the one shown.
    // Legacy ids from the old 16-row table resolve through
    // [MushafReciters.byId] to their canonical id.
    var reciterId: String
        get() = store.get(KEY_RECITER)
            ?.let { MushafReciters.byId(it)?.id }
            ?: MushafReciters.default().id
        set(value) {
            val canonical = MushafReciters.byId(value)?.id
                ?: MushafReciters.default().id
            store.set(KEY_RECITER, canonical)
        }

    /**
     * The ColorMatrix applied to the page bitmap. It ports Worship.jsx's
     * pageImgFilter() (CSS filter) to Android as closely as a matrix can:
     *  - day:   brightness(b/100)
     *  - night: brightness(0.95·b/100) contrast(1.25) invert(0.92) hue-rotate(180°),
     *    then a floor lift so printed white lands on the app's dark
     *    surface #091D20 (scaled by brightness), not pure black #000000.
     *    Ahmed, 2026-12-17: the night page must read as part of the dark
     *    screen, not a separate black plate; the reader chrome already
     *    derives its background from this same matrix applied to white,
     *    so page and chrome stay identical at every brightness.
     *  - sepia (app-dark in Phase 1): brightness(0.84·b/100) contrast(0.94) sepia(0.18)
     * The brightness slider only dims/restores the page inside the chosen
     * mode; it never replaces the mode. The night/sephia matrices are an
     * approximation of the CSS filters (CSS hue-rotate has no exact single
     * 4x5 equivalent for all inputs) — verify on a real device against the
     * React render before calling the colours final.
     */
    fun pageColorMatrix(appDark: Boolean = false, brightnessOverride: Int? = null): ColorMatrix {
        val b = (brightnessOverride ?: brightness) / 100f
        return when (mode) {
            ReaderMode.DAY -> brightnessMatrix(b)
            ReaderMode.NIGHT -> ColorMatrix(nightMatrixValues(b))
            ReaderMode.SEPIA -> {
                val m = ColorMatrix()
                m.set(sepiaMatrix(0.18f))
                m.postConcat(contrastMatrix(0.94f))
                m.postConcat(brightnessMatrix(0.84f * b))
                m
            }
        }.also {
            // In dark app theme with day mode, Phase 1 dimmed the page a
            // little (0.84 factor) so it does not glare; keep that here.
            if (appDark && mode == ReaderMode.DAY) {
                it.postConcat(brightnessMatrix(0.84f))
            }
        }
    }

    /**
     * The night matrix as one explicit 4x5, pre-composed from
     * floor(brightness) · brightness(0.95) · contrast(1.25) ·
     * hue-rotate(180°) · invert(0.92), with every colour row scaled by the
     * brightness slider. It is deliberately NOT built by chaining
     * ColorMatrix.postConcat at runtime: the 73651db3 screenshot set showed
     * page 604 as light cyan (measured 159,255,255) with white ink, so the
     * composed chain cannot be trusted to land where its own arithmetic
     * says. This single matrix is pinned by test instead: printed white
     * lands exactly on the app dark surface #091D20 at 100% brightness
     * (scaled by the slider) and printed black lands near-white, so the
     * night page can never come out cyan or pure black again.
     */
    internal fun nightMatrixValues(b: Float): FloatArray = floatArrayOf(
        0.5523568f * b, -1.3760806f * b, -0.1385704f * b, 0f, 254.385f * b,
        -0.3766091f * b, -0.3801453f * b, -0.1273045f * b, 0f, 254.435f * b,
        -0.3716098f * b, -1.2474227f * b, 0.7467089f * b, 0f, 254.4425f * b,
        0f, 0f, 0f, 1f, 0f
    )

    /**
     * Lifts the night floor from pure black to the app dark surface
     * #091D20 at 100% brightness (scaled with the slider, like the page).
     * Without it, invert(0.92)+contrast(1.25) sends printed white below
     * zero, so the whole page ground clamped to #000000 even in the dark
     * (non-AMOLED) theme — measured on Instinct's 2026-12-17 screenshots.
     * Per channel: out = in·(1 − target/255) + (target + 6.175·(1 −
     * target/255))·b. The 6.175 compensates the unclamped chain value
     * for printed white (invert→20.4, contrast→−6.5, brightness→−6.175·b;
     * a single matrix has no intermediate clamp), so paper lands exactly
     * on target·b and ink stays near-white (≈254·b before clamping).
     */
    private fun nightFloorMatrix(b: Float): ColorMatrix {
        val tr = 0x09f; val tg = 0x1Df; val tb = 0x20f
        val sr = 1f - tr / 255f; val sg = 1f - tg / 255f; val sb = 1f - tb / 255f
        return ColorMatrix(
            floatArrayOf(
                sr, 0f, 0f, 0f, (tr + 6.175f * sr) * b,
                0f, sg, 0f, 0f, (tg + 6.175f * sg) * b,
                0f, 0f, sb, 0f, (tb + 6.175f * sb) * b,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun brightnessMatrix(f: Float): ColorMatrix {
        val m = ColorMatrix()
        m.setScale(f, f, f, 1f)
        return m
    }

    private fun contrastMatrix(c: Float): ColorMatrix {
        val t = (1f - c) * 128f
        return ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun invertMatrix(amount: Float): ColorMatrix {
        // Full invert is scale -1 + offset 255; partial invert blends toward identity.
        val s = 1f - 2f * amount
        val o = 255f * amount
        return ColorMatrix(
            floatArrayOf(
                s, 0f, 0f, 0f, o,
                0f, s, 0f, 0f, o,
                0f, 0f, s, 0f, o,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun sepiaMatrix(amount: Float): ColorMatrix {
        val sepia = floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        val blended = FloatArray(20) { i ->
            identity[i] + (sepia[i] - identity[i]) * amount
        }
        return ColorMatrix(blended)
    }

    private fun hueRotateMatrix(degrees: Float): ColorMatrix {
        // Standard hue-rotation matrix (same math as CSS hue-rotate).
        val rad = Math.toRadians(degrees.toDouble())
        val cos = Math.cos(rad).toFloat()
        val sin = Math.sin(rad).toFloat()
        val lumR = 0.213f
        val lumG = 0.715f
        val lumB = 0.072f
        return ColorMatrix(
            floatArrayOf(
                lumR + cos * (1 - lumR) + sin * (-lumR),
                lumG + cos * (-lumG) + sin * (-lumG),
                lumB + cos * (-lumB) + sin * (1 - lumB),
                0f, 0f,
                lumR + cos * (-lumR) + sin * 0.143f,
                lumG + cos * (1 - lumG) + sin * 0.140f,
                lumB + cos * (-lumB) + sin * (-0.283f),
                0f, 0f,
                lumR + cos * (-lumR) + sin * (-(1 - lumR)),
                lumG + cos * (-lumG) + sin * lumG,
                lumB + cos * (1 - lumB) + sin * lumB,
                0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    // ---- Resume ("كمّل من هنا") ---------------------------------------------
    // Port of wirdResume.js. The resume point exists ONLY when the person
    // actually read something. A fresh install is never told it will resume
    // «الفاتحة · صفحة 1» it never opened: a bare page 1 with no bookmarks
    // and no read record returns null, and callers must NOT substitute the
    // last page (default 1) for it — that split is the bug that used to
    // send «كمّل من هنا» back to Al-Fatiha.
    data class ResumePoint(
        val page: Int,
        val surahNum: Int,
        val surahNameAr: String,
        val bookmarked: Boolean,
        val atMillis: Long,
        /** Last ayah reached on [page] (1-based in its surah), 0 = page only. */
        val ayah: Int = 0
    )

    /**
     * Records the last-read position. Pure local store writes — no network
     * anywhere on this path, so it works fully offline. Writes every key
     * any surface reads: [KEY_LAST_PAGE], the canonical wird JSON
     * ([KEY_WIRD_READ], the Mushaf section / home «كمّل من هنا») and the
     * legacy pipe record ([KEY_READ], this class's own older format).
     * A blank [surahNameAr] (offline page turn, meta not fetched) keeps
     * the previous name when the surah is unchanged instead of erasing it.
     */
    fun markRead(page: Int, surahNum: Int, surahNameAr: String, ayah: Int = 0) {
        if (page !in 1..MushafConfig.TOTAL_PAGES) return
        val surah = surahNum.coerceIn(0, 114)
        val previous = readResume()
        val name = surahNameAr.ifBlank {
            if (previous != null && previous.surahNum == surah) previous.surahNameAr else ""
        }
        // Moving to a new page without an ayah must not keep the old page's
        // ayah; staying on the same page without one keeps it.
        val keptAyah = when {
            ayah > 0 -> ayah
            previous != null && previous.page == page -> previous.ayah
            else -> 0
        }
        val at = clock.nowMillis()
        store.set(KEY_LAST_PAGE, page.toString())
        store.set(KEY_READ, "$page|$surah|$name|$at|$keptAyah")
        store.set(
            KEY_WIRD_READ,
            "{\"page\":$page,\"surahNum\":$surah," +
                "\"surahName\":${jsonString(name)},\"ayah\":$keptAyah,\"at\":$at}"
        )
    }

    fun readResume(): ResumePoint? {
        // Canonical wird JSON first (written by the Mushaf section and, now,
        // by markRead), then the legacy pipe record, then the bare last
        // page — whichever a given install actually has.
        val wird = store.get(KEY_WIRD_READ)
        val wirdPage = wird?.let { jsonInt(it, "page") }
            ?.takeIf { it in 1..MushafConfig.TOTAL_PAGES }
        val read = store.get(KEY_READ)?.split("|")
        val pipePage = read?.getOrNull(0)?.toIntOrNull()
            ?.takeIf { it in 1..MushafConfig.TOTAL_PAGES }
        var page = wirdPage ?: pipePage
        if (page == null) {
            val stored = store.get(KEY_LAST_PAGE)?.toIntOrNull()
                ?.takeIf { it in 1..MushafConfig.TOTAL_PAGES }
            if (stored != null && (stored > 1 || bookmarks().isNotEmpty())) page = stored
        }
        if (page == null) return null
        // Fields come from the record that supplied the page; the other
        // record only fills gaps (e.g. a name the offline write lacked).
        val surahNum = (if (wirdPage != null) wird?.let { jsonInt(it, "surahNum") } else null)
            ?.takeIf { it > 0 }
            ?: (if (pipePage == page) read?.getOrNull(1)?.toIntOrNull() else null) ?: 0
        // Gap-filling from the pipe record only when it is about the SAME
        // page — an older record's name/ayah must not leak onto a new page.
        val pipeSamePage = pipePage == page
        val surahName = (if (wirdPage != null) wird?.let { jsonStringField(it, "surahName") } else null)
            ?.takeIf { it.isNotBlank() }
            ?: (if (pipeSamePage) read?.getOrNull(2) else null) ?: ""
        val at = (if (wirdPage != null) wird?.let { jsonLong(it, "at") } else null)
            ?: read?.getOrNull(3)?.toLongOrNull() ?: 0L
        val ayah = (if (wirdPage != null) wird?.let { jsonInt(it, "ayah") } else null)
            ?.takeIf { it > 0 }
            ?: (if (pipeSamePage) read?.getOrNull(4)?.toIntOrNull()?.takeIf { it > 0 } else null) ?: 0
        return ResumePoint(
            page = page, surahNum = surahNum, surahNameAr = surahName,
            bookmarked = bookmarks().contains(page), atMillis = at, ayah = ayah
        )
    }

    // Minimal JSON field scans for the one flat record above — same
    // dependency-free style as MushafAyahinfo.parsePageAyahs.
    private fun jsonInt(json: String, key: String): Int? = jsonLong(json, key)?.toInt()

    private fun jsonLong(json: String, key: String): Long? {
        val idx = json.indexOf("\"$key\"")
        if (idx < 0) return null
        val colon = json.indexOf(':', idx + key.length + 2)
        if (colon < 0) return null
        return json.substring(colon + 1).trimStart()
            .takeWhile { it.isDigit() || it == '-' }
            .toLongOrNull()
    }

    private fun jsonStringField(json: String, key: String): String? {
        val idx = json.indexOf("\"$key\"")
        if (idx < 0) return null
        val colon = json.indexOf(':', idx + key.length + 2)
        if (colon < 0) return null
        val quote = json.indexOf('"', colon + 1)
        if (quote < 0) return null
        val out = StringBuilder()
        var i = quote + 1
        while (i < json.length) {
            when (val c = json[i]) {
                '\\' -> if (i + 1 < json.length) { out.append(json[i + 1]); i++ }
                '"' -> return out.toString()
                else -> out.append(c)
            }
            i++
        }
        return null
    }

    private fun jsonString(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /** The one page «كمّل من هنا» must open, or 0 when the person never read. */
    fun resumePage(): Int = readResume()?.page ?: 0

    fun lastPageFallback(): Int =
        store.get(KEY_LAST_PAGE)?.toIntOrNull()
            ?.takeIf { it in 1..MushafConfig.TOTAL_PAGES } ?: 1

    // ---- Bookmarks ----------------------------------------------------------
    fun bookmarks(): List<Int> {
        val raw = store.get(KEY_BOOKMARKS)
        // The Mushaf section stores bookmarks as a JSON array (WirdResumeReader); this class used
        // to write a comma list. Reading tolerates both, but WirdResumeReader parses JSON only, so a
        // bookmark written here vanished from the section (Muse's evening notes, 17 Dec). One format
        // now: a JSON array. A legacy comma value is healed on read.
        val parsed = raw
            ?.trim('[', ']')
            ?.split(",")
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..MushafConfig.TOTAL_PAGES }
            ?.distinct()?.sorted() ?: emptyList()
        if (raw != null && !raw.trimStart().startsWith("[")) store.set(KEY_BOOKMARKS, jsonArray(parsed))
        return parsed
    }

    /** The one bookmark format: a JSON array of page numbers, what WirdResumeReader parses. */
    private fun jsonArray(pages: List<Int>): String = pages.joinToString(",", prefix = "[", postfix = "]")

    fun toggleBookmark(page: Int): Boolean {
        if (page !in 1..MushafConfig.TOTAL_PAGES) return false
        val next = bookmarks().toMutableSet()
        val added = if (next.contains(page)) {
            next.remove(page)
            false
        } else {
            next.add(page)
            true
        }
        // JSON array, the shape WirdResumeReader (the Mushaf section/home)
        // reads. A comma list here made a bookmark set through this class
        // invisible there; bookmarks() above still reads the old shape.
        store.set(KEY_BOOKMARKS, jsonArray(next.sorted()))
        return added
    }
}
