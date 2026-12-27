package eg.rafeeq.app.expenses

import eg.rafeeq.app.expenses.ui.ExpensesPrimaryAction
import eg.rafeeq.app.expenses.ui.expensesPrimaryAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The expenses screen has two «سجّل المصروف» buttons: one on the card that says the month has no spending yet, one
 * on the form. Until 27 Dec 2026 the card's only focused the amount field while the form's saved, under the same
 * label - a tap matched by text could land on the card's, leave 125 in the field, write nothing and raise no error.
 * These two checks are the cheap guard: one decision for both buttons, and no button that carries the save label
 * outside that decision.
 */
class ExpensesSaveActionTest {

    @Test fun aTypedAmountSavesFromEitherButton() {
        assertEquals(ExpensesPrimaryAction.SUBMIT, expensesPrimaryAction("125"))
        assertEquals(ExpensesPrimaryAction.SUBMIT, expensesPrimaryAction("125.50"))
        assertEquals(ExpensesPrimaryAction.SUBMIT, expensesPrimaryAction("٠٢٥"))
    }

    @Test fun anEmptyAmountGoesToTheFieldInsteadOfFailing() {
        assertEquals(ExpensesPrimaryAction.FOCUS_AMOUNT, expensesPrimaryAction(""))
        assertEquals(ExpensesPrimaryAction.FOCUS_AMOUNT, expensesPrimaryAction("   "))
    }

    private fun screenSource(): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, "eg/rafeeq/app/expenses/ui/ExpensesScreen.kt").readText()
    }

    @Test fun noSaveLabeledButtonSitsOutsideTheSharedDecision() {
        val src = screenSource()
        // A raw RfButton carrying the save label is exactly the shape that broke: it decides for itself.
        assertTrue(
            "the card's «سجّل المصروف» must go through ExpensesSaveButton, not its own RfButton",
            !src.contains("RfButton(ExpensesChrome.tr(\"سجّل المصروف\")"),
        )
        assertTrue(
            "the form's save button must go through ExpensesSaveButton too",
            !src.contains("RfButton(\n                ExpensesChrome.tr(if (editingId"),
        )
        assertEquals(
            "both call sites (card and form) use the shared button",
            2,
            Regex(Regex.escape("ExpensesSaveButton(ExpensesChrome.tr(")).findAll(src).count(),
        )
    }
}
