package eg.rafeeq.app
import eg.rafeeq.app.ui.home.HomePrayerText
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Test
class HomePrayerTextTest {
    @Test fun place() {
        assertEquals("الجيزة", HomePrayerText.place(false, false, false, null, null, "Giza"))
        assertEquals("Foo", HomePrayerText.place(false, false, false, null, null, "Foo"))
        assertEquals("القاهرة", HomePrayerText.place(false, false, false, null, "Cairo", null))
        assertEquals("طنطا", HomePrayerText.place(true, true, true, "طنطا", "x", null))
        assertEquals("القاهرة", HomePrayerText.place(true, true, true, "موقعك الحالي", "القاهرة", null))
        assertEquals("حسب موقع الجهاز", HomePrayerText.place(true, false, false, null, "GPS", null))
        assertEquals("حسب موقع الجهاز", HomePrayerText.place(true, false, false, null, null, null))
    }
    @Test fun fastingLine() {
        assertEquals("صيام غدًا الاثنين · سُنة مستحبة", HomePrayerText.fastingLine("sunnah", "غداً الاثنين"))
        assertEquals("صيام غدًا الخميس · سُنة مستحبة", HomePrayerText.fastingLine("sunnah", "غداً الخميس"))
        // The current WorshipHelpers eve title, and either tanwin spelling,
        // compose to the same line — never «صيام صيام غدًا…».
        assertEquals("صيام غدًا الاثنين · سُنة مستحبة", HomePrayerText.fastingLine("sunnah", "صيام غدًا الاثنين"))
        assertEquals("صيام غدًا الخميس · سُنة مستحبة", HomePrayerText.fastingLine("sunnah", "صيام غداً الخميس"))
        assertEquals("صيام غدًا الاثنين · سُنة مستحبة", HomePrayerText.fastingLine("sunnah", "غدًا الاثنين"))
        assertEquals("صيام الخميس · سُنة مستحبة", HomePrayerText.fastingLine("sunnah", "صيام الخميس"))
        assertEquals("صيام الاثنين · سُنة مستحبة", HomePrayerText.fastingLine("sunnah", "صيام الاثنين"))
        assertEquals("شهر رمضان المبارك", HomePrayerText.fastingLine("ramadan", "شهر رمضان المبارك"))
    }
    @Test fun fastingLineMatchesTheActualWeekday() {
        // Ahmed, 2026-12-14 (Monday): «صيام الاثنين», never «غدًا» — even if the
        // reminder title arriving here still says tomorrow.
        assertEquals(
            "صيام الاثنين · سُنة مستحبة",
            HomePrayerText.fastingLine("sunnah", "غداً الاثنين", DayOfWeek.MONDAY),
        )
        assertEquals(
            "صيام الاثنين · سُنة مستحبة",
            HomePrayerText.fastingLine("sunnah", "صيام الاثنين", DayOfWeek.MONDAY),
        )
        assertEquals(
            "صيام غدًا الاثنين · سُنة مستحبة",
            HomePrayerText.fastingLine("sunnah", "صيام الاثنين", DayOfWeek.SUNDAY),
        )
        assertEquals(
            "صيام الخميس · سُنة مستحبة",
            HomePrayerText.fastingLine("sunnah", "غداً الخميس", DayOfWeek.THURSDAY),
        )
        assertEquals(
            "صيام غدًا الخميس · سُنة مستحبة",
            HomePrayerText.fastingLine("sunnah", "صيام الخميس", DayOfWeek.WEDNESDAY),
        )
    }
    @Test fun liveLineCorrectsAndDropsStaleFastingLines() {
        assertEquals(
            "صيام الاثنين · سُنة مستحبة",
            HomePrayerText.liveLine("صيام غدًا الاثنين · سُنة مستحبة", DayOfWeek.MONDAY),
        )
        assertEquals(
            "صيام غدًا الاثنين · سُنة مستحبة",
            HomePrayerText.liveLine("صيام الاثنين · سُنة مستحبة", DayOfWeek.SUNDAY),
        )
        // Stale: a Monday line on Tuesday drops so the date line can show.
        assertEquals(null, HomePrayerText.liveLine("صيام الاثنين · سُنة مستحبة", DayOfWeek.TUESDAY))
        // Occasions pass through untouched.
        assertEquals(
            "جمعة مباركة · نور سورة الكهف",
            HomePrayerText.liveLine("جمعة مباركة · نور سورة الكهف", DayOfWeek.FRIDAY),
        )
        assertEquals(
            "عيد الفطر · كل سنة وأنتم طيبين",
            HomePrayerText.liveLine("عيد الفطر · كل سنة وأنتم طيبين", DayOfWeek.MONDAY),
        )
        assertEquals(null, HomePrayerText.liveLine(null, DayOfWeek.MONDAY))
    }
    @Test fun fallbackLineIsWeekdayAndHijriOnly() {
        // No occasion/fast: «الثلاثاء · 26 جمادى الآخرة 1448» — no numeric
        // Gregorian date crowding the card (Ahmed delegated the choice).
        // Same content, and one place to break (main, 25 Dec): the weekday keeps the separator, the Hijri date is one
        // unbreakable run, so at a large text size the year cannot end up alone on a line under the date.
        val n = HomePrayerText.NBSP
        val line = HomePrayerText.fallbackLine("الثلاثاء", "26 جمادى الآخرة 1448")
        assertEquals("الثلاثاء${n}· 26${n}جمادى${n}الآخرة${n}1448", line)
        assertEquals("exactly one breakable space", 1, line.count { it == ' ' })
    }

    @Test fun hijri() {
        assertEquals("20 جمادى الآخرة 1448", HomePrayerText.hijri("2026-12-04", "20-06-1448", "2026-12-04", "dev"))
        assertEquals("dev", HomePrayerText.hijri("2026-12-03", "20-06-1448", "2026-12-04", "dev"))
        assertEquals("dev", HomePrayerText.hijri("2026-12-04", "", "2026-12-04", "dev"))
    }
}
