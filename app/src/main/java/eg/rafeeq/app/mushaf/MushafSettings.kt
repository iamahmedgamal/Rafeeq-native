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

    /**
     * The ColorMatrix applied to the page bitmap. It ports Worship.jsx's
     * pageImgFilter() (CSS filter) to Android as closely as a matrix can:
     *  - day:   brightness(b/100)
     *  - night: brightness(0.95·b/100) contrast(1.25) invert(0.92) hue-rotate(180°)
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
            ReaderMode.NIGHT -> {
                // invert(0.92) then hue-rotate(180°) then contrast(1.25), all
                // scaled by 0.95·b. Order follows the CSS filter chain.
                val m = ColorMatrix()
                m.set(invertMatrix(0.92f))
                m.postConcat(hueRotateMatrix(180f))
                m.postConcat(contrastMatrix(1.25f))
                m.postConcat(brightnessMatrix(0.95f * b))
                m
            }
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
        val atMillis: Long
    )

    fun markRead(page: Int, surahNum: Int, surahNameAr: String) {
        if (page !in 1..MushafConfig.TOTAL_PAGES) return
        store.set(KEY_LAST_PAGE, page.toString())
        store.set(
            KEY_READ,
            "$page|${surahNum.coerceIn(0, 114)}|$surahNameAr|${clock.nowMillis()}"
        )
    }

    fun readResume(): ResumePoint? {
        val read = store.get(KEY_READ)?.split("|")
        val readPage = read?.getOrNull(0)?.toIntOrNull()
            ?.takeIf { it in 1..MushafConfig.TOTAL_PAGES }
        var page = readPage
        if (page == null) {
            val stored = store.get(KEY_LAST_PAGE)?.toIntOrNull()
                ?.takeIf { it in 1..MushafConfig.TOTAL_PAGES }
            if (stored != null && (stored > 1 || bookmarks().isNotEmpty())) page = stored
        }
        if (page == null) return null
        val surahNum = read?.getOrNull(1)?.toIntOrNull() ?: 0
        val surahName = read?.getOrNull(2) ?: ""
        val at = read?.getOrNull(3)?.toLongOrNull() ?: 0L
        return ResumePoint(
            page = page, surahNum = surahNum, surahNameAr = surahName,
            bookmarked = bookmarks().contains(page), atMillis = at
        )
    }

    /** The one page «كمّل من هنا» must open, or 0 when the person never read. */
    fun resumePage(): Int = readResume()?.page ?: 0

    fun lastPageFallback(): Int =
        store.get(KEY_LAST_PAGE)?.toIntOrNull()
            ?.takeIf { it in 1..MushafConfig.TOTAL_PAGES } ?: 1

    // ---- Bookmarks ----------------------------------------------------------
    fun bookmarks(): List<Int> =
        store.get(KEY_BOOKMARKS)
            ?.split(",")
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..MushafConfig.TOTAL_PAGES }
            ?.sorted() ?: emptyList()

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
        store.set(KEY_BOOKMARKS, next.sorted().joinToString(","))
        return added
    }
}
