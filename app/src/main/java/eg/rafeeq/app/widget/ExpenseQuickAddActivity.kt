package eg.rafeeq.app.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.sync.SyncingKeyValueStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Quick-add popup from the expenses widget: amount, category, date.
 * Saves through the exact same store and logic as the expenses screen
 * (loadExpenses + makeExpense + saveExpenses) without opening the app,
 * then refreshes the widget and closes. Manifest: exported=false,
 * excludeFromRecents, translucent dialog theme (see MANIFEST.md).
 */
class ExpenseQuickAddActivity : ComponentActivity() {

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RafeeqTheme {
                var amount by rememberSaveable { mutableStateOf("") }
                var category by rememberSaveable { mutableStateOf("food") }
                var dayOffset by rememberSaveable { mutableStateOf(0) }
                var error by rememberSaveable { mutableStateOf("") }
                val amountFocus = androidx.compose.runtime.remember { FocusRequester() }
                LaunchedEffect(Unit) { amountFocus.requestFocus() }
                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(20.dp)) {
                        Text("سجّل مصروف", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it; error = "" },
                            label = { Text("المبلغ (جنيه)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().focusRequester(amountFocus)
                        )
                        if (error.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(error, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (cat in ExpensesLog.EXPENSE_CATS) {
                                FilterChip(
                                    selected = category == cat.id,
                                    onClick = { category = cat.id },
                                    label = { Text(cat.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = dayOffset == 0, onClick = { dayOffset = 0 }, label = { Text("النهارده") })
                            FilterChip(selected = dayOffset == -1, onClick = { dayOffset = -1 }, label = { Text("امبارح") })
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { finish() }) { Text("إلغاء") }
                            Button(modifier = Modifier.height(48.dp), onClick = {
                                val now = Instant.now()
                                val date = LocalDate.ofInstant(now, ZoneId.of("Africa/Cairo"))
                                    .plusDays(dayOffset.toLong()).toString()
                                val made = ExpensesLog.makeExpense(amount, category, "", date, now)
                                val entry = made.entry
                                if (!made.ok || entry == null) {
                                    error = "اكتب مبلغ صح أكبر من صفر"
                                } else {
                                    val kv = KvExpenses(
                                        SyncingKeyValueStore(PrefsStore(applicationContext))
                                    )
                                    val rows = ExpensesLog.loadExpenses(kv, now) + entry
                                    if (ExpensesLog.saveExpenses(rows, kv)) {
                                        ExpensesWidgetProvider.refreshAll(applicationContext)
                                        finish()
                                    } else {
                                        error = "ما اتحفظش، جرّب تاني"
                                    }
                                }
                            }) { Text("حفظ") }
                        }
                    }
                }
            }
        }
    }
}
