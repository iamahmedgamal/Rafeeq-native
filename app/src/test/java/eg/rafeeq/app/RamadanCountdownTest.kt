package eg.rafeeq.app

import eg.rafeeq.app.worship.HijriEgypt
import eg.rafeeq.app.worship.RamadanCountdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RamadanCountdownTest {
    private val announced = listOf(
        HijriEgypt.Start(1447, 9, "2026-02-19", "dar-al-ifta"),
        HijriEgypt.Start(1447, 10, "2026-03-20", "dar-al-ifta"),
    )

    @Test fun announcedStartCountsDownInsideWindow() {
        assertEquals(60, RamadanCountdown.daysUntil(LocalDate.parse("2025-12-21"), announced))
        assertEquals(1, RamadanCountdown.daysUntil(LocalDate.parse("2026-02-18"), announced))
    }

    @Test fun announcedStartStaysHiddenBeyondWindow() {
        assertNull(RamadanCountdown.daysUntil(LocalDate.parse("2025-12-20"), announced))
    }

    @Test fun hiddenDuringRamadanAndAfter() {
        assertNull(RamadanCountdown.daysUntil(LocalDate.parse("2026-02-19"), announced))
        assertNull(RamadanCountdown.daysUntil(LocalDate.parse("2026-03-10"), announced))
        // After Shawwal, with no next announced row, the calculated
        // calendar takes over — still far out here, so still hidden.
        assertNull(RamadanCountdown.daysUntil(LocalDate.parse("2026-03-25"), announced))
    }

    @Test fun calculatedFallbackReturnsEveryYear() {
        // No announced rows at all: the run-up still appears (Umm al-Qura
        // 1 Ramadan 1448 falls in February 2027), and Ramadan itself hides it.
        val before = RamadanCountdown.daysUntil(LocalDate.parse("2027-01-15"), emptyList())
        assertEquals(true, before != null && before in 1..60)
        assertNull(RamadanCountdown.daysUntil(LocalDate.parse("2027-02-20"), emptyList()))
        assertNull(RamadanCountdown.daysUntil(LocalDate.parse("2026-08-01"), emptyList()))
    }

    @Test fun labelsArabicAndEnglish() {
        assertEquals("فاضل يوم على رمضان", RamadanCountdown.label(1, false))
        assertEquals("فاضل يومين على رمضان", RamadanCountdown.label(2, false))
        assertEquals("فاضل 7 أيام على رمضان", RamadanCountdown.label(7, false))
        assertEquals("فاضل 45 يوم على رمضان", RamadanCountdown.label(45, false))
        assertEquals("1 day until Ramadan", RamadanCountdown.label(1, true))
        assertEquals("45 days until Ramadan", RamadanCountdown.label(45, true))
    }
}
