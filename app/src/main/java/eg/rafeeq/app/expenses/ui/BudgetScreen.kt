package eg.rafeeq.app.expenses.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.BudgetTotals
import eg.rafeeq.app.expenses.CustomCategories
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.expenses.SmartExpense
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Legacy storage keys, all from BudgetPanel.jsx. */
// One definition of the key, shared with the header that shows the same number (MonthlyBudgetLimit.KEY).
private const val LIMIT_KEY = MonthlyBudgetLimit.KEY
private const val NET_KEY = "rfq_net_bill"
private const val MOB_KEY = "rfq_mob_bill"
private const val HISTORY_KEY = "rfq_household_budget_history"
private const val ALERT_KEY = "rfq_budget_alert"
private const val BILLS_LAST_KEY = "rfq_bill_calc_last"
private const val TRIPS_KEY = "rfq_transit_expense_log"
private const val TRIPS_FALLBACK_KEY = "rfq_trip_logs"

/** ar-EG long month names with Latin digits, as toLocaleDateString('ar-EG-u-nu-latn') gives. */
private val AR_MONTHS = eg.rafeeq.app.i18n.GregorianMonths.ARABIC

/**
 * الميزانية الشهرية والحركات, under مصروفاتك (src/components/BudgetPanel.jsx):
 * the smart-entry card, the limit, recorded spending, the remaining line, the
 * progress bar, the transaction list and the household bills block. Voice
 * entry shows only when a real voice input is wired (services.voice); with
 * the default NoVoiceInput the button and every «انطق» word stay hidden.
 */
