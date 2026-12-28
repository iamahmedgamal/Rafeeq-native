package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome

import java.time.DayOfWeek

/** HomeHub.jsx:172-175 prayerPlace and :188-190 hijriToday, as pure functions. */
object HomePrayerText {
    fun place(locationIsGps: Boolean, weatherIsGps: Boolean, weatherCoordMatches: Boolean, weatherCity: String?, gov: String?, city: String?): String =
        if (locationIsGps) {
            if (weatherIsGps && weatherCoordMatches && weatherCity != "موقعك الحالي" && !weatherCity.isNullOrEmpty()) weatherCity
            else if (!gov.isNullOrEmpty() && !Regex("GPS|موقعك الحالي").containsMatchIn(gov)) gov
            else HomeProfileChrome.tr("حسب موقع الجهاز")
        } else eg.rafeeq.app.worship.PrayerCities.label(if (!city.isNullOrEmpty()) city else gov)

    /**
     * The prayer card's live line for a voluntary-fast reminder. Tomorrow's fast reads
     * «صيام غدًا الاثنين · سُنة مستحبة» — one short line, occasion first, reason after
     * the dot. Today's fast reads «صيام الاثنين · سُنة مستحبة», never «غدًا».
     * Every other reminder keeps its own title.
     */
    fun fastingLine(kind: String, title: String): String =
        if (kind == "sunnah") sunnahFastLine(title)
            ?: HomeProfileChrome.tr("{title} · سُنة مستحبة", mapOf("title" to (title)))
        else title

    /**
     * The canonical Monday/Thursday line for every title shape that has ever
     * named that fast — «غدًا الاثنين» (the current eve title), with or without the
     * «· سُنة مستحبة» suffix a composed line already carries — or null when
     * [title] names neither day. One rule, shared by [fastingLine] and by
     * HomeTime.occasion, so a stale or raw reminder can never read
     * differently on the card depending on which path composed it.
     */
    fun sunnahFastLine(title: String): String? {
        val clean = title.trim().removeSuffix("· سُنة مستحبة").trim()
        val dayName = when {
            clean.endsWith("الاثنين") -> "الاثنين"
            clean.endsWith("الخميس") -> "الخميس"
            else -> return null
        }
        return when (clean) {
            // One spelling on the way out (reviewer, 20 Dec): the line this composes says «غدًا» — tanwin on the
            // alef — and there is no second output form. The bare-alef spellings stay in the match only because
            // reminders stored by an older build carry them as input; dropping that match would take the line off
            // a reminder the person already has. Nothing new is ever composed with the bare-alef form.
            "غدًا $dayName", "غداً $dayName", "صيام غدًا $dayName", "صيام غداً $dayName" ->
                HomeProfileChrome.tr("صيام غدًا {dayName} · سُنة مستحبة", mapOf("dayName" to (HomeProfileChrome.tr(dayName))))
            "صيام $dayName" ->
                HomeProfileChrome.tr("صيام {dayName} · سُنة مستحبة", mapOf("dayName" to (HomeProfileChrome.tr(dayName))))
            else -> null
        }
    }

    /**
     * The same line checked against the actual weekday (Ahmed, 2026-12-14: on Monday
     * the card must read «صيام الاثنين · سُنة مستحبة», not «غدًا»). The reminder title
     * and the displayed day can disagree — a stale cache, a midnight rollover — so
     * the weekday decides: Monday/Thursday is today's fast, Sunday/Wednesday is
     * tomorrow's. Any other day, or a title naming neither, keeps [fastingLine].
     */
    fun fastingLine(kind: String, title: String, today: DayOfWeek): String {
        if (kind != "sunnah") return fastingLine(kind, title)
        val dayName = when {
            title.contains("الاثنين") -> "الاثنين"
            title.contains("الخميس") -> "الخميس"
            else -> return fastingLine(kind, title)
        }
        val isToday = (dayName == "الاثنين" && today == DayOfWeek.MONDAY) ||
            (dayName == "الخميس" && today == DayOfWeek.THURSDAY)
        val isTomorrow = (dayName == "الاثنين" && today == DayOfWeek.SUNDAY) ||
            (dayName == "الخميس" && today == DayOfWeek.WEDNESDAY)
        return when {
            isToday -> HomeProfileChrome.tr("صيام {dayName} · سُنة مستحبة", mapOf("dayName" to (HomeProfileChrome.tr(dayName))))
            isTomorrow -> HomeProfileChrome.tr("صيام غدًا {dayName} · سُنة مستحبة", mapOf("dayName" to (HomeProfileChrome.tr(dayName))))
            else -> fastingLine(kind, title)
        }
    }

