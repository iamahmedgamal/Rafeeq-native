package eg.rafeeq.app
import eg.rafeeq.app.prayer.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
class PrayerStateTest {
    private fun day(k: String, f: String, d: String, a: String, m: String, i: String) =
        PrayerDay(k, mapOf("Fajr" to f, "Dhuhr" to d, "Asr" to a, "Maghrib" to m, "Isha" to i), "Africa/Cairo")
    private val d0 = day("2026-12-03", "05:08", "11:54", "14:42", "17:03", "18:25")
    private val d1 = day("2026-12-04", "05:09", "11:55", "14:42", "17:03", "18:25")
    private val d2 = day("2026-12-05", "05:10", "11:55", "14:43", "17:03", "18:26")
    // Expected: output of legacy getDatedPrayerState (node) for the same inputs: label, minsLeft, pct, todayKey.
    private val cases = listOf(
        listOf("2026-12-04T03:00:00Z", "الفجر", 9L, 99L, "2026-12-04"),
        listOf("2026-12-04T09:00:00Z", "الظهر", 55L, 86L, "2026-12-04"),
        listOf("2026-12-04T15:44:00Z", "العشاء", 41L, 50L, "2026-12-04"),
        listOf("2026-12-04T16:30:00Z", "الفجر", 640L, 1L, "2026-12-04"),
        listOf("2026-12-04T20:00:00Z", "الفجر", 430L, 33L, "2026-12-04"),
        listOf("2026-12-04T22:30:00Z", "الفجر", 280L, 57L, "2026-12-05"),
    )
    @Test fun matchesLegacyJs() {
        for (c in cases) {
            val s = PrayerState.state(d1, listOf(d0, d1, d2), Instant.parse(c[0] as String))
            assertEquals(c[0] as String, listOf(c[1], c[2], c[3], c[4]), listOf(s.next?.label, s.next?.minsLeft, s.progress?.pct, s.todayKey))
        }
    }
    @Test fun formatsTime() {
        assertEquals("12:05 ص|05:07 ص|12:00 م|01:30 م|11:59 م|—", listOf("00:05", "05:07", "12:00", "13:30", "23:59", "xx").joinToString("|") { PrayerState.formatPrayerTime(it) })
    }
    @Test fun remaining() {
        assertEquals("متبقي 2 س و 32 د|متبقي 39 د|متبقي 3 س", listOf(152L, 39L, 180L).joinToString("|") { PrayerState.remainingAr(it) })
    }
}
