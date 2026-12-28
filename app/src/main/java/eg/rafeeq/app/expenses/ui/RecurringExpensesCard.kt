package eg.rafeeq.app.expenses.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.BudgetTotals
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.RecurringExpensesStore
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.onCardText

/**
 * Local recurring bills & subscriptions tracker inside Expenses.
 * Lets the user keep a list of fixed monthly items (rent, internet, subscriptions, installments)
 * and record each one into ExpensesLog with a single tap when due.
 */
@Composable
fun RecurringExpensesCard(
    services: AppServices,
    todayKey: String,
    onLog: (ExpensesLog.Expense) -> Unit,
) {
    val p = LocalRafeeq.current
    val monthKey = remember(todayKey) { todayKey.take(7) }
    var items by remember(services.store) { mutableStateOf(RecurringExpensesStore.read(services.store)) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var dayText by rememberSaveable { mutableStateOf("1") }

    fun saveList(next: List<RecurringExpensesStore.Item>) {
        items = next
        RecurringExpensesStore.write(services.store, next)
    }

    RfCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionTitle(ExpensesChrome.tr("المصروفات المتكررة"))
                MutedText(ExpensesChrome.tr("إيجار، نت، اشتراكات، أقساط — تتسجل بضغطة واحدة كل شهر."))
            }
            RfButtonSecondary(
                text = if (adding) ExpensesChrome.tr("إغلاق") else ExpensesChrome.tr("إضافة متكرر"),
                onClick = { adding = !adding },
            )
        }

        if (adding) {
            Spacer(Modifier.height(RafeeqSpacing.sm))
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 60) title = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(ExpensesChrome.tr("الاسم (مثل: فاتورة النت، الإيجار)")) },
                colors = rfFieldColors(),
            )
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw -> BudgetTotals.editableAmount(raw)?.let { amountText = it } },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text(ExpensesChrome.tr("المبلغ (ج.م)")) },
                    colors = rfFieldColors(),
                )
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { raw -> if (raw.length <= 2 && raw.all { it.isDigit() }) dayText = raw },
                    modifier = Modifier.width(104.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(ExpensesChrome.tr("يوم الشهر")) },
                    colors = rfFieldColors(),
                )
            }
            Spacer(Modifier.height(RafeeqSpacing.xs))
            val parsedAmount = amountText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
            RfButton(
                text = ExpensesChrome.tr("حفظ في المتكررة"),
                enabled = title.trim().isNotEmpty() && parsedAmount != null,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val amt = parsedAmount ?: return@RfButton
                    val due = dayText.toIntOrNull()?.coerceIn(1, 31) ?: 1
                    val id = "rec_" + System.currentTimeMillis()
                    saveList(items + RecurringExpensesStore.Item(id, title.trim(), amt, "bills", due))
                    title = ""; amountText = ""; dayText = "1"; adding = false
                },
            )
        }

        if (items.isNotEmpty()) {
            Spacer(Modifier.height(RafeeqSpacing.sm))
            val total = RecurringExpensesStore.totalMonthly(items)
            val pendingCount = RecurringExpensesStore.pendingForMonth(items, monthKey).size
            Text(
                ExpensesChrome.tr("الإجمالي الشهري: {total} ج.م · متبقي للتسجيل: {pending}", mapOf(
                    "total" to ltr(ExpensesLog.fmtMoney(total)),
                    "pending" to ltr("$pendingCount"),
                )),
                fontSize = RafeeqType.label,
                fontWeight = FontWeight.Bold,
                color = p.onCardText,
            )
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                items.forEach { item ->
                    val logged = item.isLoggedFor(monthKey)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold, color = p.onCardText)
                            MutedText(ExpensesChrome.tr("{amount} ج.م · يوم {day}", mapOf(
                                "amount" to ltr(ExpensesLog.fmtMoney(item.amount)),
                                "day" to ltr("${item.dueDay}"),
                            )))
                        }
                        if (logged) {
                            Text(
                                ExpensesChrome.tr("اتسجّل"),
                                fontSize = RafeeqType.caption,
                                fontWeight = FontWeight.Bold,
                                color = p.brandText,
                            )
                        } else {
                            RfButtonSecondary(
                                text = ExpensesChrome.tr("سجّل الآن"),
                                onClick = {
                                    val entry = ExpensesLog.makeExpense(
                                        item.amount.toString(),
                                        item.category,
                                        item.title,
                                        todayKey,
                                        services.clock(),
                                    ).entry ?: return@RfButtonSecondary
                                    onLog(entry)
                                    saveList(items.map { if (it.id == item.id) it.copy(lastLoggedMonth = monthKey) else it })
                                },
                            )
                        }
                        RfButtonSecondary(
                            text = ExpensesChrome.tr("حذف"),
                            onClick = { saveList(items.filterNot { it.id == item.id }) },
                        )
                    }
                }
            }
        }
    }
}
