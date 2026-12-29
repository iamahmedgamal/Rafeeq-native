package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome

import java.util.Locale

object HomeTime {
    fun countdown(now: Long, target: Long): String {
        val seconds = ((target - now).coerceAtLeast(0L) + 999L) / 1000L
        return "%d:%02d:%02d".format(Locale.US, seconds / 3600, seconds / 60 % 60, seconds % 60)
    }

    /**
     * Hours and minutes, no seconds. The home card ticked every second and
     * printed a stopwatch (Muse, 2026-12-19: «عدّاد بالثواني»); a countdown to
     * a prayer is read in minutes, and a per-second redraw is noise on a card
     * whose point is calm. Rounds up, so the last minute never reads 0:00.
     */
    /**
     * The countdown in words (main, 25 Dec, from the ten-shot review): «5 س 56 د». A raw 05:56:21 on the card
     * does not say whether that is five hours or five minutes, and the person reading it should not have to
     * work it out. Rounds up like [countdownMinutes], and drops the hours when there are none.
     */
    fun countdownWords(now: Long, target: Long): String {
        val minutes = ((target - now).coerceAtLeast(0L) + 59_999L) / 60_000L
        val hours = minutes / 60
        val rest = minutes % 60
        return if (hours > 0) "$hours س $rest د" else "$rest د"
    }

