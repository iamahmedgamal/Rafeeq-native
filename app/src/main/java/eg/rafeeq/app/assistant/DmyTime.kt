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
        return "%02d/%02d/%04d %d:%02d %s".format(t.dayOfMonth, t.monthValue, t.year, h12, t.minute, if (t.hour < 12) "ص" else "م")
    }
}
