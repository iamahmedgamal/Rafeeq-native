package eg.rafeeq.app.product

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.storage.Stored
import eg.rafeeq.app.storage.StoredRead
import eg.rafeeq.app.sync.SyncOwner

@Composable
internal fun ExpenseReview(services: AppServices, draft: EntryDraft, close: () -> Unit, submit: (String) -> Unit) {
    val day = ExpensesLog.cairoDateKey(services.clock())
    val category = eg.rafeeq.app.i18n.ExpensesChrome.tr(ExpensesLog.catOf(draft.category).label)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(Everyday.review) },
        text = { Text(listOf(day, draft.amount + " EGP", category, draft.note).joinToString("\n")) },
        dismissButton = { eg.rafeeq.app.ui.kit.RfAction(Everyday.cancel, onClick = close, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true) },
        confirmButton = { eg.rafeeq.app.ui.kit.RfAction(Everyday.save, onClick = { submit(day) }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Primary, small = true) }
    )
}

internal fun saveDraft(services: AppServices, owner: String?, draft: EntryDraft, day: String): Boolean = runCatching {
    synchronized(SyncOwner) {
        if (owner != services.auth.user?.uid) return@synchronized false
        val store = eg.rafeeq.app.lanes.KvExpenses(services.store)
        val now = services.clock()
        val state = ExpensesLog.loadExpensesState(store, now)
        if (state is Stored.Broken) return@synchronized false
        val rows = StoredRead.valueOrEmpty(state)
        val row = ExpensesLog.makeExpense(draft.amount, draft.category, draft.note, day, now).entry
            ?: return@synchronized false
        ExpensesLog.saveIfCurrent(listOf(row) + rows, store, rows) == ExpensesLog.SaveResult.SAVED
    }
}.getOrDefault(false)
