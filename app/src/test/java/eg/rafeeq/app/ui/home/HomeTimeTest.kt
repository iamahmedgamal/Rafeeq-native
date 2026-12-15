package eg.rafeeq.app.ui.home

import org.junit.Assert.*
import org.junit.Test

class HomeTimeTest {
    @Test fun countdownRoundsUpAndStops() {
        assertEquals("01:23:00", HomeTime.countdown(0L, 4980000L))
        assertEquals("00:00:01", HomeTime.countdown(999L, 1000L))
        assertEquals("00:00:00", HomeTime.countdown(1100L, 1000L))
    }
    @Test fun remainingCountsDown() {
        assertEquals(1f, HomeTime.remaining(0, 0, 100))
        assertEquals(.25f, HomeTime.remaining(75, 0, 100))
        assertEquals(0f, HomeTime.remaining(110, 0, 100))
        assertNull(HomeTime.remaining(80, null, 100))
        assertNull(HomeTime.remaining(80, 100, 100))
    }
    @Test fun specialDaysWin() {
        assertEquals("عيد فطر مبارك · كل عام بخير", HomeTime.occasion("01-10-1448",true,""))
        assertEquals("عيد الأضحى · تاني يوم", HomeTime.occasion("11-12-1448",false,null))
        assertTrue(HomeTime.occasion("",true,null)!!.contains("الكهف"))
        assertTrue(HomeTime.occasion("",true,null)!!.contains("جمعة مباركة"))
        // Arafah/Ramadan on a Friday beats the weekly Friday line.
        assertEquals("يوم عرفة · يكفّر سنتين", HomeTime.occasion("09-12-1448",true,"صيام يوم عرفة"))
        assertEquals("شهر رمضان المبارك", HomeTime.occasion("05-09-1448",true,"شهر رمضان المبارك"))
        assertNull(HomeTime.occasion("",false,null))
        // Eid al-Fitr greeting holds 1-3 Shawwal, like Adha's 10-13.
        assertTrue(HomeTime.occasion("02-10-1448",false,null)!!.contains("الفطر"))
        assertTrue(HomeTime.occasion("03-10-1448",false,null)!!.contains("الفطر"))
        assertNull(HomeTime.occasion("04-10-1448",false,null))
        // Hijri new year, and Arafah by date even with no reminder text.
        assertTrue(HomeTime.occasion("01-01-1448",false,null)!!.contains("رأس السنة الهجرية"))
        assertEquals("يوم عرفة · يكفّر سنتين", HomeTime.occasion("09-12-1448",false,null))
    }

    @Test fun webParityOccasions() {
        // Same card text as web occasions.js for every Hijri occasion.
        assertEquals("رأس السنة الهجرية", HomeTime.occasion("01-01-1448",false,null))
        assertEquals("تاسوعاء · صيامه سُنة", HomeTime.occasion("09-01-1448",false,null))
        assertEquals("عاشوراء · يكفّر سنة", HomeTime.occasion("10-01-1448",false,null))
        assertEquals("المولد النبوي", HomeTime.occasion("12-03-1448",false,null))
        assertEquals("رمضان كريم · الشهر بدأ", HomeTime.occasion("01-09-1448",false,null))
        assertEquals("عيد فطر مبارك · كل عام بخير", HomeTime.occasion("01-10-1448",false,null))
        assertEquals("عيد الفطر · تاني يوم", HomeTime.occasion("02-10-1448",false,null))
        assertEquals("عيد الفطر · تالت يوم", HomeTime.occasion("03-10-1448",false,null))
        assertEquals("عيد أضحى مبارك · كل عام بخير", HomeTime.occasion("10-12-1448",false,null))
        assertEquals("عيد الأضحى · رابع يوم", HomeTime.occasion("13-12-1448",false,null))
        assertEquals("جمعة مباركة · لا تنسَ سورة الكهف", HomeTime.occasion("",true,null))
    }
    @Test fun tomorrowAndNationalAndPriority() {
        assertEquals("غدًا يوم عرفة · يكفّر سنتين",
            HomeTime.occasion("08-12-1448",false,null,tomorrowHijri="09-12-1448"))
        assertEquals("غدًا عيد الفطر · كل عام بخير",
            HomeTime.occasion("29-09-1448",false,null,tomorrowHijri="01-10-1448"))
        assertEquals("غدًا المولد النبوي",
            HomeTime.occasion("11-03-1448",false,null,tomorrowHijri="12-03-1448"))
        // National today with the decree caveat, beating Friday.
        assertEquals("ثورة 23 يوليو · الإجازة بقرار",
            HomeTime.occasion("",true,null,dateKey="2027-07-23"))
        assertEquals("عيد الشرطة وثورة 25 يناير · الإجازة بقرار",
            HomeTime.occasion("",false,null,dateKey="2027-01-25"))
        // Order: occasion > national > fasting > tomorrow > Friday.
        assertEquals("المولد النبوي",
            HomeTime.occasion("12-03-1448",true,"صيام",dateKey="2027-07-23",tomorrowHijri="01-10-1448"))
        assertEquals("ثورة 23 يوليو · الإجازة بقرار",
            HomeTime.occasion("",true,"صيام",dateKey="2027-07-23",tomorrowHijri="01-10-1448"))
        assertEquals("صيام الاثنين",
            HomeTime.occasion("",true,"صيام الاثنين",tomorrowHijri="01-10-1448"))
        assertEquals("غدًا عيد الفطر · كل عام بخير",
            HomeTime.occasion("",true,null,tomorrowHijri="01-10-1448"))
    }
}
