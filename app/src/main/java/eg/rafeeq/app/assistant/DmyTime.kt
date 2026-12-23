package eg.rafeeq.app.assistant

import java.time.Instant
import java.time.ZoneId

/** utils/dateFormat.js dmyTime(value) with time on: "dd/mm/yyyy h:mm ص|م" in Cairo time, Latin digits. Null for a missing value. */
object DmyTime {
    private val CAIRO = ZoneId.of("Africa/Cairo")
    fun format(ms: Long?): String {
        if (ms == null) return ""
        val t = Instant.ofEpochMilli(ms).atZone(CAIRO)
        val h12 = (t.hour % 12).let { if (it == 0) 12 else it }
        // Latin digits, as this class promises and the web's dmyTime emits: the default locale printed Arabic-Indic
        // ones on ar_EG, and a value that has to match the web then never matched.
        val day = eg.rafeeq.app.i18n.GregorianMonths.dateAr(t.dayOfMonth, t.monthValue, t.year)
            ?: "%d/%d/%d".format(java.util.Locale.US, t.dayOfMonth, t.monthValue, t.year)
        return "%s %d:%02d %s".format(java.util.Locale.US, day, h12, t.minute, if (t.hour < 12) "ص" else "م")
    }
}