    /**
     * The countdown to the second (Ahmed's voice note, 29 Dec 2026, relayed by main): «عد تنازلى بالثوانى» on the
     * home card, not «5 س 56 د». Hours are dropped below the hour, so the number is «5:22» most of the day and
     * «1:05:22» only when there is an hour left. Western digits, one leading zero on the seconds.
     */
    fun countdownSeconds(now: Long, target: Long): String {
        val left = (target - now).coerceAtLeast(0L) / 1000L
        val hours = left / 3600L
        val minutes = (left % 3600L) / 60L
        val seconds = left % 60L
        return if (hours > 0) {
            java.lang.String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            java.lang.String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun countdownMinutes(now: Long, target: Long): String {
        val minutes = ((target - now).coerceAtLeast(0L) + 59_999L) / 60_000L
        return "%d:%02d".format(Locale.US, minutes / 60, minutes % 60)
    }

    fun remaining(now: Long, start: Long?, target: Long): Float? {
        if (start == null || start >= target) return null
        return ((target - now).toDouble() / (target - start)).coerceIn(0.0, 1.0).toFloat()
    }

    // Mirrors the web source of truth (src/utils/occasions.js HIJRI_OCCASIONS +
    // src/utils/liveLine.js order) so the card never says two different things
    // about one day. Card text is `card · cardDetail`, tomorrow text is
    // «غدًا tomorrow · tomorrowDetail», exactly as liveLineForDay composes them.
    private data class Occasion(val card: String, val tomorrow: String)
    // A getter, not lazy (main, 25 Dec): `by lazy` only moved the freeze from class load to first use, so a person
    // who switched to English after the home screen had drawn still read the occasion names in Arabic for the rest
    // of the process. Sixteen tr() calls live in these two maps; both are rebuilt on every read now, the same shape
    // TicketStore.LOAD_ERROR uses.
    private data class Maps(
        val hijri: Map<Pair<Int, Int>, Occasion>,
        val national: Map<String, String>,
    )

    // Built once per language, not on every read (main, 25 Dec): sixteen tr() calls lived in two getters, so every
    // occasion lookup on the home screen rebuilt both maps. `by lazy` is wrong here - it freezes whichever language
    // was current at first use - so the key is the language itself.
    // The write is deliberately a plain reference store, not a lock: if two threads build at the same moment, one
    // wins and the other stores the same value over it. That is intended - do not "fix" it with a lock on this hot
    // path, where the value is immutable and identical for the same language.
    @Volatile private var entry: Pair<String, Maps>? = null

    private val maps: Maps get() {
        val lang = eg.rafeeq.app.i18n.Strings.lang
        entry?.let { (builtIn, cached) -> if (builtIn == lang) return cached }
        val built = Maps(buildHijri(), buildNational())
        entry = lang to built
        return built
    }

    private val hijriOccasions: Map<Pair<Int, Int>, Occasion> get() = maps.hijri

    private val nationalOccasions: Map<String, String> get() = maps.national

    private fun buildHijri(): Map<Pair<Int, Int>, Occasion> = mapOf(
        (1 to 1) to Occasion(HomeProfileChrome.tr("رأس السنة الهجرية"), HomeProfileChrome.tr("غدًا رأس السنة الهجرية")),
        (1 to 9) to Occasion(HomeProfileChrome.tr("تاسوعاء · صيامه سُنة"), HomeProfileChrome.tr("غدًا تاسوعاء · صيامه سُنة")),
        (1 to 10) to Occasion(HomeProfileChrome.tr("عاشوراء · يكفّر سنة"), HomeProfileChrome.tr("غدًا عاشوراء · يكفّر سنة")),
        (3 to 12) to Occasion(HomeProfileChrome.tr("المولد النبوي"), HomeProfileChrome.tr("غدًا المولد النبوي")),
        (9 to 1) to Occasion(HomeProfileChrome.tr("رمضان كريم · الشهر بدأ"), HomeProfileChrome.tr("غدًا أول رمضان")),
        (10 to 1) to Occasion(HomeProfileChrome.tr("عيد فطر مبارك · كل عام بخير"), HomeProfileChrome.tr("غدًا عيد الفطر · كل عام بخير")),
        (10 to 2) to Occasion(HomeProfileChrome.tr("عيد الفطر · تاني يوم"), HomeProfileChrome.tr("غدًا عيد الفطر · كل عام بخير")),
        (10 to 3) to Occasion(HomeProfileChrome.tr("عيد الفطر · تالت يوم"), HomeProfileChrome.tr("غدًا عيد الفطر · كل عام بخير")),
        (12 to 9) to Occasion(HomeProfileChrome.tr("يوم عرفة · يكفّر سنتين"), HomeProfileChrome.tr("غدًا يوم عرفة · يكفّر سنتين")),
        (12 to 10) to Occasion(HomeProfileChrome.tr("عيد أضحى مبارك · كل عام بخير"), HomeProfileChrome.tr("غدًا عيد الأضحى · كل عام بخير")),
        (12 to 11) to Occasion(HomeProfileChrome.tr("عيد الأضحى · تاني يوم"), HomeProfileChrome.tr("غدًا عيد الأضحى · كل عام بخير")),
        (12 to 12) to Occasion(HomeProfileChrome.tr("عيد الأضحى · تالت يوم"), HomeProfileChrome.tr("غدًا عيد الأضحى · كل عام بخير")),
        (12 to 13) to Occasion(HomeProfileChrome.tr("عيد الأضحى · رابع يوم"), HomeProfileChrome.tr("غدًا عيد الأضحى · كل عام بخير")),
    )

    // Labour Ministry list, same rows as web src/data/egyptHolidays.js
    // (HOLIDAYS_2026_REST is empty; 2027 rows below). Closure is confirmed by
    // cabinet decree, so the line carries that caveat, never plain «إجازة».
    private fun buildNational(): Map<String, String> = mapOf(
        "2027-01-07" to HomeProfileChrome.tr("عيد الميلاد المجيد"),
        "2027-01-25" to HomeProfileChrome.tr("عيد الشرطة وثورة 25 يناير"),
        "2027-04-25" to HomeProfileChrome.tr("عيد تحرير سيناء"),
        "2027-05-01" to HomeProfileChrome.tr("عيد العمال"),
        "2027-05-03" to HomeProfileChrome.tr("شم النسيم"),
        "2027-06-30" to HomeProfileChrome.tr("ثورة 30 يونيو"),
        "2027-07-23" to HomeProfileChrome.tr("ثورة 23 يوليو"),
        "2027-10-06" to HomeProfileChrome.tr("عيد القوات المسلحة"),
    )

    private fun occasionOn(hijri: String): Occasion? {
        val parts = hijri.trim().split("-")
        val day = parts.firstOrNull()?.toIntOrNull() ?: return null
        val month = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return hijriOccasions[month to day]
    }

    // liveLine.js order: 1 occasion today, 2 national today, 3 fasting
    // reminder, 4 occasion tomorrow, 5 Friday (same words as the Friday
    // notification and the web line).
    fun occasion(
        hijri: String,
        friday: Boolean,
        reminder: String?,
        dateKey: String = "",
        tomorrowHijri: String = "",
        resolved: Boolean = false,
        tomorrowResolved: Boolean = false,
    ): String? {
        // Dar al-Ifta gate (web liveLine.js): an unsettled day never names an occasion.
        if (resolved) occasionOn(hijri)?.let { return it.card }
        nationalOccasions[dateKey]?.let { return HomeProfileChrome.tr("{it} · الإجازة بقرار", mapOf("it" to (it))) }
        // Defensive, same rule as HomePrayerText.fastingLine: a raw or stale
        // Monday/Thursday title («غداً الاثنين» from an older build, or the
        // current «صيام غدًا الاثنين» without its suffix) reads as the one
        // canonical line; every other reminder passes through as composed.
        reminder?.takeIf { it.isNotBlank() }?.let { return HomePrayerText.sunnahFastLine(it) ?: it }
        if (tomorrowResolved) occasionOn(tomorrowHijri)?.let { return it.tomorrow }
        if (friday) return HomeProfileChrome.tr("جمعة مباركة · متنساش سورة الكهف")
        return null
    }
}
