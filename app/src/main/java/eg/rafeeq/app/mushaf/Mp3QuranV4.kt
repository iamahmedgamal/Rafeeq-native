package eg.rafeeq.app.mushaf

import java.io.IOException
import java.net.URLEncoder

/**
 * mp3quran API v4 — the catalogue the listening path reads from.
 *
 * VERIFIED LIVE 2026-12-21 (curl, real responses kept in
 * `app/src/test/resources/mp3quran/`):
 *  - base is `https://api.mp3quran.net/v4`, NOT `mp3quran.net/api/v4`
 *    (that one answers 404; the old `mp3quran.net/api/v3` still works but
 *    carries no per-word timing).
 *  - `GET /v4/reciters?q=hussary` -> `data[]` of `{id, code, name,
 *    name_latin, recitation_count}`, `meta.catalogue_version`.
 *  - `GET /v4/recitations?reciter=<code>` -> `data[]` of
 *    `{code, reciter{code,name}, riwayahs[], style, has_ayah_timings,
 *    coverage{complete,surahs[]}, audio{base,files{original}}}`.
 *  - `GET /v4/recitations/<code>/surahs/<n>` -> `data{surah, duration_ms,
 *    timings["ayah","word","letter","phoneme"], files.original.url}`.
 *  - `GET .../surahs/<n>/ayah-timings` -> `data.ayahs[[ayah,start_ms,end_ms]]`.
 *  - `GET .../surah-timings`/`.../word-timings?ayah=<n>` ->
 *    `data.words[[ayah,word,start_ms,end_ms,occurrence]]`.
 *
 * THE URL RULE (the one that would have broken us a week later): the audio
 * URL comes from the payload, `files.original.url`. The docs' example shows
 * `cdn.mp3quran.net/audio/<code>/001.mp3`, while the live answer for
 * `mahmoud-husary/r1` is `server13.mp3quran.net/husr/001.mp3`. Never build
 * the host from a template; [Recitation.audioBase] + the `{surah:03d}.mp3`
 * template is kept only as a second try when the per-surah call itself fails.
 *
 * No key, no account, no cost. Every call is a plain GET through [MushafHttp]
 * (the module's existing java.net.HttpURLConnection seam), so this class is
 * unit-testable on a plain JVM and adds no dependency.
 */
