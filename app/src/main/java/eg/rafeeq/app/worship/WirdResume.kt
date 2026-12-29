package eg.rafeeq.app.worship

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.i18n.WorshipChrome
import java.time.Instant

/** Minimal key-value surface (the foundation KeyValueStore adapts to it in the lane entry). */
interface WorshipStore {
    fun get(key: String): String?
    fun set(key: String, value: String)
    fun remove(key: String)
}

data class AudioResume(
    val page: Int,
    val ayah: Int,
    val surah: Int,
    val surahName: String,
    val mode: String,
    val reciter: String
)

/** The Arabic marks `stripSurahPrefix` drops before it compares the first word (wirdResume.js:170). */
private val AR_MARKS = Regex("[\\u064B-\\u0652\\u0670\\u0640\\u06D6-\\u06ED]")

data class WirdResume(
    val page: Int,
    val surahNum: Int,
    val surahName: String,
    val audio: AudioResume?,
    val bookmarked: Boolean,
    val at: Long
)

/**
 * Port of src/utils/wirdResume.js: «كمّل وردك», the resume point Home reads.
 * Everything is on the device, under the keys the legacy mushaf already wrote, so an
 * imported legacy store resumes exactly where the old app left off.
 */
object WirdResumeReader {
    const val PAGE_KEY = "rafeeq_last_mushaf_page"
    const val SURAH_KEY = "rafeeq_last_mushaf_surah"
    const val BOOKMARK_KEY = "rafeeq_mushaf_bookmarks"
    const val READ_KEY = "rfq_wird_last_read"
    const val AUDIO_KEY = "rfq_quran_audio_resume"
    const val AUDIO_MAX_AGE_MS = 1000L * 60 * 60 * 24 * 30

