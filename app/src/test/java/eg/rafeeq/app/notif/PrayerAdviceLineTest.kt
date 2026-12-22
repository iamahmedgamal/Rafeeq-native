package eg.rafeeq.app.notif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The one line under a prayer alert (Ahmed, 22 Dec: «رجّع الاتنين: العنوان الكامل + سطر نصيحة»).
 *
 * The rule is short enough to pin: Friday's dhuhr gets the Friday line, every other prayer gets the sentence the app
 * already carried, and the words come from the dictionary rather than from anything written here.
 */
class PrayerAdviceLineTest {

    private fun at(y: Int, m: Int, d: Int, h: Int = 12): Long =
        LocalDateTime.of(y, m, d, h, 0).atZone(ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli()

    @Test fun fridayDhuhrGetsTheFridayLine() {
        // 25 December 2026 is a Friday.
        val line = PrayerScheduler.adviceLine("dhuhr", at(2026, 12, 25))
        assertTrue("expected the Friday line, got «$line»", line.contains("الكهف"))
    }

    @Test fun fridayButNotDhuhrKeepsThePrayerLine() {
        val line = PrayerScheduler.adviceLine("asr", at(2026, 12, 25))
        assertTrue("expected the prayer line, got «$line»", line.contains("حافظ على صلاتك"))
    }

    @Test fun anyOtherDayKeepsThePrayerLine() {
        // 22 December 2026 is a Tuesday.
        for (prayer in listOf("fajr", "dhuhr", "asr", "maghrib", "isha")) {
            val line = PrayerScheduler.adviceLine(prayer, at(2026, 12, 22))
            assertEquals("$prayer on a Tuesday", true, line.contains("حافظ على صلاتك"))
        }
    }
}
