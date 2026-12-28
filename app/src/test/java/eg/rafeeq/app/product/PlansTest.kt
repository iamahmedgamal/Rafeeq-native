package eg.rafeeq.app.product

import eg.rafeeq.app.worship.Khatma
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PlansTest {
    private val d = LocalDate.of(2026, 12, 28)

    @Test fun khatmaRedistributesWhatIsLeftOverTheRemainingDays() {
        val r = Khatma.rebalance(currentPage = 200, endDate = d.plusDays(9), today = d)
        assertEquals(10, r.daysLeft); assertEquals(Khatma.TOTAL_PAGES - 200, r.pagesLeft)
        assertEquals(Math.ceil((Khatma.TOTAL_PAGES - 200) / 10.0).toInt(), r.perDay)
        assertFalse(r.finished)
    }

    @Test fun khatmaPastEndDateIsOneDayAndFinishedIsFinished() {
        assertEquals(1, Khatma.rebalance(10, d.minusDays(3), d).daysLeft)
        assertTrue(Khatma.rebalance(Khatma.TOTAL_PAGES, d, d).finished)
    }

    @Test fun numbersThatAreNotNumbersHaveNoAnswer() {
        val bad = SavingsPlan.projection(Double.NaN, 0.0, 100.0, d)
        assertNull(bad.monthsToGo); assertNull(bad.remaining); assertNull(bad.arrival); assertFalse(bad.reached)
        assertNull(SavingsPlan.projection(100.0, 0.0, Double.POSITIVE_INFINITY, d).monthsToGo)
        assertNull(SavingsPlan.neededPerMonth(Double.NaN, 0.0, d.plusMonths(3), d))
        assertNull(SavingsPlan.monthsSavedByExtra(12000.0, 2000.0, 1000.0, Double.NaN, d))
    }

    @Test fun aWithdrawalCostsMonthsAndIsNeverReportedAsASaving() {
        assertEquals(-2, SavingsPlan.monthsSavedByExtra(12000.0, 2000.0, 1000.0, -2000.0, d))
    }

    @Test fun savingsProjectionAndExtra() {
        val p = SavingsPlan.projection(12000.0, 2000.0, 1000.0, d)
        assertEquals(10, p.monthsToGo); assertEquals(d.plusMonths(10), p.arrival)
        assertNull(SavingsPlan.projection(100.0, 0.0, 0.0, d).monthsToGo)
        assertTrue(SavingsPlan.projection(100.0, 100.0, 0.0, d).reached)
        assertEquals(2, SavingsPlan.monthsSavedByExtra(12000.0, 2000.0, 1000.0, 2000.0, d))
        assertEquals(1000.0, SavingsPlan.neededPerMonth(12000.0, 2000.0, d.plusMonths(10), d)!!, 0.01)
        assertNull(SavingsPlan.neededPerMonth(100.0, 0.0, d.minusDays(1), d))
    }
}
