package eg.rafeeq.app.widget

import eg.rafeeq.app.ui.kit.RfTextAction
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.sync.SyncingKeyValueStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import eg.rafeeq.app.ui.theme.RafeeqRadius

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
        applySavedLang(this)
        // The popup starts independently of MainActivity. Use the app's persisted mode and
        // language, not the phone's theme and RafeeqTheme's default Arabic layout direction.
        val mode = eg.rafeeq.app.ui.theme.NightModes.normalise(PrefsStore(applicationContext).get("theme"))
        val lang = eg.rafeeq.app.i18n.Strings.lang
        setContent {
            RafeeqTheme(mode = mode, lang = lang) {
                var amount by rememberSaveable { mutableStateOf("") }
                var category by rememberSaveable { mutableStateOf("food") }
                var dayOffset by rememberSaveable { mutableStateOf(0) }
                var error by rememberSaveable { mutableStateOf("") }
                // Not saveable: a restored "saving" after process death would
                // lock the popup; it only guards this composition's taps.
                var saving by remember { mutableStateOf(false) }
                val amountFocus = androidx.compose.runtime.remember { FocusRequester() }
                LaunchedEffect(Unit) { amountFocus.requestFocus() }
                val scroll = rememberScrollState()
                LaunchedEffect(error) { if (error.isNotEmpty()) scroll.scrollTo(0) }
                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(RafeeqRadius.card)) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(scroll).padding(20.dp)) {
                        Text(ExpensesChrome.tr("سجّل مصروف"), style = androidx.compose.material3.MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it; error = "" },
                            label = { Text(ExpensesChrome.tr("المبلغ (جنيه)")) },
                            singleLine = true,
                            isError = error.isNotEmpty(),
                            enabled = !saving,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().focusRequester(amountFocus), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                        if (error.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (cat in ExpensesLog.EXPENSE_CATS) {
                                eg.rafeeq.app.ui.kit.RfAction(
                                    text = ExpensesChrome.tr(cat.label),
                                    onClick = { category = cat.id },
                                    family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, selected = category == cat.id, enabled = !saving,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            eg.rafeeq.app.ui.kit.RfAction(text = ExpensesChrome.tr("النهارده"), onClick = { dayOffset = 0 }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, selected = dayOffset == 0, enabled = !saving)
                            eg.rafeeq.app.ui.kit.RfAction(text = ExpensesChrome.tr("امبارح"), onClick = { dayOffset = -1 }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, selected = dayOffset == -1, enabled = !saving)
                        }
                        Spacer(Modifier.height(16.dp))
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            RfTextAction(ExpensesChrome.tr("إلغاء"), { finish() }, enabled = !saving)
                            eg.rafeeq.app.ui.kit.RfAction(text = ExpensesChrome.tr("حفظ"), modifier = Modifier.heightIn(min = 48.dp), enabled = !saving, onClick = {
                                if (saving) return@RfAction
                                saving = true
                                val now = Instant.now()
                                val date = LocalDate.ofInstant(now, ZoneId.of("Africa/Cairo"))
                                    .plusDays(dayOffset.toLong()).toString()
                                val made = ExpensesLog.makeExpense(amount, category, "", date, now)
                                val entry = made.entry
                                if (!made.ok || entry == null) {
                                    saving = false
                                    error = quickAmountError(made.error)
                                } else {
                                    val kv = KvExpenses(
                                        SyncingKeyValueStore(PrefsStore(applicationContext))
                                    )
                                    // A corrupt file is not an empty one (P1, 22 Dec): loadExpenses answers an empty
                                    // list for a document it cannot read, so saving on top of it wrote the log away
                                    // and kept this one expense. The state read keeps the two apart, and a Broken
                                    // log refuses the save instead of destroying the history.
                                    val state = ExpensesLog.loadExpensesState(kv, now)
                                    if (state is eg.rafeeq.app.storage.Stored.Broken) {
                                        saving = false
                                        error = ExpensesChrome.tr("مصروفاتك المحفوظة على الجهاز مش قابلة للقراءة. ده مش معناه إن مفيش مصروفات.")
                                    } else {
                                        val previous = eg.rafeeq.app.storage.StoredRead.valueOrEmpty(state)
                                        when (ExpensesLog.saveIfCurrent(previous + entry, kv, previous)) {
                                            ExpensesLog.SaveResult.SAVED -> {
                                                ExpensesWidgetProvider.refreshAll(applicationContext)
                                                finish()
                                            }
                                            ExpensesLog.SaveResult.CHANGED -> {
                                                saving = false
                                                error = ExpensesChrome.tr("المصروفات اتغيّرت. افتح الشاشة تاني وراجعها قبل الحفظ.")
                                            }
                                            ExpensesLog.SaveResult.FAILED -> {
                                                saving = false
                                                error = ExpensesChrome.tr("ما اتحفظش، جرّب تاني")
                                            }
                                        }
                                    }
                                }
                            })
                        }
                    }
                }
            }
        }
    }
}

internal fun quickAmountError(reason: String?): String =
    if (reason == "amount_too_large") ExpensesChrome.tr("المبلغ كبير قوي. راجعه تاني.")
    else ExpensesChrome.tr("اكتب مبلغ صح أكبر من صفر")
