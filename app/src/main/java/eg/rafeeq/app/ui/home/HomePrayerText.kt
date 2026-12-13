package eg.rafeeq.app.ui.home

/** HomeHub.jsx:172-175 prayerPlace and :188-190 hijriToday, as pure functions. */
object HomePrayerText {
    fun place(locationIsGps: Boolean, weatherIsGps: Boolean, weatherCoordMatches: Boolean, weatherCity: String?, gov: String?, city: String?): String =
        if (locationIsGps) {
            if (weatherIsGps && weatherCoordMatches && weatherCity != "موقعك الحالي" && !weatherCity.isNullOrEmpty()) weatherCity
            else if (!gov.isNullOrEmpty() && !Regex("GPS|موقعك الحالي").containsMatchIn(gov)) gov
            else "حسب موقع الجهاز"
        } else eg.rafeeq.app.worship.PrayerCities.label(if (!city.isNullOrEmpty()) city else gov)

    /**
     * The prayer card's live line for a voluntary-fast reminder. Tomorrow's fast reads
     * «صيام غدًا الاثنين · سُنة مستحبة» — one short line, occasion first in gold, reason after the dot.
     * Every other reminder keeps its own title.
     */
    fun fastingLine(kind: String, title: String): String =
        if (kind == "sunnah" && title.startsWith("غداً")) "صيام ${title.replace("غداً", "غدًا")} · سُنة مستحبة"
        else if (kind == "sunnah") "$title · سُنة مستحبة"
        else title

    /** Cache date wins when it is today's; the device Umm al-Qura date otherwise. */
    fun hijri(cacheDateKey: String?, cacheHijri: String?, todayKey: String, device: String): String =
        if (cacheDateKey == todayKey && !cacheHijri.isNullOrEmpty()) DateText.hijriApiToWords(cacheHijri) else device
}

/**
 * utils/wirdResume.js wirdResumeLabel, as a pure function: the surah name is cleaned (whitespace
 * collapsed, cut to 40 characters) with a leading «سورة» stripped, then the page is named, and an
 * audio ayah is named only when the saved audio sits on the same page. Restored because the
 * WirdLabelTest spec — and the resume UX — needs the one rule in one place.
 */
fun wirdResumeLabel(page: Int, surahName: String?, audioAyah: Int? = null, audioPage: Int? = null): String {
    if (page == 0) return ""
    val surah = surahName?.let { cleanWirdText(it) }?.let { stripSurahPrefix(it) }?.takeIf { it.isNotEmpty() }
    var label = if (surah != null) "صفحة $page · سورة $surah" else "صفحة $page"
    if (audioAyah != null && audioPage == page) label += " · آخر تلاوة آية $audioAyah"
    return label
}

/** Collapse whitespace, trim, then cut to [max] characters (JS cleanText). */
private fun cleanWirdText(value: String, max: Int = 40): String =
    value.split(Regex("\\s+")).joinToString(" ").trim().take(max)

/** «سورة الكهف» names the surah once; the label adds «سورة» itself. */
private fun stripSurahPrefix(value: String): String = value.removePrefix("سورة").trim()