class Mp3QuranV4(
    private val http: MushafHttp,
    private val timeoutMs: Int = 20_000
) {

    /** One reciter as the catalogue lists it. [code] is the permanent id to store. */
    data class Reciter(
        val code: String,
        val nameAr: String,
        val nameLatin: String,
        val recitationCount: Int
    )

    /** One recitation of one reciter: a riwayah + style, its coverage and audio base. */
    data class Recitation(
        val code: String,
        val reciterCode: String,
        val reciterNameAr: String,
        val riwayahNameAr: String?,
        val style: String?,
        val hasAyahTimings: Boolean,
        val complete: Boolean,
        val surahs: List<Int>,
        val audioBase: String?,
        val fileTemplate: String?
    ) {
        /** True when this recitation carries audio for [surah]. */
        fun covers(surah: Int): Boolean = complete || surahs.contains(surah)
    }

    /** What one surah file offers: its URL, its length, and the timing levels it carries. */
    data class SurahAudio(
        val surah: Int,
        val durationMs: Long?,
        val levels: Set<TimingLevel>,
        val url: String,
        val bytes: Long?
    )

    enum class TimingLevel { AYAH, WORD, LETTER, PHONEME }

    /** `[ayah, start_ms, end_ms]`. Ayah 0 is the basmalah, -1 the isti'adhah. */
    data class AyahSpan(val ayah: Int, val startMs: Long, val endMs: Long)

    /** `[ayah, word_position, start_ms, end_ms, occurrence]`. */
    data class WordSpan(
        val ayah: Int,
        val word: Int,
        val startMs: Long,
        val endMs: Long,
        val occurrence: Int
    )

    /** A fetch that failed, with the reason a person can be shown later. */
    sealed interface Outcome<out T> {
        data class Ok<T>(val value: T) : Outcome<T>
        data class Failed(val reason: String) : Outcome<Nothing>
    }

    /**
     * One page of the reciter list. The API answers at most 200 rows per call
     * (`limit must be between 1 and 200`) and hands the rest through
     * `links.next`, which is a path like `/v4/reciters?limit=200&cursor=...`
     * to resolve against [API_HOST] — NOT against [API_BASE], or the path
     * doubles and the API answers 404.
     */
    data class ReciterPage(val rows: List<Reciter>, val nextUrl: String?)

    // ---- fetches (each one: GET the endpoint, then parse with the same parser the tests use) ----

    fun reciters(query: String? = null): Outcome<List<Reciter>> =
        fetch(recitersUrl(query), ::parseReciters)

    /** One page of reciters, with the link to the next page when there is one. */
    fun recitersPage(
        query: String? = null,
        limit: Int = 200,
        cursorUrl: String? = null
    ): Outcome<ReciterPage> {
        val url = cursorUrl ?: recitersUrl(query, limit)
        val text = getText(url) ?: return Outcome.Failed("تعذر الوصول لقائمة القراء")
        val json = Mp3QuranJson.parse(text)
        val rows = parseReciters(text)
        if (rows.isEmpty()) return Outcome.Failed("قائمة القراء رجعت فاضي")
        val next = json.path("links", "next").asString()?.takeIf { it.isNotBlank() }
        return Outcome.Ok(ReciterPage(rows, next?.let(::absoluteUrl)))
    }

    /**
     * The whole reciter list, following `links.next` for at most [maxPages]
     * pages (2 pages at 200 a page today: 246 reciters, checked 2026-12-21).
     * Stops early on a failed page and keeps what it already has, so a flaky
     * second page shortens the list instead of emptying it.
     */
    fun allReciters(query: String? = null, maxPages: Int = 10): Outcome<List<Reciter>> {
        val collected = LinkedHashMap<String, Reciter>()
        var url: String? = recitersUrl(query, 200)
        var pages = 0
        var lastFailure: String? = null
        while (url != null && pages < maxPages.coerceIn(1, 50)) {
            val page = when (val outcome = recitersPage(query, 200, url)) {
                is Outcome.Ok -> outcome.value
                is Outcome.Failed -> {
                    lastFailure = outcome.reason
                    break
                }
            }
            page.rows.forEach { collected[it.code] = it }
            url = page.nextUrl
            pages++
        }
        if (collected.isEmpty()) return Outcome.Failed(lastFailure ?: "قائمة القراء رجعت فاضي")
        return Outcome.Ok(collected.values.toList())
    }

    fun recitations(reciterCode: String): Outcome<List<Recitation>> =
        fetch(recitationsUrl(reciterCode), ::parseRecitations)

    fun surahAudio(recitationCode: String, surah: Int): Outcome<SurahAudio> =
        when (val text = getText(surahUrl(recitationCode, surah))) {
            null -> Outcome.Failed("تعذر الوصول لقائمة الصوت")
            else -> parseSurahAudio(text)?.let { Outcome.Ok(it) }
                ?: Outcome.Failed("رد غير مفهوم من مصدر الصوت")
        }

    /**
     * جسم توقيتات الآيات كما رجع من المصدر (نص). مخزن الصوت بيحتفظ بالنص ده عشان المشغل
     * الأوفلاين يعيد تحليله من غير شبكة — [ayahTimings] بيرجّع المحلّل.
     */
    fun ayahTimingsJson(recitationCode: String, surah: Int): String? =
        getText(ayahTimingsUrl(recitationCode, surah))

    fun ayahTimings(recitationCode: String, surah: Int): Outcome<List<AyahSpan>> =
        fetch(ayahTimingsUrl(recitationCode, surah), ::parseAyahTimings)

    fun wordTimings(recitationCode: String, surah: Int, ayah: Int): Outcome<List<WordSpan>> =
        fetch(wordTimingsUrl(recitationCode, surah, ayah), ::parseWordTimings)

    private fun <T> fetch(url: String, parse: (String) -> List<T>): Outcome<List<T>> {
        val text = getText(url) ?: return Outcome.Failed("تعذر الوصول للمصدر")
        val rows = parse(text)
        return if (rows.isEmpty()) Outcome.Failed("المصدر رجع فاضي") else Outcome.Ok(rows)
    }

    private fun getText(url: String): String? = try {
        val result = http.get(url, null, null, timeoutMs)
        val body = result.stream?.use { it.readBytes().toString(Charsets.UTF_8) }
        if (result.status in 200..299) body else null
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    // ---- parsing (public: the tests feed the real captured responses straight in) ----

    fun parseReciters(json: String): List<Reciter> =
        Mp3QuranJson.parse(json).field("data").asArr().mapNotNull { row ->
            val code = row.field("code").asString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Reciter(
                code = code,
                nameAr = row.field("name").asString().orEmpty(),
                nameLatin = row.field("name_latin").asString().orEmpty(),
                recitationCount = row.field("recitation_count").asInt() ?: 0
            )
        }

    fun parseRecitations(json: String): List<Recitation> =
        Mp3QuranJson.parse(json).field("data").asArr().mapNotNull { row ->
            val code = row.field("code").asString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val coverage = row.field("coverage")
            Recitation(
                code = code,
                reciterCode = row.path("reciter", "code").asString().orEmpty(),
                reciterNameAr = row.path("reciter", "name").asString().orEmpty(),
                riwayahNameAr = row.field("riwayahs").asArr().firstOrNull()?.field("name").asString(),
                style = row.field("style").asString(),
                hasAyahTimings = row.field("has_ayah_timings").asBool() ?: false,
                complete = coverage.field("complete").asBool() ?: false,
                surahs = coverage.field("surahs").asArr().mapNotNull { it.asInt() },
                audioBase = row.path("audio", "base").asString(),
                fileTemplate = row.path("audio", "files", "original").asString()
            )
        }

    fun parseSurahAudio(json: String): SurahAudio? {
        val data = Mp3QuranJson.parse(json).field("data").asObj() ?: return null
        val surah = data.fields["surah"]?.asInt() ?: return null
        val url = data.fields["files"].path("original", "url").asString()
            ?.takeIf { it.startsWith("https://") } ?: return null
        val levels = data.fields["timings"].asArr()
            .mapNotNull { raw -> levelOf(raw.asString()) }
            .toSet()
        return SurahAudio(
            surah = surah,
            durationMs = data.fields["duration_ms"]?.asLong()?.takeIf { it > 0 },
            levels = levels,
            url = url,
            bytes = data.fields["files"].path("original", "bytes")?.asLong()
        )
    }

    fun parseAyahTimings(json: String): List<AyahSpan> =
        Mp3QuranJson.parse(json).path("data", "ayahs").asArr().mapNotNull { row ->
            val cells = row.asArr()
            if (cells.size < 3) return@mapNotNull null
            val ayah = cells[0].asInt() ?: return@mapNotNull null
            val start = cells[1].asLong() ?: return@mapNotNull null
            val end = cells[2].asLong() ?: return@mapNotNull null
            if (end <= start) null else AyahSpan(ayah, start, end)
        }

    fun parseWordTimings(json: String): List<WordSpan> =
        Mp3QuranJson.parse(json).path("data", "words").asArr().mapNotNull { row ->
            val cells = row.asArr()
            if (cells.size < 4) return@mapNotNull null
            val ayah = cells[0].asInt() ?: return@mapNotNull null
            val word = cells[1].asInt() ?: return@mapNotNull null
            val start = cells[2].asLong() ?: return@mapNotNull null
            val end = cells[3].asLong() ?: return@mapNotNull null
            if (end <= start) null
            else WordSpan(ayah, word, start, end, cells.getOrNull(4)?.asInt() ?: 1)
        }

    private fun levelOf(name: String?): TimingLevel? = when (name) {
        "ayah" -> TimingLevel.AYAH
        "word" -> TimingLevel.WORD
        "letter" -> TimingLevel.LETTER
        "phoneme" -> TimingLevel.PHONEME
        else -> null
    }

    companion object {
        /** Live base, verified 2026-12-21. `mp3quran.net/api/v4` is a 404. */
        const val API_BASE = "https://api.mp3quran.net/v4"

        /** Host the `links.next` paths resolve against. */
        const val API_HOST = "https://api.mp3quran.net"

        fun recitersUrl(query: String? = null, limit: Int? = null): String {
            val q = query?.trim().orEmpty()
            val params = buildList {
                if (q.isNotEmpty()) add("q=" + URLEncoder.encode(q, "UTF-8"))
                if (limit != null) add("limit=" + limit.coerceIn(1, 200))
            }
            val suffix = if (params.isEmpty()) "" else "?" + params.joinToString("&")
            return "$API_BASE/reciters$suffix"
        }

        /** `/v4/reciters?limit=200&cursor=...` -> the full URL to call. */
        fun absoluteUrl(path: String): String =
            if (path.startsWith("http")) path
            else if (path.startsWith("/")) API_HOST + path
            else "$API_HOST/$path"

        fun recitationsUrl(reciterCode: String): String =
            "$API_BASE/recitations?reciter=" + URLEncoder.encode(reciterCode, "UTF-8")

        /** [recitationCode] keeps its slash: the API addresses a recitation as `reciter/r1`. */
        fun surahUrl(recitationCode: String, surah: Int): String =
            "$API_BASE/recitations/${encodeCode(recitationCode)}/surahs/${surah.coerceIn(1, 114)}"

        fun ayahTimingsUrl(recitationCode: String, surah: Int): String =
            surahUrl(recitationCode, surah) + "/ayah-timings"

        fun wordTimingsUrl(recitationCode: String, surah: Int, ayah: Int): String =
            surahUrl(recitationCode, surah) + "/word-timings?ayah=$ayah"

        /**
         * Second-try URL from the recitation's own base + template, used only
         * when the per-surah call failed. Returns null when the payload gave
         * neither, so a caller never falls back to a guessed host.
         */
        fun fallbackAudioUrl(recitation: Recitation, surah: Int): String? {
            val base = recitation.audioBase?.takeIf { it.isNotBlank() } ?: return null
            val template = recitation.fileTemplate?.takeIf { it.isNotBlank() } ?: return null
            val padded = surah.coerceIn(1, 114).toString().padStart(3, '0')
            val file = template
                .replace("{surah:03d}", padded)
                .replace("{surah}", padded)
            return if (base.endsWith("/")) base + file else "$base/$file"
        }

        private fun encodeCode(code: String): String =
            code.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }
}
