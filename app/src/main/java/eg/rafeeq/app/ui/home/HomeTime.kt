package eg.rafeeq.app.ui.home

import java.util.Locale

object HomeTime {
    fun countdown(now: Long, target: Long): String {
        val seconds = ((target - now).coerceAtLeast(0L) + 999L) / 1000L
        return "%02d:%02d:%02d".format(Locale.US, seconds / 3600, seconds / 60 % 60, seconds % 60)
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
    private val hijriOccasions = mapOf(
        (1 to 1) to Occasion("رأس السنة الهجرية", "غدًا رأس السنة الهجرية"),
        (1 to 9) to Occasion("تاسوعاء · صيامه سُنة", "غدًا تاسوعاء · صيامه سُنة"),
        (1 to 10) to Occasion("عاشوراء · يكفّر سنة", "غدًا عاشوراء · يكفّر سنة"),
        (3 to 12) to Occasion("المولد النبوي", "غدًا المولد النبوي"),
        (9 to 1) to Occasion("رمضان كريم · الشهر بدأ", "غدًا أول رمضان"),
        (10 to 1) to Occasion("عيد فطر مبارك · كل عام بخير", "غدًا عيد الفطر · كل عام بخير"),
        (10 to 2) to Occasion("عيد الفطر · تاني يوم", "غدًا عيد الفطر · كل عام بخير"),
        (10 to 3) to Occasion("عيد الفطر · تالت يوم", "غدًا عيد الفطر · كل عام بخير"),
        (12 to 9) to Occasion("يوم عرفة · يكفّر سنتين", "غدًا يوم عرفة · يكفّر سنتين"),
        (12 to 10) to Occasion("عيد أضحى مبارك · كل عام بخير", "غدًا عيد الأضحى · كل عام بخير"),
        (12 to 11) to Occasion("عيد الأضحى · تاني يوم", "غدًا عيد الأضحى · كل عام بخير"),
        (12 to 12) to Occasion("عيد الأضحى · تالت يوم", "غدًا عيد الأضحى · كل عام بخير"),
        (12 to 13) to Occasion("عيد الأضحى · رابع يوم", "غدًا عيد الأضحى · كل عام بخير"),
    )

    // Labour Ministry list, same rows as web src/data/egyptHolidays.js
    // (HOLIDAYS_2026_REST is empty; 2027 rows below). Closure is confirmed by
    // cabinet decree, so the line carries that caveat, never plain «إجازة».
    private val nationalOccasions = mapOf(
        "2027-01-07" to "عيد الميلاد المجيد",
        "2027-01-25" to "عيد الشرطة وثورة 25 يناير",
        "2027-04-25" to "عيد تحرير سيناء",
        "2027-05-01" to "عيد العمال",
        "2027-05-03" to "شم النسيم",
        "2027-06-30" to "ثورة 30 يونيو",
        "2027-07-23" to "ثورة 23 يوليو",
        "2027-10-06" to "عيد القوات المسلحة",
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
    ): String? {
        occasionOn(hijri)?.let { return it.card }
        nationalOccasions[dateKey]?.let { return "$it · الإجازة بقرار" }
        reminder?.takeIf { it.isNotBlank() }?.let { return it }
        occasionOn(tomorrowHijri)?.let { return it.tomorrow }
        if (friday) return "جمعة مباركة · لا تنسَ سورة الكهف"
        return null
    }
}
