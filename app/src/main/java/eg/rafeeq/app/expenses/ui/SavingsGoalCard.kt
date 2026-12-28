package eg.rafeeq.app.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.BudgetTotals
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.product.SavingsGoalStore
import eg.rafeeq.app.product.SavingsPlan
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.onCardText
import java.time.LocalDate
import kotlin.math.roundToInt

private fun fmtEditable(v: Double): String =
    if (v == 0.0) "" else if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/**
 * The savings goal inside Expenses: the target, what is saved, the monthly amount, a real progress bar and the date
 * the goal arrives.
 *
 * It is not a to-do list (main, 28 Dec 2026): a goal here is an amount, and the numbers a person typed on one phone
 * are on the next one through [SavingsGoalStore], which travels in the synced settings group.
 */
@Composable
fun SavingsGoalCard(services: AppServices, todayKey: String) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val stored = remember(services.store) { SavingsGoalStore.read(services.store) }
    var targetText by rememberSaveable { mutableStateOf(stored?.let { fmtEditable(it.target) }.orEmpty()) }
    var savedText by rememberSaveable { mutableStateOf(stored?.let { fmtEditable(it.saved) }.orEmpty()) }
    var monthlyText by rememberSaveable { mutableStateOf(stored?.let { fmtEditable(it.monthly) }.orEmpty()) }
    var extraText by rememberSaveable { mutableStateOf("") }
    var hasSaved by rememberSaveable { mutableStateOf(stored != null) }
    var note by rememberSaveable { mutableStateOf("") }

    val target = targetText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val saved = savedText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val monthly = monthlyText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val extra = extraText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val today = remember(todayKey) { runCatching { LocalDate.parse(todayKey) }.getOrElse { LocalDate.now() } }
    val numKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    RfCard {
        SectionTitle(ExpensesChrome.tr("هدفك الادخاري"))
        MutedText(ExpensesChrome.tr("احسب هتوصل لهدفك إمتى. بيتحفظ على حسابك، وهتلاقيه على أي تليفون."))
        Spacer(Modifier.height(RafeeqSpacing.sm))

        MutedText(ExpensesChrome.tr("المبلغ المستهدف (ج.م)"))
        OutlinedTextField(
            value = targetText,
            onValueChange = { raw ->
                val cleaned = BudgetTotals.editableAmount(raw) ?: return@OutlinedTextField
                targetText = cleaned; note = ""
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = numKeyboard,
            placeholder = { Text("10000", fontSize = RafeeqType.body) },
            colors = rfFieldColors(),
        )
        Spacer(Modifier.height(RafeeqSpacing.xs))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            Column(Modifier.weight(1f)) {
                MutedText(ExpensesChrome.tr("المدخّر حالياً"))
                OutlinedTextField(
                    value = savedText,
                    onValueChange = { raw ->
                        val cleaned = BudgetTotals.editableAmount(raw) ?: return@OutlinedTextField
                        savedText = cleaned; note = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = numKeyboard,
                    placeholder = { Text("0", fontSize = RafeeqType.body) },
                    colors = rfFieldColors(),
                )
            }
            Column(Modifier.weight(1f)) {
                MutedText(ExpensesChrome.tr("تحويش شهري"))
                OutlinedTextField(
                    value = monthlyText,
                    onValueChange = { raw ->
                        val cleaned = BudgetTotals.editableAmount(raw) ?: return@OutlinedTextField
                        monthlyText = cleaned; note = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = numKeyboard,
                    placeholder = { Text("0", fontSize = RafeeqType.body) },
                    colors = rfFieldColors(),
                )
            }
        }

        if (target != null) {
            val proj = SavingsPlan.projection(target, saved, monthly, today)
            val ratio = (saved / target).toFloat().coerceIn(0f, 1f)
            val pct = (ratio * 100f).roundToInt()

            Spacer(Modifier.height(RafeeqSpacing.md))
            Box(
                Modifier.fillMaxWidth().height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (dark) p.nightLine else p.line)
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(ratio, 0f..1f) }
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(ratio)
                        .clip(RoundedCornerShape(50))
                        .background(if (dark) p.mint else p.brand)
                )
            }
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Text(
                ExpensesChrome.tr("تم تحقيق {pct}% ({saved} من {target} ج.م)", mapOf(
                    "pct" to pct,
                    "saved" to ltr(ExpensesLog.fmtMoney(saved)),
                    "target" to ltr(ExpensesLog.fmtMoney(target)),
                )),
                fontSize = RafeeqType.label,
                fontWeight = FontWeight.Bold,
                color = p.onCardText,
            )

            Spacer(Modifier.height(RafeeqSpacing.xs))
            when {
                proj.reached -> Text(
                    ExpensesChrome.tr("مبروك! وصلت للمبلغ المستهدف."),
                    fontSize = RafeeqType.body,
                    fontWeight = FontWeight.Bold,
                    color = p.brandText,
                )
                proj.monthsToGo != null && proj.arrival != null -> {
                    val arrivalMonth = ExpensesLog.fmtMonth("${proj.arrival.year}-${proj.arrival.monthValue.toString().padStart(2, '0')}")
                    Text(
                        ExpensesChrome.tr("فاضل {rem} ج.م · هتوصل خلال {months} شهر (حوالي {date}).", mapOf(
                            "rem" to ltr(ExpensesLog.fmtMoney(proj.remaining ?: 0.0)),
                            "months" to proj.monthsToGo,
                            "date" to arrivalMonth,
                        )),
                        fontSize = RafeeqType.body,
                        color = p.onCardText,
                    )
                }
                else -> MutedText(
                    ExpensesChrome.tr("فاضل {rem} ج.م. اكتب مبلغ التحويش الشهري علشان نحسبلك الموعد.", mapOf(
                        "rem" to ltr(ExpensesLog.fmtMoney(proj.remaining ?: 0.0)),
                    ))
                )
            }

            if (!proj.reached && monthly > 0.0) {
                Spacer(Modifier.height(RafeeqSpacing.sm))
                MutedText(ExpensesChrome.tr("لو زودت مبلغ إضافي مرة واحدة (اختياري)"))
                OutlinedTextField(
                    value = extraText,
                    onValueChange = { raw ->
                        val cleaned = BudgetTotals.editableAmount(raw) ?: return@OutlinedTextField
                        extraText = cleaned
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = numKeyboard,
                    placeholder = { Text("0", fontSize = RafeeqType.body) },
                    colors = rfFieldColors(),
                )
                val monthsSaved = extra?.let { SavingsPlan.monthsSavedByExtra(target, saved, monthly, it, today) }
                if (monthsSaved != null && monthsSaved > 0) {
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    Text(
                        ExpensesChrome.tr("المبلغ ده هيقرّب موعد هدفك بـ {months} شهر.", mapOf("months" to monthsSaved)),
                        fontSize = RafeeqType.label,
                        fontWeight = FontWeight.SemiBold,
                        color = p.brandText,
                    )
                }
            }
        }

        Spacer(Modifier.height(RafeeqSpacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            RfButton(
                text = ExpensesChrome.tr("حفظ الهدف الادخاري"),
                onClick = {
                    val t = target ?: return@RfButton
                    // The creation date is kept from the first save: a goal edited later is the same goal.
                    val created = SavingsGoalStore.read(services.store)?.createdAt?.takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    SavingsGoalStore.write(services.store, SavingsGoalStore.Goal(t, saved, monthly, created))
                    hasSaved = true
                    note = ExpensesChrome.tr("اتحفظ هدفك على حسابك.")
                },
                enabled = target != null,
                modifier = Modifier.weight(1f),
            )
            if (hasSaved) {
                RfButtonSecondary(
                    text = ExpensesChrome.tr("مسح"),
                    onClick = {
                        SavingsGoalStore.clear(services.store)
                        targetText = ""; savedText = ""; monthlyText = ""; extraText = ""
                        hasSaved = false
                        note = ExpensesChrome.tr("اتمسح الهدف الادخاري.")
                    },
                )
            }
        }
        if (note.isNotEmpty()) {
            Spacer(Modifier.height(RafeeqSpacing.xs))
            MutedText(note)
        }
    }
}
