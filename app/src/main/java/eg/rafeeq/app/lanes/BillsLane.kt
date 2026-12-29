@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.lanes

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.bills.InvoiceEstimate
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import java.text.NumberFormat
import java.util.Locale

/** Lane G — user-entered invoice estimate. No assumed Egyptian tariff table or network dependency. */
object BillsLane : LaneEntry {
    override val tabId = "bills"

    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        var utility by remember { mutableStateOf(InvoiceEstimate.Utility.ELECTRICITY) }
        var previous by remember { mutableStateOf("") }
        var current by remember { mutableStateOf("") }
        var unitPrice by remember { mutableStateOf("") }
        var fixed by remember { mutableStateOf("0") }
        var other by remember { mutableStateOf("0") }
        var discount by remember { mutableStateOf("0") }
        var result by remember { mutableStateOf<InvoiceEstimate.Outcome?>(null) }
        val dark = LocalIsDark.current
        val palette = LocalRafeeq.current

        // The list ends with the pill's own reserve (main, 29 Dec 2026): the last control must be able to
        // scroll clear of the floating «اسأل رفيق» pill. It is padding at the end of the content, not a band in
        // the layout, so nothing is visible until the person reaches the last row.
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MutedText(ExpensesChrome.tr("حاسبة الفواتير"), size = 12)
                Text(ExpensesChrome.tr("احسبها قبل ما تدفع"), fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                MutedText(ExpensesChrome.tr("اكتب التعريفة والرسوم من فاتورتك؛ رفيق مش بيفترض أسعار من عنده."), size = 12)
            }

            // The utility switch is deliberately a compact horizontal control, not another stack of cards.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(ExpensesChrome.tr("نوع الفاتورة"))
                // FlowRow: at large font scales the chips wrap instead of clipping off the right edge.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    InvoiceEstimate.Utility.entries.forEach { item ->
                        eg.rafeeq.app.ui.kit.RfChip(ExpensesChrome.tr(item.label), selected = utility == item, onClick = { utility = item; result = null })
                    }
                }
            }

            if (utility.readingBased) {
                SectionTitle(ExpensesChrome.tr("قراءة العداد"))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(ExpensesChrome.tr("القراءة السابقة"), previous, { previous = it; result = null }, Modifier.weight(1f))
                    NumberField(ExpensesChrome.tr("القراءة الحالية"), current, { current = it; result = null }, Modifier.weight(1f))
                }
                MutedText(ExpensesChrome.tr("الاستهلاك = القراءة الحالية − القراءة السابقة ({unit})", mapOf("unit" to ExpensesChrome.tr(utility.unit))), size = 11)
            } else {
                RfCard {
                    Text(ExpensesChrome.tr("فاتورة شهرية"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    MutedText(ExpensesChrome.tr("هتدخل قيمة الباقة كسعر الوحدة، والكمية محسوبة شهر واحد."), size = 11)
                }
            }

            SectionTitle(ExpensesChrome.tr("الأسعار والرسوم"))
            NumberField(ExpensesChrome.tr("سعر {unit} بالجنيه", mapOf("unit" to ExpensesChrome.tr(utility.unit))), unitPrice, { unitPrice = it; result = null })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(ExpensesChrome.tr("رسوم ثابتة"), fixed, { fixed = it; result = null }, Modifier.weight(1f))
                NumberField(ExpensesChrome.tr("مبالغ إضافية"), other, { other = it; result = null }, Modifier.weight(1f))
            }
            NumberField(ExpensesChrome.tr("خصم (لو موجود)"), discount, { discount = it; result = null })

            RfButton(text = ExpensesChrome.tr("احسب الفاتورة"), modifier = Modifier.fillMaxWidth(), onClick = {
                fun n(s: String): Double {
                    val normalized = buildString {
                        s.trim().forEach { ch ->
                            when (ch) {
                                in '٠'..'٩' -> append('0' + (ch - '٠'))
                                in '۰'..'۹' -> append('0' + (ch - '۰'))
                                '٫' -> append('.')
                                '٬', '،' -> Unit
                                else -> append(ch)
                            }
                        }
                    }.replace(',', '.')
                    return normalized.toDoubleOrNull() ?: Double.NaN
                }
                result = InvoiceEstimate.calculate(InvoiceEstimate.Input(
                    utility = utility,
                    previousReading = if (utility.readingBased) n(previous) else 0.0,
                    currentReading = if (utility.readingBased) n(current) else 0.0,
                    unitPrice = n(unitPrice), fixedCharges = n(fixed), otherCharges = n(other), discount = n(discount)
                ))
            })

            when (val outcome = result) {
                is InvoiceEstimate.Outcome.Valid -> {
                    RfCard {
                        MutedText(ExpensesChrome.tr("الإجمالي التقديري"), size = 12)
                        Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to money(outcome.result.total))), fontSize = RafeeqType.display, fontWeight = FontWeight.Bold, color = palette.brandText)
                        Divider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
                        BreakdownRow(ExpensesChrome.tr("الاستهلاك ({usage} {unit})", mapOf("usage" to money(outcome.result.usage), "unit" to ExpensesChrome.tr(utility.unit))), outcome.result.consumption)
                        BreakdownRow(ExpensesChrome.tr("رسوم ثابتة"), outcome.result.fixedCharges)
                        BreakdownRow(ExpensesChrome.tr("مبالغ إضافية"), outcome.result.otherCharges)
                        BreakdownRow(ExpensesChrome.tr("الخصم"), -outcome.result.discount)
                    }
                    MutedText(ExpensesChrome.tr("ده حساب استرشادي بناءً على الأرقام اللي دخلتها، مش مطالبة سداد ولا تعريفة رسمية."), size = 11)
                }
                is InvoiceEstimate.Outcome.Invalid -> Text(ExpensesChrome.tr(outcome.reason), color = MaterialTheme.colorScheme.error, fontSize = RafeeqType.caption)
                null -> Unit
            }
            Spacer(Modifier.height(96.dp)) // clear of the floating R button
        }
    }
}

@Composable private fun NumberField(label: String, value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(value = value, onValueChange = { raw -> onValue(raw.filter { it.isDigit() || it in ".,،٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹" }.take(14)) },
        modifier = modifier.fillMaxWidth(), label = { Text(label, Modifier.padding(end = 8.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
}

@Composable private fun BreakdownRow(label: String, amount: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = RafeeqType.caption)
        Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to money(amount))), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold)
    }
}

private fun money(value: Double): String = NumberFormat.getNumberInstance(if (Strings.lang == "en") Locale.US else Locale("ar", "EG")).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(value)
