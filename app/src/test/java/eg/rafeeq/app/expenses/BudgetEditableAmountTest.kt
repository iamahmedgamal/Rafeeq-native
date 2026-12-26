package eg.rafeeq.app.expenses

import org.junit.Assert.*
import org.junit.Test

class BudgetEditableAmountTest {
    @Test fun arabicDecimalAndLatinNumbersRemainExact() {
        assertEquals("12.5", BudgetTotals.editableAmount("١٢٫٥"))
        assertEquals("1234.56", BudgetTotals.editableAmount("١٬٢٣٤٫٥٦"))
        assertEquals("1234.56", BudgetTotals.editableAmount("1,234.56"))
        assertEquals(12.5, BudgetTotals.positiveEditableAmount(BudgetTotals.editableAmount("١٢٫٥"))!!, 0.0)
    }
    @Test fun invalidPastesDoNotChangeToDifferentPositiveAmounts() {
        assertNull(BudgetTotals.editableAmount("-100"))
        assertNull(BudgetTotals.editableAmount("12.3.4"))
        assertNull(BudgetTotals.editableAmount("abc100"))
        assertNull(BudgetTotals.positiveEditableAmount("12.."))
    }
    @Test fun displayAndPersistedInputHaveSameBoundAndReopen() {
        val clipped = BudgetTotals.editableAmount("1234567890123")
        assertEquals("123456789012", clipped)
        assertEquals(clipped, BudgetTotals.editableStoredAmount(clipped))
        assertEquals(123456789012.0, BudgetTotals.positiveEditableAmount(clipped)!!, 0.0)
    }
    @Test fun oldExponentStoredByDoubleToStringRecoversWithoutNewExponent() {
        assertEquals("123456789", BudgetTotals.editableStoredAmount("1.23456789E8"))
        assertEquals("123456789012", BudgetTotals.editableStoredAmount("1.23456789012E11"))
        assertEquals("", BudgetTotals.editableStoredAmount("1E999"))
    }
    @Test fun emptyPartialAndNonfiniteAreNeverInventedTotals() {
        assertEquals("", BudgetTotals.editableAmount(""))
        assertEquals("0.", BudgetTotals.editableAmount("."))
        assertEquals(12.0, BudgetTotals.positiveEditableAmount("12.")!!, 0.0)
        assertNull(BudgetTotals.positiveEditableAmount("0."))
        assertNull(BudgetTotals.positiveEditableAmount("9".repeat(400)))
    }
}