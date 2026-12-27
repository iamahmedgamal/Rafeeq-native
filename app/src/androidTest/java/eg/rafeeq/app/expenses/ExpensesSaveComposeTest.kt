package eg.rafeeq.app.expenses

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ui.ExpensesScreen
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The judge for the expenses save (main, 28 Dec 2026).
 *
 * Four screenshot runs could not answer whether pressing «سجّل المصروف» writes anything: each one
 * stopped on harness state (the launcher, a system dialog, the coach mark) and a frame that never
 * reached the form proves nothing either way. This runs the screen itself in the app process, with
 * no adb and no dialogs in the way, and asserts the two things that matter: a row reached the store
 * the screen writes to, and the total on the card reads the amount that was typed.
 *
 * It also pins the defect the review reported: the card's button and the form's button carried the
 * same label with different behaviour, so a tap matched by text could land on the one that saved
 * nothing. Both now go through ExpensesSaveButton, and the FIRST «سجّل المصروف» in the tree - the
 * card's - is what this test clicks.
 */
@RunWith(AndroidJUnit4::class)
class ExpensesSaveComposeTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theCardsSaveButtonWritesTheRowAndTheTotalShowsIt() {
        val services = AppServices()
        rule.setContent {
            RafeeqTheme(theme = "light") {
                ExpensesScreen(services = services, nav = NavState(), startAdd = false)
            }
        }
        // The amount field is the first text input on the screen.
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("125")
        // The card's «سجّل المصروف» is the first one in the tree: the button that used to only focus.
        rule.onAllNodesWithText("سجّل المصروف")[0].performClick()
        rule.waitForIdle()

        val stored = services.store.get(ExpensesLog.EXPENSES_KEY)
        assertTrue("nothing was written to ${ExpensesLog.EXPENSES_KEY}: $stored", stored != null && stored.contains("125"))
        val rows = ExpensesLog.loadExpenses(KvExpenses(services.store), java.time.Instant.now())
        assertTrue("the store holds no row of 125: $stored", rows.any { it.amount == 125.0 })
        // The total is drawn in more than one place (the month figure, today, the seven-day line), so this asks
        // whether 125.00 is on the screen at all rather than for exactly one node: run 52188763544 found 8 and
        // failed on the matcher, not on the app.
        assertTrue(
            "125.00 is not drawn anywhere on the screen after the save",
            rule.onAllNodesWithText("125.00", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }
}
