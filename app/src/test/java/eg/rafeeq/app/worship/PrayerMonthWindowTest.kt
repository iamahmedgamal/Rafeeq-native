package eg.rafeeq.app.worship

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The pair of months the screen asks the provider for, on the days where the old `monthValue - 1` went wrong. */
class PrayerMonthWindowTest {

    @Test
    fun `on 7 December the request covers December and January`() {
        assertEquals(
            listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1)),
            PrayerMonthWindow.months(LocalDate.of(2026, 12, 7)),
        )
    }

    @Test
    fun `on the last day of December it still covers December and January`() {
        assertEquals(
            listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1)),
            PrayerMonthWindow.months(LocalDate.of(2026, 12, 31)),
        )
    }

    @Test
    fun `on 15 January it covers January and February`() {
        assertEquals(
            listOf(YearMonth.of(2026, 1), YearMonth.of(2026, 2)),
            PrayerMonthWindow.months(LocalDate.of(2026, 1, 15)),
        )
    }

    @Test
    fun `the window never starts in the month before today`() {
        val start = PrayerMonthWindow.start(LocalDate.of(2026, 12, 7))
        assertEquals(YearMonth.of(2026, 12), start)
        assertNotEquals(YearMonth.of(2026, 11), start)
    }
}
