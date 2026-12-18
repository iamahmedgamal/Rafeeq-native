package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome

import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import java.util.Calendar
import java.util.Date

/** Port of utils/dateFormat.js: weekdayAr, dmyTime(time=false), hijriWords. Cairo time, Latin digits. */
object DateText {
    val HIJRI_MONTHS = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
    private val WEEKDAYS = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    private const val CAIRO = "Africa/Cairo"

    private fun cairoCal(d: Date): java.util.Calendar =
        java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone(CAIRO)).apply { time = d }

    fun weekdayAr(d: Date): String = HomeProfileChrome.tr(WEEKDAYS[cairoCal(d).get(Calendar.DAY_OF_WEEK) - 1])

    fun dmy(d: Date): String {
        val c = cairoCal(d)
        return "%02d/%02d/%d".format(java.util.Locale.US, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
    }

    fun todayLine(d: Date) = "${weekdayAr(d)} ${dmy(d)}"

    /** Umm al-Qura, same calendar as Intl islamic-umalqura in the legacy app. «24 جمادى الآخرة 1448» */
    fun hijriKey(d: Date): String {
        val h = IslamicCalendar(TimeZone.getTimeZone(CAIRO), android.icu.util.ULocale("ar"))
        h.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA)
        h.timeInMillis = d.time
        return "${h.get(Calendar.DAY_OF_MONTH)}-${h.get(Calendar.MONTH) + 1}-${h.get(Calendar.YEAR)}"
    }

    fun hijriWords(d: Date): String {
        val h = IslamicCalendar(TimeZone.getTimeZone(CAIRO), android.icu.util.ULocale("ar"))
        h.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA)
        h.timeInMillis = d.time
        return "${h.get(Calendar.DAY_OF_MONTH)} ${HomeProfileChrome.tr(HIJRI_MONTHS[h.get(Calendar.MONTH)])} ${h.get(Calendar.YEAR)}"
    }

    /** dateFormat.js hijriApiToWords: Aladhan «20-06-1448» to «20 جمادى الآخرة 1448»; anything else returns unchanged. */
    fun hijriApiToWords(str: String?): String {
        val v = str.orEmpty()
        val m = Regex("^(\\d{1,2})-(\\d{1,2})-(\\d{4})$").find(v.trim()) ?: return v
        val name = HIJRI_MONTHS.getOrNull(m.groupValues[2].toInt() - 1) ?: return v
        return "${m.groupValues[1].toInt()} ${HomeProfileChrome.tr(name)} ${m.groupValues[3]}"
    }
}
