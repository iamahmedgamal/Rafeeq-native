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
        // The property, not the formatting: a button that carries the save label has to be the shared one. The shape
        // that broke was a raw RfButton with its own onClick under that label, so its absence is what is guarded -
        // written whitespace-tolerant so a reformat cannot fail it, and a formatting-only failure cannot teach anyone
        // to delete the guard (main, 28 Dec 2026).
        val rawButtonWithSaveLabel = Regex(
            """RfButton\(\s*(?:text\s*=\s*)?ExpensesChrome\.tr\([^)]{0,80}سجّل المصروف""",
        )
        assertTrue(
            "a save-labelled RfButton must go through ExpensesSaveButton, not decide for itself",
            !rawButtonWithSaveLabel.containsMatchIn(src),
        )
        // And the two places that offer the save - the empty-month card and the form - must both be that button.
        val sharedCall = Regex("""ExpensesSaveButton\(\s*(?:text\s*=\s*)?ExpensesChrome\.tr\(""")
        assertEquals(
            "the card and the form must both use the shared button",
            2,
            sharedCall.findAll(src).count(),
        )
    }
}
