package eg.rafeeq.app.prayer

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class FastingReminder(val title: String, val detail: String, val kind: String)

/** worshipHelpers.js getFastingReminder. With no timezone JS uses the device weekday; the device is taken as Africa/Cairo. */
object Fasting {
    fun reminder(hijri: String?, now: Instant, timezone: String?): FastingReminder? {
        val parts = (hijri ?: "").split("-").map { it.toDoubleOrNull() }
        val hDay = (parts.getOrNull(0)?.takeIf { !it.isNaN() && it != 0.0 } ?: 0.0).toInt()
        val hMonth = (parts.getOrNull(1)?.takeIf { !it.isNaN() && it != 0.0 } ?: 0.0).toInt()
        val zone = ZoneId.of(if (timezone.isNullOrEmpty()) "Africa/Cairo" else timezone)
        val wd = LocalDate.ofInstant(now, zone).dayOfWeek.let { if (it == DayOfWeek.SUNDAY) 0 else it.value } // 0=Sun
        if (hMonth == 9) return FastingReminder("شهر رمضان المبارك", "نسأل الله أن يتقبل صيامكم وقيامكم.", "ramadan")
        if (hMonth == 12 && hDay == 9) return FastingReminder("صيام يوم عرفة", "يكفّر السنة الماضية والباقية بإذن الله.", "arafah")
        if ((hMonth == 12 && hDay in 10..13) || (hMonth == 10 && hDay == 1)) return null
        if (hMonth == 1 && hDay == 10) return FastingReminder("صيام يوم عاشوراء", "يكفّر السنة الماضية، ويُستحب صيام تاسوعاء أو الحادي عشر معه.", "ashura")
        if (hMonth == 1 && hDay == 9) return FastingReminder("تاسوعاء (وغداً عاشوراء)", "فرصة لصيام يومي تاسوعاء وعاشوراء.", "ashura")
        if (hDay in 13..15) return FastingReminder("الأيام البيض ($hDay هجرياً)", "من صيام ثلاثة أيام من كل شهر، كصيام الدهر.", "white")
        if (hDay == 12) return FastingReminder("غداً بداية الأيام البيض (13 هجرياً)", "ذكّر نفسك بصيام 13 و14 و15 من الشهر الهجري.", "white")
        if (wd == 1 || wd == 4) return FastingReminder(if (wd == 1) "صيام الاثنين" else "صيام الخميس", "تُعرض الأعمال يومي الاثنين والخميس.", "sunnah")
        if (wd == 0 || wd == 3) return FastingReminder(if (wd == 0) "غداً الاثنين" else "غداً الخميس", "سُنة مستحبة — انوِ الصيام قبل الفجر.", "sunnah")
        return null
    }
}
