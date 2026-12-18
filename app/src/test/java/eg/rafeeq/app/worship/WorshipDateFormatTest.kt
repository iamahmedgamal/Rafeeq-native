package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorshipDateFormatTest {
    @Test fun providerReadableDateBecomesArabic() {
        assertEquals("13 ديسمبر 2026", WorshipDateFormat.arabicDate("13 Dec 2026"))
        assertEquals("13 ديسمبر 2026", WorshipDateFormat.arabicDate("Dec 13, 2026"))
    }

    @Test fun isoAndDmyBecomeArabic() {
        assertEquals("13 ديسمبر 2026", WorshipDateFormat.arabicDate("2026-12-13"))
        assertEquals("13 ديسمبر 2026", WorshipDateFormat.arabicDate("13/12/2026"))
        assertEquals("1 يناير 2027", WorshipDateFormat.arabicDate("2027-01-01"))
    }

    @Test fun emptyIsNullAndUnknownPassesThrough() {
        assertNull(WorshipDateFormat.arabicDate(null))
        assertNull(WorshipDateFormat.arabicDate("  "))
        assertEquals("not a date", WorshipDateFormat.arabicDate("not a date"))
    }
}
