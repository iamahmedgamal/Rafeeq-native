package eg.rafeeq.app.ui.home

import org.junit.Assert.*
import org.junit.Test

class HomeTimeTest {
    @Test fun countdownRoundsUpAndStops() {
        assertEquals("1:23:00", HomeTime.countdown(0L, 4980000L))
        assertEquals("0:00:01", HomeTime.countdown(999L, 1000L))
        assertEquals("0:00:00", HomeTime.countdown(1100L, 1000L))
    }
    @Test fun remainingCountsDown() {
        assertEquals(1f, HomeTime.remaining(0, 0, 100))
        assertEquals(.25f, HomeTime.remaining(75, 0, 100))
        assertEquals(0f, HomeTime.remaining(110, 0, 100))
        assertNull(HomeTime.remaining(80, null, 100))
        assertNull(HomeTime.remaining(80, 100, 100))
    }
    @Test fun specialDaysWin() {
        assertEquals("عيد فطر مبارك · كل عام بخير", HomeTime.occasion("01-10-1448",true,"",resolved=true))
        assertEquals("عيد الأضحى · تاني يوم", HomeTime.occasion("11-12-1448",false,null,resolved=true))
        assertTrue(HomeTime.occasion("",true,null)!!.contains("الكهف"))
        assertTrue(HomeTime.occasion("",true,null)!!.contains("جمعة مباركة"))
        // Arafah/Ramadan on a Friday beats the weekly Friday line.
        assertEquals("يوم عرفة · يكفّر سنتين", HomeTime.occasion("09-12-1448",true,"صيام يوم عرفة",resolved=true))
        assertEquals("شهر رمضان المبارك", HomeTime.occasion("05-09-1448",true,"شهر رمضان المبارك",resolved=true))
        assertNull(HomeTime.occasion("",false,null))
        // Eid al-Fitr greeting holds 1-3 Shawwal, like Adha's 10-13.
        assertTrue(HomeTime.occasion("02-10-1448",false,null,resolved=true)!!.contains("الفطر"))
        assertTrue(HomeTime.occasion("03-10-1448",false,null,resolved=true)!!.contains("الفطر"))
        assertNull(HomeTime.occasion("04-10-1448",false,null,resolved=true))
        // Hijri new year, and Arafah by date even with no reminder text.
        assertTrue(HomeTime.occasion("01-01-1448",false,null,resolved=true)!!.contains("رأس السنة الهجرية"))
        assertEquals("يوم عرفة · يكفّر سنتين", HomeTime.occasion("09-12-1448",false,null,resolved=true))
    }

    @Test fun webParityOccasions() {
        // Same card text as web occasions.js for every Hijri occasion.
        assertEquals("رأس السنة الهجرية", HomeTime.occasion("01-01-1448",false,null,resolved=true))
        assertEquals("تاسوعاء · صيامه سُنة", HomeTime.occasion("09-01-1448",false,null,resolved=true))
        assertEquals("عاشوراء · يكفّر سنة", HomeTime.occasion("10-01-1448",false,null,resolved=true))
        assertEquals("المولد النبوي", HomeTime.occasion("12-03-1448",false,null,resolved=true))
        assertEquals("رمضان كريم · الشهر بدأ", HomeTime.occasion("01-09-1448",false,null,resolved=true))
        assertEquals("عيد فطر مبارك · كل عام بخير", HomeTime.occasion("01-10-1448",false,null,resolved=true))
        assertEquals("عيد الفطر · تاني يوم", HomeTime.occasion("02-10-1448",false,null,resolved=true))
        assertEquals("عيد الفطر · تالت يوم", HomeTime.occasion("03-10-1448",false,null,resolved=true))
        assertEquals("عيد أضحى مبارك · كل عام بخير", HomeTime.occasion("10-12-1448",false,null,resolved=true))
        assertEquals("عيد الأضحى · رابع يوم", HomeTime.occasion("13-12-1448",false,null,resolved=true))
        assertEquals("جمعة مباركة · متنساش سورة الكهف", HomeTime.occasion("",true,null))
    }
    @Test fun tomorrowAndNationalAndPriority() {
        assertEquals("غدًا يوم عرفة · يكفّر سنتين",
            HomeTime.occasion("08-12-1448",false,null,tomorrowHijri="09-12-1448",resolved=true,tomorrowResolved=true))
        assertEquals("غدًا عيد الفطر · كل عام بخير",
            HomeTime.occasion("29-09-1448",false,null,tomorrowHijri="01-10-1448",tomorrowResolved=true))
        assertEquals("غدًا المولد النبوي",
            HomeTime.occasion("11-03-1448",false,null,tomorrowHijri="12-03-1448",tomorrowResolved=true))
        // National today with the decree caveat, beating Friday.
        assertEquals("ثورة 23 يوليو · الإجازة بقرار",
            HomeTime.occasion("",true,null,dateKey="2027-07-23"))
        assertEquals("عيد الشرطة وثورة 25 يناير · الإجازة بقرار",
            HomeTime.occasion("",false,null,dateKey="2027-01-25"))
        // Order: occasion > national > fasting > tomorrow > Friday.
        assertEquals("المولد النبوي",
            HomeTime.occasion("12-03-1448",true,"صيام",dateKey="2027-07-23",tomorrowHijri="01-10-1448",resolved=true,tomorrowResolved=true))
        assertEquals("ثورة 23 يوليو · الإجازة بقرار",
            HomeTime.occasion("",true,"صيام",dateKey="2027-07-23",tomorrowHijri="01-10-1448",tomorrowResolved=true))
        assertEquals("صيام الاثنين · سُنة مستحبة",
            HomeTime.occasion("",true,"صيام الاثنين",tomorrowHijri="01-10-1448",tomorrowResolved=true))
        // Defensive unification with HomePrayerText.fastingLine: the old eve
        // title and the current one, raw or already composed, read the same.
        assertEquals("صيام غدًا الاثنين · سُنة مستحبة",
            HomeTime.occasion("",false,"غداً الاثنين"))
        assertEquals("صيام غدًا الخميس · سُنة مستحبة",
            HomeTime.occasion("",false,"صيام غدًا الخميس"))
        assertEquals("صيام غدًا الخميس · سُنة مستحبة",
            HomeTime.occasion("",false,"صيام غدًا الخميس · سُنة مستحبة"))
        // A non-sunnah reminder is never rewritten.
        assertEquals("شهر رمضان المبارك",
            HomeTime.occasion("",false,"شهر رمضان المبارك"))
        assertEquals("غدًا عيد الفطر · كل عام بخير",
            HomeTime.occasion("",true,null,tomorrowHijri="01-10-1448",tomorrowResolved=true))
    }