@Composable
fun BudgetPanel(
    services: AppServices,
    entries: List<ExpensesLog.Expense>,
    onAdd: (ExpensesLog.Expense) -> Unit,
    onDelete: (String) -> Unit
) {
    val kv = remember { KvExpenses(services.store) }
    val customCats = remember { CustomCategories.read(kv.get(CustomCategories.KEY)) }
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val now = services.clock()
    val month = BudgetTotals.budgetPeriod(now)
    var limitText by remember { mutableStateOf(BudgetTotals.editableStoredAmount(kv.get(LIMIT_KEY))) }
    var alertOn by remember { mutableStateOf(kv.get(ALERT_KEY) == "1") }
    var limitSaveError by remember { mutableStateOf(false) }
    var billSaveError by remember { mutableStateOf(false) }
    fun writeMoney(key: String, value: String): Boolean = try {
        kv.set(key, value)
        true
    } catch (_: Exception) {
        false
    }
    var visibleEntries by rememberSaveable { mutableStateOf(8) }
    var smartText by rememberSaveable { mutableStateOf("") }
    // Not saveable: a restored "true" after process death left the button stuck
    // on «جارٍ الاستماع...» with the guard refusing every retry.
    var voiceBusy by remember { mutableStateOf(false) }
    var voiceMsg by rememberSaveable { mutableStateOf("") }
    // The success flag is state, not a startsWith on a translated string: in English the comparison silently failed
    // and the confirmation lost its motion (English gate, 22 Dec).
    var voiceSaved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var confirmDeleteId by remember { mutableStateOf("") }

    // Honest voice state: no microphone is wired in this build, so the copy
    // must not promise dictation the button (hidden below) cannot deliver.
    val voiceAvailable = services.voice.available()

    /** BudgetPanel.jsx:37-52 — parse the typed or dictated sentence into an expense. */
    fun addSmart(raw: String) {
        val parsed = SmartExpense.parse(raw)
        if (parsed == null) {
            voiceSaved = false; voiceMsg = if (voiceAvailable) ExpensesChrome.tr("اكتب أو انطق المبلغ والسبب (مثال: 150 جنيه بنزين أو الصق رسالة البنك)")
                else ExpensesChrome.tr("اكتب المبلغ والسبب (مثال: 150 جنيه بنزين أو الصق رسالة البنك)")
            return
        }
        // Through makeExpense, not a hand-built row: the hand-built id collided on
        // two adds in the same millisecond and skipped the amount cap entirely.
        val made = ExpensesLog.makeExpense(
            parsed.amount, ExpensesLog.storeCategoryFor(parsed.category), parsed.note,
            ExpensesLog.cairoDateKey(services.clock()), services.clock()
        )
        val entry = made.entry
        if (!made.ok || entry == null) {
            voiceSaved = false
            voiceMsg = if (made.error == "amount_too_large") ExpensesChrome.tr("المبلغ كبير قوي. راجعه تاني.")
                else ExpensesChrome.tr("اكتب المبلغ بالأرقام (مثال: 150).")
            return
        }
        onAdd(entry.copy(categoryLabel = parsed.categoryLabel))
        // «تم تسجيل» only when the row is really in the store: the parent's save
        // can refuse (unreadable log, full device) and this card must not claim
        // a recording that never landed.
        val landed = runCatching {
            ExpensesLog.loadExpenses(kv, services.clock()).any { it.id == entry.id }
        }.getOrDefault(false)
        if (!landed) {
            voiceSaved = false
            voiceMsg = ExpensesChrome.tr("مقدرتش أحفظ على الجهاز. تأكد إن فيه مساحة فاضية.")
            return
        }
        smartText = ""
        voiceSaved = true
        voiceMsg = ExpensesChrome.tr("تم تسجيل {amount} ج.م في ({label}) ✓", mapOf("amount" to ltr(ExpensesLog.fmtMoney(parsed.amount)), "label" to ExpensesChrome.tr(parsed.categoryLabel)))
    }
    // BudgetTotals.parseAmount, not toDoubleOrNull: the field accepts Arabic-Indic digits (Char.isDigit is true
    // for ٠-٩), which toDoubleOrNull reads as null, so a typed ١٢٣ used to wipe the limit instead of setting it.
    val limit = BudgetTotals.positiveEditableAmount(limitText)

    val trips = Json.asArray(
        runCatching { Json.parse(kv.get(TRIPS_KEY) ?: kv.get(TRIPS_FALLBACK_KEY) ?: "[]") }.getOrNull()
    ) ?: emptyList()
    val budget = BudgetTotals.monthBudget(entries.map { it.toJson() }, trips.mapNotNull { Json.asObject(it) }, month)
    val smartTotal = budget.spending - budget.transit
    val spent = budget.spending
    val remaining = limit?.let { it - spent }
    val pct = limit?.takeIf { it > 0 }?.let { ((spent / it) * 100).toInt().coerceIn(0, 100) }

    // One Column owns the whole panel: the cards must never depend on the caller being a Column.
    Column(Modifier.fillMaxWidth()) {

    // Smart entry: typed or dictated sentence, parsed by SmartExpense (BudgetPanel.jsx:104-120).
    RfCard {
        MutedText(if (voiceAvailable) ExpensesChrome.tr("اكتب أو انطق المصروف وهيتسجل لوحده") else ExpensesChrome.tr("اكتب المصروف وهيتسجل لوحده"))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = smartText,
            onValueChange = { smartText = it.take(200) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(ExpensesChrome.tr("مثال: 150 جنيه بنزين، أو الصق رسالة خصم البنك / إنستا باي..."), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (voiceAvailable) {
                RfButton(
                    text = if (voiceBusy) ExpensesChrome.tr("جارٍ الاستماع...") else ExpensesChrome.tr("بالصوت"),
                    onClick = {
                        if (!voiceBusy) {
                            scope.launch {
                                voiceBusy = true
                                voiceSaved = false; voiceMsg = ExpensesChrome.tr("اتكلم دلوقتي (مثال: دفعت 200 جنيه سوبرماركت)...")
                                // The reason survives the tap now: a refused permission and a device without an
                                // on-device recogniser used to reach the user as «تعذر التقاط الصوت», which was
                                // never what happened (22 Dec).
                                val outcome = try { services.voice.listenOutcome() }
                                    catch (e: kotlinx.coroutines.CancellationException) { voiceBusy = false; throw e }
                                    catch (e: Exception) { eg.rafeeq.app.core.VoiceOutcome.Failed }
                                voiceBusy = false
                                when (outcome) {
                                    is eg.rafeeq.app.core.VoiceOutcome.Heard -> {
                                        smartText = outcome.text
                                        addSmart(outcome.text)
                                    }
                                    eg.rafeeq.app.core.VoiceOutcome.Denied -> {
                                        voiceSaved = false
                                        voiceMsg = ExpensesChrome.tr("الإذن مرفوض — من الإعدادات")
                                    }
                                    eg.rafeeq.app.core.VoiceOutcome.Unavailable -> {
                                        voiceSaved = false
                                        voiceMsg = ExpensesChrome.tr("الجهاز ده مفيش فيه تعرّف صوت على الجهاز — اكتب المبلغ.")
                                    }
                                    eg.rafeeq.app.core.VoiceOutcome.Failed -> {
                                        voiceSaved = false
                                        voiceMsg = ExpensesChrome.tr("تعذر التقاط الصوت — جرّب مرة تانية أو اكتب المبلغ.")
                                    }
                                }
                            }
                        }
                    }
                )
            }
            RfButton(text = ExpensesChrome.tr("+ تسجيل"), onClick = { addSmart(smartText) })
        }
        if (voiceMsg.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            // Motion 8 (22 Dec paper): a confirmation arrives as a tick that grows from 60% to full size over 180ms
            // while it fades in - a saved expense should feel like it landed, not like a line of text appeared. It
            // goes through spec(), so reduce motion shows it immediately; nothing is lost when the motion is off.
            val saved = voiceSaved
            androidx.compose.animation.AnimatedVisibility(
                visible = voiceMsg.isNotEmpty(),
                enter = androidx.compose.animation.fadeIn(
                    animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(180),
                ) + androidx.compose.animation.scaleIn(
                    animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(180),
                    initialScale = if (saved) 0.6f else 1f,
                ),
                exit = androidx.compose.animation.fadeOut(
                    animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.FAST),
                ),
            ) {
                Text(voiceMsg, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    RfCard {
        SectionTitle(ExpensesChrome.tr("الميزانية الشهرية والحركات"))
        MutedText(ExpensesChrome.tr("الحركات بتتحفظ على الجهاز ده."))
        Spacer(Modifier.height(RafeeqSpacing.sm))
        MutedText(ExpensesChrome.tr("هدف الميزانية"))
        OutlinedTextField(
            value = limitText,
            onValueChange = { raw ->
                val cleaned = BudgetTotals.editableAmount(raw) ?: return@OutlinedTextField
                limitSaveError = !writeMoney(LIMIT_KEY, cleaned)
                if (!limitSaveError) {
                    limitText = cleaned
                    // Publish exactly the persisted value to the header.
                    MonthlyBudgetLimit.publish(cleaned)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("0", fontSize = RafeeqType.title) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        if (limitSaveError) Text(ExpensesChrome.tr("مقدرتش أحفظ على الجهاز. تأكد إن فيه مساحة فاضية."), fontSize = RafeeqType.caption, color = p.danger)
        Spacer(Modifier.height(8.dp))
        MutedText(ExpensesChrome.tr("الشهر: {month}", mapOf("month" to ExpensesLog.fmtMonth(month))))
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Text(
            ExpensesChrome.tr("المصروف الفعلي · {amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(spent)))),
            fontSize = RafeeqType.body,
            fontWeight = FontWeight.Bold,
            color = p.onCardText
        )
        if (remaining != null) {
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Text(
                if (remaining >= 0) ExpensesChrome.tr("متبقي من الميزانية: {amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(remaining))))
                else ExpensesChrome.tr("تجاوزت الميزانية بـ {amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(Math.abs(remaining))))),
                fontSize = RafeeqType.caption,
                fontWeight = FontWeight.SemiBold,
                color = if (remaining >= 0) p.brandText else p.danger
            )
        }
        if (budget.income > 0) {
            Spacer(Modifier.height(RafeeqSpacing.xs))
            MutedText(ExpensesChrome.tr("الدخل المسجل · {amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(budget.income)))))
        }
        Row(
            Modifier.fillMaxWidth().clickable {
                alertOn = !alertOn
                kv.set(ALERT_KEY, if (alertOn) "1" else "0")
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            eg.rafeeq.app.ui.kit.RfCheckbox(checked = alertOn, onCheckedChange = { next ->
                alertOn = next
                kv.set(ALERT_KEY, if (next) "1" else "0")
            })
            MutedText(ExpensesChrome.tr("ورّيني تنبيه الميزانية هنا"))
        }
        if (pct != null) {
            Spacer(Modifier.height(RafeeqSpacing.sm))
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(RafeeqRadius.bar))
                    .semantics { contentDescription = ExpensesChrome.tr("المصروف من الميزانية") }
                    .background(if (dark) p.nightLine else p.line)
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(pct / 100f).background(
                        when {
                            pct >= 90 -> p.danger
                            pct >= 80 -> p.warning
                            else -> p.brand
                        }
                    )
                )
            }
            if (alertOn && pct >= 80) {
                Spacer(Modifier.height(RafeeqSpacing.xs))
                Text(
                    ExpensesChrome.tr("المصروف المسجل وصل لـ80٪ أو أكتر من الميزانية."),
                    fontSize = RafeeqType.caption,
                    fontWeight = FontWeight.Bold,
                    color = p.warning
                )
            }
        }
    }


    // Household monthly budget (BudgetPanel.jsx:161-198). The bills screen publishes its last totals.
    val lastBills = Json.asObject(
        runCatching { Json.parse(kv.get(BILLS_LAST_KEY) ?: "{}") }.getOrNull()
    ) ?: emptyMap()
    fun billAmount(key: String): Double =
        ((lastBills[key] as? Number)?.toDouble() ?: 0.0).let { if (it.isFinite() && it > 0) it else 0.0 }
    val elec = billAmount("elec")
    val water = billAmount("water")
    val gas = billAmount("gas")
    var netText by remember { mutableStateOf(BudgetTotals.editableStoredAmount(kv.get(NET_KEY))) }
    var mobText by remember { mutableStateOf(BudgetTotals.editableStoredAmount(kv.get(MOB_KEY))) }
    var history by remember {
        mutableStateOf(
            Json.asArray(runCatching { Json.parse(kv.get(HISTORY_KEY) ?: "[]") }.getOrNull()) ?: emptyList()
        )
    }
    val net = BudgetTotals.positiveEditableAmount(netText) ?: 0.0
    val mob = BudgetTotals.positiveEditableAmount(mobText) ?: 0.0
    val utilities = elec + water + gas
    val estimate = Math.round(utilities + net + mob + budget.transit + smartTotal)
    val cairoDate = now.atZone(BudgetTotals.CAIRO)
    val monthLabel = "${ExpensesChrome.tr(AR_MONTHS[cairoDate.monthValue - 1])} ${cairoDate.year}"

    Spacer(Modifier.height(12.dp))
    RfCard {
        SectionTitle(ExpensesChrome.tr("ميزانية البيت والفواتير الشهرية الموحدة"))
        Text(ExpensesChrome.tr("تقدير الشهر مع الفواتير: {total} ج.م", mapOf("total" to estimate)), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
        if (utilities == 0.0) {
            Spacer(Modifier.height(RafeeqSpacing.xs))
            MutedText(ExpensesChrome.tr("لسه مسجلتش فواتير الشهر ده. سجّل قراءة العداد عشان البطاقة تطلع بأرقامك."))
        }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            Column(Modifier.weight(1f)) {
                MutedText(ExpensesChrome.tr("كهرباء + مياه + غاز"))
                // No recorded bills reads as «لسه مش مسجلة», never as 0 ج.م, which would look like a real total.
                if (utilities > 0.0) Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ltr("${Math.round(utilities)}"))), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.onCardText)
                else Text(ExpensesChrome.tr("لسه مش مسجلة"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.onCardText)
            }
            Column(Modifier.weight(1f)) {
                MutedText(ExpensesChrome.tr("مصاريف المشاوير المسجلة"))
                Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(budget.transit)))), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.brandText)
            }
        }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        // Stacked on purpose: at 320dp two money fields side by side leave each one too narrow to read.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.fillMaxWidth()) {
                MutedText(ExpensesChrome.tr("إنترنت (ج.م، اختياري)"))
                OutlinedTextField(
                    value = netText,
                    onValueChange = { raw ->
                        val cleaned = BudgetTotals.editableAmount(raw) ?: return@OutlinedTextField
                        billSaveError = !writeMoney(NET_KEY, cleaned)
                        if (!billSaveError) netText = cleaned
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("0", fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            }
            Column(Modifier.fillMaxWidth()) {
                MutedText(ExpensesChrome.tr("موبايل (ج.م، اختياري)"))
                OutlinedTextField(
                    value = mobText,
                    onValueChange = { raw ->
                        val cleaned = BudgetTotals.editableAmount(raw) ?: return@OutlinedTextField
                        billSaveError = !writeMoney(MOB_KEY, cleaned)
                        if (!billSaveError) mobText = cleaned
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("0", fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            }
        }
        if (billSaveError) Text(ExpensesChrome.tr("مقدرتش أحفظ على الجهاز. تأكد إن فيه مساحة فاضية."), fontSize = RafeeqType.caption, color = p.danger)
        Spacer(Modifier.height(RafeeqSpacing.xs))
        MutedText(ExpensesChrome.tr("المصاريف اليومية المسجلة · {amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(smartTotal)))))
        Spacer(Modifier.height(RafeeqSpacing.sm))
        RfButton(
            text = ExpensesChrome.tr("+ حفظ إجمالي الشهر ده في السجل"),
            onClick = {
                val row = linkedMapOf<String, Any?>(
                    "id" to "m_${now.toEpochMilli()}",
                    "month" to monthLabel,
                    "total" to estimate,
                    "elec" to elec,
                    "water" to water,
                    "gas" to gas,
                    "transit" to budget.transit,
                    "smartExpenses" to smartTotal
                )
                val next = listOf(row) + history.take(5)
                history = next
                kv.set(HISTORY_KEY, Json.write(next))
            }
        )
        for (item in history.mapNotNull { Json.asObject(it) }) {
            Spacer(Modifier.height(RafeeqSpacing.xs))
            val total = (item["total"] as? Number)?.toDouble() ?: 0.0
            MutedText("${item["month"] as? String ?: ""} · ${ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ltr("${Math.round(total)}")))}")
        }
    }

    if (budget.rows.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        RfCard {
            SectionTitle(ExpensesChrome.tr("الحركات"))
            for (row in budget.rows.take(visibleEntries)) {
                val amount = (row["amount"] as? Number)?.toDouble() ?: 0.0
                val kind = row["kind"] as? String
                val noteText = (row["note"] as? String)?.ifBlank { null }
                val storedLabel = row["categoryLabel"] as? String
                val label = if (noteText != null && noteText != storedLabel) noteText
                    else ExpensesChrome.tr(
                        storedLabel
                            ?: (row["category"] as? String)?.let { id ->
                                CustomCategories.labelOf(id, customCats) ?: ExpensesLog.catOf(id).label
                            } ?: ""
                    )
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(label, fontSize = RafeeqType.body, color = p.onCardText, modifier = Modifier.weight(1f))
                    Text(
                        (if (kind == "income") "+" else "−") + ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ExpensesLog.fmtMoney(amount))),
                        fontSize = RafeeqType.body,
                        fontWeight = FontWeight.Bold,
                        color = p.onCardText
                    )
                    Spacer(Modifier.width(RafeeqSpacing.sm))
                    val rowId = (row["id"] as? String)?.takeIf { it.isNotBlank() }
                    Box(
                        Modifier.size(48.dp).clickable(
                            enabled = rowId != null, role = androidx.compose.ui.semantics.Role.Button
                        ) { if (rowId != null) confirmDeleteId = rowId }
                            .semantics(mergeDescendants = true) {
                                contentDescription = ExpensesChrome.tr("حذف الحركة: {note}", mapOf("note" to label))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(R.drawable.rf_x),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = p.dangerSoft
                        )
                    }
                    if (rowId != null && confirmDeleteId == rowId) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { confirmDeleteId = "" },
                            title = { Text(ExpensesChrome.tr("احذف؟")) },
                            text = { Text("$label · " + ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(amount))))) },
                            confirmButton = {
                                RfAction(ExpensesChrome.tr("احذف"), {
                                    confirmDeleteId = ""
                                    onDelete(rowId)
                                }, family = RfActionFamily.Danger, small = true)
                            },
                            dismissButton = {
                                RfAction(ExpensesChrome.tr("إلغاء"), { confirmDeleteId = "" }, family = RfActionFamily.Quiet, small = true)
                            },
                        )
                    }
                }
            }
            if (budget.rows.size > visibleEntries) {
                Spacer(Modifier.height(8.dp))
                RfButton(
                    text = ExpensesChrome.tr("اعرض حركات أقدم ({count})", mapOf("count" to budget.rows.size - visibleEntries)),
                    onClick = { visibleEntries += 20 }
                )
            }
        }
    }
    }
}

