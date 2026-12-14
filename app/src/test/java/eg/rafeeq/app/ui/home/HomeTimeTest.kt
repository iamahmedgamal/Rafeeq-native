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
        assertTrue(HomeTime.occasion("01-10-1448",true,"")!!.contains("الفطر"))
        assertTrue(HomeTime.occasion("11-12-1448",false,null)!!.contains("الأضحى"))
        assertTrue(HomeTime.occasion("",true,null)!!.contains("الكهف"))
        assertTrue(HomeTime.occasion("",true,null)!!.contains("جمعة مباركة"))
        // Arafah/Ramadan on a Friday beats the weekly Friday line.
        assertEquals("صيام يوم عرفة", HomeTime.occasion("09-12-1448",true,"صيام يوم عرفة"))
        assertEquals("شهر رمضان المبارك", HomeTime.occasion("05-09-1448",true,"شهر رمضان المبارك"))
        assertNull(HomeTime.occasion("",false,null))
    }
}