    @Test fun unsettledDayNamesNoOccasion() {
        // Dar al-Ifta gate: calculated Eid/Ramadan/Arafah stay silent until announced.
        assertNull(HomeTime.occasion("01-10-1448", false, null))
        assertNull(HomeTime.occasion("01-09-1448", false, null))
        assertNull(HomeTime.occasion("09-12-1448", false, null))
        assertNull(HomeTime.occasion("29-09-1448", false, null, tomorrowHijri = "01-10-1448"))
        // Friday line still shows on an unsettled Friday.
        assertEquals("جمعة مباركة · متنساش سورة الكهف", HomeTime.occasion("01-10-1448", true, null))
    }

    @Test fun fastingReminderEndsAtMaghrib() {
        // 2026-12-17 is a Thursday, 14th Monday, 16th Wednesday, 13th Sunday.
        val cairo = java.time.ZoneId.of("Africa/Cairo")
        fun at(day: String, hour: Int) =
            java.time.LocalDateTime.parse("${day}T${hour.toString().padStart(2, '0')}:00").atZone(cairo).toInstant()
        fun reminder(hijri: String, day: String, hour: Int, afterMaghrib: Boolean) =
            eg.rafeeq.app.worship.WorshipHelpers.getFastingReminder(
                hijri, at(day, hour), cairo, afterMaghrib = afterMaghrib,
            )?.title
        // The day itself says nothing on the message path (web parity): a Monday or a Thursday fast is named by
        // the eve notice the night before and by the card on the day, never a third time here.
        assertNull(reminder("01-06-1448", "2026-12-17", 16, false))
        assertNull(reminder("01-06-1448", "2026-12-17", 19, true))
        assertNull(reminder("01-06-1448", "2026-12-14", 16, false))
        assertNull(reminder("01-06-1448", "2026-12-14", 19, true))
        // Tomorrow's fast is still named on its eve, before and after Maghrib.
        // Muse's eve copy (19 Dec): the title is «غدًا الخميس» / «غدًا الاثنين»; the fast is named in the
        // detail line («سُنة مستحبة — انوِ الصيام قبل الفجر»), so «صيام» is not repeated in the title.
        assertEquals("غدًا الخميس", reminder("01-06-1448", "2026-12-16", 16, false))
        assertEquals("غدًا الخميس", reminder("01-06-1448", "2026-12-16", 19, true))
        assertEquals("غدًا الاثنين", reminder("01-06-1448", "2026-12-13", 19, true))
        // Dated fasts end at Maghrib too; Ramadan's month line does not.
        assertEquals("صيام يوم عرفة", reminder("09-12-1448", "2026-12-17", 16, false))
        assertNull(reminder("09-12-1448", "2026-12-17", 19, true))
        assertNull(reminder("10-01-1448", "2026-12-17", 19, true))
        assertNull(reminder("09-01-1448", "2026-12-17", 19, true))
        assertEquals("شهر رمضان المبارك", reminder("05-09-1448", "2026-12-17", 19, true))
        // White days roll to tomorrow's Hijri day after Maghrib; the 15th ends.
        assertTrue(reminder("13-06-1448", "2026-12-17", 16, false)!!.contains("13"))
        assertTrue(reminder("13-06-1448", "2026-12-17", 19, true)!!.contains("14"))
        assertNull(reminder("15-06-1448", "2026-12-17", 19, true))
        assertTrue(reminder("12-06-1448", "2026-12-17", 19, true)!!.contains("13"))
        // The card answers the morning question, and it is the only place that names today's sunnah fast.
        fun card(hijri: String, day: String, hour: Int) =
            eg.rafeeq.app.worship.WorshipHelpers.fastingForDay(hijri, at(day, hour), cairo)?.title
        assertEquals("صيام الخميس", card("01-06-1448", "2026-12-17", 9))
        assertEquals("صيام الاثنين", card("01-06-1448", "2026-12-14", 9))
        assertNull(card("01-06-1448", "2026-12-15", 9))
        // A dated fast stays the card's answer, and an eve notice wins over the day line.
        assertEquals("صيام يوم عرفة", card("09-12-1448", "2026-12-17", 9))
        assertEquals("غدًا الاثنين", card("01-06-1448", "2026-12-13", 19))
        // An unsettled day and an Eid day carry no fast suggestion, whatever the weekday.
        assertNull(eg.rafeeq.app.worship.WorshipHelpers.fastingForDay("20-06-1448", at("2026-12-14", 9), cairo, unresolved = true))
        assertNull(card("01-10-1448", "2026-12-14", 9))
    }
}