    fun clampPage(value: Any?): Int {
        val page = when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: return 0
            else -> return 0
        }
        if (page.isNaN() || page.isInfinite()) return 0
        val rounded = Math.round(page).toInt()
        return if (rounded in 1..604) rounded else 0
    }

    private fun cleanText(value: Any?, max: Int = 60): String {
        val text = value?.toString() ?: ""
        return text.replace(Regex("\\s+"), " ").trim().take(max)
    }

    private fun readJson(store: WorshipStore?, key: String): Any? {
        val raw = store?.get(key) ?: return null
        return try {
            Json.parse(raw)
        } catch (e: Exception) {
            null
        }
    }

    fun readBookmarks(store: WorshipStore?): List<Int> {
        val raw = Json.asArray(readJson(store, BOOKMARK_KEY)) ?: return emptyList()
        return raw.map { clampPage(it) }.filter { it != 0 }.distinct().sorted()
    }

    /** Worship.jsx:402 - a bookmark is a set: tapping a page adds it, tapping again removes it, always sorted. */
    fun toggleBookmark(store: WorshipStore?, page: Int): List<Int> {
        val clamped = clampPage(page)
        if (clamped == 0) return readBookmarks(store)
        val current = readBookmarks(store)
        val next = if (current.contains(clamped)) current - clamped else (current + clamped).sorted()
        try {
            store?.set(BOOKMARK_KEY, Json.write(next))
        } catch (e: Exception) {
        }
        return next
    }

    fun readAudioResume(store: WorshipStore?, now: Instant): AudioResume? {
        val raw = Json.asObject(readJson(store, AUDIO_KEY)) ?: return null
        val page = clampPage(raw["page"])
        val ayah = Math.round(Json.number(raw["ayah"]) ?: Double.NaN).toInt()
        if (page == 0 || ayah < 1) return null
        val at = Json.number(raw["at"])
        if (at != null && at > 0 && now.toEpochMilli() - at.toLong() > AUDIO_MAX_AGE_MS) return null
        val surah = Math.round(Json.number(raw["surah"]) ?: Double.NaN).toInt()
        return AudioResume(
            page = page,
            ayah = ayah,
            surah = if (surah in 1..114) surah else 0,
            surahName = cleanText(raw["surahName"]),
            mode = if (Json.string(raw["mode"]) == "surah") "surah" else "page",
            reciter = cleanText(raw["reciter"], 40)
        )
    }

    fun saveAudioResume(store: WorshipStore?, entry: AudioResume?, now: Instant): Boolean {
        val page = clampPage(entry?.page)
        val ayah = entry?.ayah ?: 0
        if (page == 0 || ayah < 1) return false
        val surah = entry?.surah ?: 0
        val payload = linkedMapOf<String, Any?>(
            "page" to page,
            "ayah" to ayah,
            "surah" to (if (surah in 1..114) surah else 0),
            "surahName" to cleanText(entry?.surahName),
            "mode" to (if (entry?.mode == "surah") "surah" else "page"),
            "reciter" to cleanText(entry?.reciter, 40),
            "at" to now.toEpochMilli()
        )
        return try {
            store?.set(AUDIO_KEY, Json.write(payload))
            store != null
        } catch (e: Exception) {
            false
        }
    }

    fun clearAudioResume(store: WorshipStore?) {
        try {
            store?.remove(AUDIO_KEY)
        } catch (e: Exception) {
        }
    }

    fun markWirdRead(store: WorshipStore?, page: Int, surahNum: Int, surahName: String?, now: Instant): Boolean {
        val clamped = clampPage(page)
        if (clamped == 0) return false
        val surah = if (surahNum in 1..114) surahNum else 0
        val payload = linkedMapOf<String, Any?>(
            "page" to clamped,
            "surahNum" to surah,
            "surahName" to cleanText(surahName),
            "at" to now.toEpochMilli()
        )
        return try {
            store?.set(READ_KEY, Json.write(payload))
            store != null
        } catch (e: Exception) {
            false
        }
    }

    /**
     * The resume point for the home shortcut, or null when the person never read.
     * A reader from an older build has no READ_KEY yet: their saved page and bookmarks
     * still count as a position, but a bare page 1 with no bookmarks does not.
     */
    fun readWirdResume(store: WorshipStore?, now: Instant): WirdResume? {
        if (store == null) return null
        val read = Json.asObject(readJson(store, READ_KEY))
        val audio = readAudioResume(store, now)
        val bookmarks = readBookmarks(store)
        val surah = Json.asObject(readJson(store, SURAH_KEY)) ?: emptyMap()
        val readPage = clampPage(read?.get("page"))
        val storedPage = clampPage(store.get(PAGE_KEY))
        var page = readPage
        if (page == 0 && audio != null) page = audio.page
        if (page == 0 && storedPage != 0 && (storedPage > 1 || bookmarks.isNotEmpty())) page = storedPage
        if (page == 0) return null
        val expectedSurah = MushafIndex.surahForPage(page)
        val rawSurahNum = Json.number(read?.get("surahNum"))?.toInt()?.takeIf { it in 1..114 }
            ?: Json.number(surah["num"])?.toInt()?.takeIf { it in 1..114 } ?: 0
        val surahMatchesPage = rawSurahNum != 0 &&
            (rawSurahNum == expectedSurah || MushafIndex.SURAH_START_PAGES.getOrNull(rawSurahNum - 1) == page)
        // When the position came from the audio record, its own surah is the precise one: a surah can start on a
        // page and the listener stopped a few pages later, and the page alone only knows the surah it starts
        // (Gemini review, 24 Dec). Only trusted while it really covers this page.
        val fromAudio = readPage == 0 && audio != null && audio.page == page && audio.surah in 1..114 &&
            (audio.surah == expectedSurah || MushafIndex.SURAH_START_PAGES.getOrNull(audio.surah - 1) == page)
        val surahNum = when {
            fromAudio -> audio!!.surah
            surahMatchesPage -> rawSurahNum
            else -> expectedSurah
        }
        val readSurahName = Json.string(read?.get("surahName"))
        val rawSurahName = cleanText(if (readPage != 0 && !readSurahName.isNullOrEmpty()) readSurahName else Json.string(surah["name"]))
        val audioSurahName = audio?.surahName?.takeIf { fromAudio && it.isNotBlank() }
        val surahName = when {
            audioSurahName != null -> audioSurahName
            surahMatchesPage && rawSurahName.isNotEmpty() -> rawSurahName
            else -> cleanText(WorshipData.SURAHS.getOrNull(surahNum - 1)?.name)
        }
        return WirdResume(
            page = page,
            surahNum = surahNum,
            surahName = surahName,
            audio = audio,
            bookmarked = bookmarks.contains(page),
            at = Json.number(read?.get("at"))?.toLong() ?: 0L
        )
    }

    /**
     * Item 16 (2026-12-09): the one page «كمّل من هنا» must open — the saved resume page, or 0 when the
     * person never read. Callers fall back to the stored last page, never to 1: page 1 is Al-Fatiha, and
     * a reader who never opened the Mushaf must not be dropped at its start by a default.
     */
    fun wirdResumePage(store: WorshipStore?, now: Instant): Int = readWirdResume(store, now)?.page ?: 0

    /**
     * The web's `stripSurahPrefix` (wirdResume.js:170-176): a stored name often arrives as «سورة البقرة», and both
     * labels below print the word «سورة» themselves. The comparison runs on the mark-stripped first word, because
     * the stored copy can carry a diacritic on the س.
     */
    private fun stripSurahPrefix(name: String): String {
        val text = cleanText(name).trim()
        if (text.isEmpty()) return ""
        val words = text.split(Regex("\\s+"))
        val first = words.first().replace(AR_MARKS, "")
        return if (first == "سورة" && words.size > 1) words.drop(1).joinToString(" ") else text
    }

    /**
     * The line under the home card's title: «سورة البقرة», or «تابع من حيث وقفت» when there is no name. The card
     * prints the page in its own badge, so the number never appears a second time here (wirdResume.js:181-188,
     * Ahmed 8 Dec: the card showed 294 as a badge and «صفحة 294» under it).
     */
    fun wirdSurahLabel(resume: WirdResume?): String {
        if (resume == null || resume.page == 0) return ""
        val surah = stripSurahPrefix(cleanText(resume.surahName, 40))
        // Both strings come from the chrome dictionary, so the English home gets «Surah …» and «Continue where you
        // left off» instead of an Arabic line in an English card; the Arabic output is unchanged.
        return if (surah.isNotEmpty()) WorshipChrome.tr("سورة {name}", mapOf("name" to surah))
        else WorshipChrome.tr("تابع من حيث وقفت")
    }

    /** Short label for the home card, e.g. «صفحة 42 · سورة البقرة». */
    fun wirdResumeLabel(resume: WirdResume?): String {
        if (resume == null || resume.page == 0) return ""
        // The stored name sometimes arrives as «سورة البقرة», so the label is stripped before it goes into a
        // template that already says «سورة» — otherwise the line reads «صورة سورة البقرة». Both dictionaries
        // carry these two keys with the same placeholders; the lane decides, and this file is the worship lane.
        val surah = stripSurahPrefix(cleanText(resume.surahName, 40))
        return if (surah.isNotEmpty()) {
            WorshipChrome.tr("صفحة {page} · سورة {surah}", mapOf("page" to resume.page, "surah" to surah))
        } else {
            WorshipChrome.tr("صفحة {page}", mapOf("page" to resume.page))
        }
    }
}