    /**
     * A live line already composed upstream, re-checked against [today]: a Monday
     * line that still says «غدًا الاثنين» (or a Sunday line missing it) is corrected
     * in place; Eid/Friday/date lines pass through untouched. This is the guard the
     * prayer card applies at render time, so the wording is right for the day the
     * user is actually looking at.
     */
    fun liveLine(line: String?, today: DayOfWeek): String? {
        if (line == null) return null
        val dayName = when {
            line.contains("الاثنين") && line.contains("صيام") -> "الاثنين"
            line.contains("الخميس") && line.contains("صيام") -> "الخميس"
            else -> return line
        }
        val relevant = (dayName == "الاثنين" && today in setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY)) ||
            (dayName == "الخميس" && today in setOf(DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY))
        // A Monday fast line still showing on Tuesday is stale: drop it and let
        // the caller fall back to the date line instead of showing a wrong day.
        val isTomorrow = (dayName == "الاثنين" && today == DayOfWeek.SUNDAY) ||
            (dayName == "الخميس" && today == DayOfWeek.WEDNESDAY)
        return when {
            isTomorrow -> HomeProfileChrome.tr("صيام غدًا {dayName} · سُنة مستحبة", mapOf("dayName" to (HomeProfileChrome.tr(dayName))))
            relevant -> HomeProfileChrome.tr("صيام {dayName} · سُنة مستحبة", mapOf("dayName" to (HomeProfileChrome.tr(dayName))))
            else -> null
        }
    }

    /**
     * The live line when there is no occasion/fast to name (Ahmed delegated the
     * choice, 2026-12-15): weekday + Hijri date, «الثلاثاء · 26 جمادى الآخرة 1448».
     * The alternatives were weighed and dropped: Gregorian+Hijri was long and the
     * numeric Gregorian date is already on the phone itself, so it crowded the
     * calm card without adding anything; Hijri alone lost the weekday, which is
     * what ties the line to today; place+Hijri repeated the place the weather
     * strip directly under the card already names; empty left a dead gap in a
     * card whose whole point is that it is alive. Weekday+Hijri is short, changes
     * every day, and is the date this card's own world runs on.
     */
    /** U+00A0: a space that is part of the word, not a place to break the line. */
    const val NBSP = "\u00A0"

    /**
     * Weekday and Hijri date as one line that breaks in one place (main, 25 Dec, from the 2.0x frame): at a large text
     * size the hijri date split inside itself - «الجمعة · 16 رجب» and then «1448» alone under it, the year hanging off
     * the end of a sentence it belongs to. The weekday keeps the separator (so «·» never ends a line on its own), the
     * hijri's own spaces are non-breaking (so the date is one run), and the only place left to break is between them.
     */
    fun fallbackLine(weekday: String, hijri: String): String =
        weekday + NBSP + "· " + hijri.replace(" ", NBSP)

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
    var label = if (surah != null) HomeProfileChrome.tr("صفحة {page} · سورة {surah}", mapOf("page" to (page), "surah" to (surah))) else HomeProfileChrome.tr("صفحة {page}", mapOf("page" to (page)))
    if (audioAyah != null && audioPage == page) label += HomeProfileChrome.tr(" · آخر تلاوة آية {audioAyah}", mapOf("audioAyah" to (audioAyah)))
    return label
}

/** Collapse whitespace, trim, then cut to [max] characters (JS cleanText). */
private fun cleanWirdText(value: String, max: Int = 40): String =
    value.split(Regex("\\s+")).joinToString(" ").trim().take(max)

/** «سورة الكهف» names the surah once; the label adds «سورة» itself. */
private fun stripSurahPrefix(value: String): String = value.removePrefix("سورة").trim()
