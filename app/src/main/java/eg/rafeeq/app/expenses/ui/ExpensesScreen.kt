package eg.rafeeq.app.expenses.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import eg.rafeeq.app.product.Everyday
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.CustomCategories
import eg.rafeeq.app.expenses.BudgetTotals
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.worship.WorshipDateFormat
import eg.rafeeq.app.ui.theme.RafeeqRadius

private const val SHOW_STEP = 25
private val DAYS = (1..28).toList()

/** The legacy category icons are lucide components; the foundation ships them as drawables. */
private val CAT_ICONS = mapOf(
    "Utensils" to R.drawable.rf_expenses_utensils,
    "Bus" to R.drawable.rf_transport_bus,
    "ShoppingBag" to R.drawable.rf_services_shopping_bag,
    "Home" to R.drawable.rf_expenses_house,
    "Pill" to R.drawable.rf_expenses_pill,
    "Baby" to R.drawable.rf_expenses_baby,
    "PartyPopper" to R.drawable.rf_expenses_party_popper,
    "Package" to R.drawable.rf_services_package
)

/** The legacy category control is a three-column grid of pill buttons (Expenses.jsx:193), not a scroll row. */
@Composable
private fun CatChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) =
    // Radius 13 and the 48 floor come from the kit; the 20dp pill was this screen's own (Muse, 22 Dec).
    eg.rafeeq.app.ui.kit.RfAction(label, onClick, modifier, family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, chip = true, selected = selected, labelMaxLines = Int.MAX_VALUE)

/** Built-in label, or the stored label when the id is a custom category. */
private fun catLabel(id: String, custom: List<CustomCategories.Item>): String =
    ExpensesChrome.tr(CustomCategories.labelOf(id, custom) ?: ExpensesLog.catOf(id).label)

@Composable
private fun CatIcon(id: String, size: Int = 16) {
    val res = CAT_ICONS[ExpensesLog.catOf(id).icon] ?: R.drawable.rf_services_package
    Icon(painterResource(res), contentDescription = null, modifier = Modifier.size(size.dp))
}

/** What the screen's primary action does with whatever is typed: an empty amount means the field is where the eye
 *  should go, anything typed means save. Both «سجّل المصروف» buttons on this screen go through this one decision
 *  (main, 27 Dec 2026): the card's button only focused the field while the form's button saved, under the identical
 *  label, so a tap that matched by text could land on the one that saved nothing - 125 stayed in the field, no error,
 *  no row, and the card still said «لسه مفيش مصروفات». */
internal enum class ExpensesPrimaryAction { FOCUS_AMOUNT, SUBMIT }

internal fun expensesPrimaryAction(amount: String): ExpensesPrimaryAction =
    if (amount.isBlank()) ExpensesPrimaryAction.FOCUS_AMOUNT else ExpensesPrimaryAction.SUBMIT

/** The one primary button shape on this screen, so the two call sites cannot drift apart again. */
@Composable
private fun ExpensesSaveButton(label: String, amount: String, onFocus: () -> Unit, onSubmit: () -> Unit) {
    RfButton(label, onClick = {
        when (expensesPrimaryAction(amount)) {
            ExpensesPrimaryAction.FOCUS_AMOUNT -> onFocus()
            ExpensesPrimaryAction.SUBMIT -> onSubmit()
        }
    })
}

/** Lane E: مصروفاتك. Fast manual logging, local only, separate from the bills calculator (src/components/Expenses.jsx).
 * @param startAdd open on the add form itself (home «سجّل مصروف»): the amount field is focused and the
 *  history/budget sections are hidden, so this is the form, not the log screen. */
@Composable
fun ExpensesScreen(services: AppServices, nav: Nav, startAdd: Boolean = false) {
    val kv = remember { KvExpenses(services.store) }
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val now = services.clock()
    val todayKey = ExpensesLog.cairoDateKey(now)

    // Three outcomes, and only one of them is «لسه مفيش مصروفات». A log that will not parse used to be drawn as an
    // empty month, which reads as a fact about the person's spending.
    val rowsState = remember { ExpensesLog.loadExpensesState(kv, now) }
    var rows by remember { mutableStateOf(eg.rafeeq.app.storage.StoredRead.valueOrEmpty(rowsState)) }
    val rowsUnreadable = rowsState is eg.rafeeq.app.storage.Stored.Broken
    var customCats by remember { mutableStateOf(CustomCategories.read(kv.get(CustomCategories.KEY))) }
    var newCatText by rememberSaveable { mutableStateOf("") }
    var startDay by remember { mutableStateOf(ExpensesLog.loadStartDay(kv)) }
    var amount by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("food") }
    var note by rememberSaveable { mutableStateOf("") }
    var dateIso by rememberSaveable { mutableStateOf(todayKey) }
    var dateText by rememberSaveable { mutableStateOf(WorshipDateFormat.isoToDmy(todayKey)) }
    var editingId by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var saved by rememberSaveable { mutableStateOf("") }
    var settings by rememberSaveable { mutableStateOf(false) }
    var confirmId by rememberSaveable { mutableStateOf("") }
    var shown by remember { mutableStateOf(SHOW_STEP) }
    val amountFocus = remember { FocusRequester() }
    LaunchedEffect(startAdd) { if (startAdd) amountFocus.requestFocus() }

    val period = ExpensesLog.periodFor(todayKey, startDay)
    val sum = remember(rows, period, todayKey) { ExpensesLog.summarize(rows, period, todayKey) }
    val lastDay = period?.let { periodEndMinusOne(it.end) } ?: ""
    val maxCat = sum.cats.firstOrNull()?.total ?: 1.0
    val daily = remember(rows, todayKey) { ExpensesLog.dailyTotals(rows, todayKey) }
    val maxDaily = daily.maxOfOrNull { it.total }?.takeIf { it > 0 } ?: 1.0
    val elapsedDays = period?.let {
        (java.time.LocalDate.parse(todayKey).toEpochDay() - java.time.LocalDate.parse(it.start).toEpochDay() + 1)
            .toInt().coerceAtLeast(1)
    } ?: 1
    val dailyAverage = sum.spent / elapsedDays
    // Same stored monthly limit the budget panel below edits: one budget, shown in the header too. Collected, not
    // read in the composition (review item, 25 Dec): the panel writes through a text field, and a plain `kv.get`
    // left the header on the old number until something else happened to recompose it.
    // Read once, synchronously, then follow the panel's writes (main, 25 Dec): publishing from a LaunchedEffect
    // meant the header said «مفيش حد شهري» for the frame before it ran, and a kv read is a preference lookup, not
    // work worth deferring. The effect only keeps the shared value in step with what is on disk.
    remember(kv) { MonthlyBudgetLimit.read(kv) }
    val budgetLimit by MonthlyBudgetLimit.value.collectAsState()

    fun persist(next: List<ExpensesLog.Expense>): Boolean {
        // The stored log would not parse: writing the in-memory list over it would
        // destroy the only copy. Refuse until it reads again.
        if (rowsUnreadable) {
            error = ExpensesChrome.tr("مصروفاتك المحفوظة على الجهاز مش قابلة للقراءة. ده مش معناه إن مفيش مصروفات.")
            return false
        }
        saved = ""
        when (ExpensesLog.saveIfCurrent(next, kv, rows)) {
            ExpensesLog.SaveResult.SAVED -> { rows = next; return true }
            ExpensesLog.SaveResult.CHANGED -> {
                error = ExpensesChrome.tr("المصروفات اتغيّرت. افتح الشاشة تاني وراجعها قبل الحفظ.")
                return false
            }
            ExpensesLog.SaveResult.FAILED -> Unit
        }
        // The list on screen must not claim a save the device refused.
        error = ExpensesChrome.tr("مقدرتش أحفظ على الجهاز. تأكد إن فيه مساحة فاضية.")
        return false
    }

    /** Persist first, tombstone after: a failed write must not leave a tombstone
     *  behind that deletes the row on the next load anyway. */
    fun deleteRow(id: String) {
        if (persist(rows.filter { it.id != id })) {
            error = if (ExpensesLog.recordDeletion(kv, id, now.toEpochMilli())) "" else
                ExpensesChrome.tr("المصروف اتمسح من الجهاز، بس ممكن يرجع مع المزامنة.")
        }
    }

    fun cancelEdit() {
        editingId = ""; amount = ""; note = ""; dateIso = todayKey; dateText = WorshipDateFormat.isoToDmy(todayKey); category = "food"; error = ""
    }

    fun startEdit(r: ExpensesLog.Expense) {
        editingId = r.id; saved = ""
        amount = ExpensesLog.jsNum(r.amount)
        category = if (CustomCategories.labelOf(r.category, customCats) != null) r.category else ExpensesLog.catOf(r.category).id
        note = r.note
        dateIso = r.date
        dateText = WorshipDateFormat.isoToDmy(r.date)
        error = ""; confirmId = ""
    }

    fun submit() {
        if (dateIso.isBlank() || dateIso > todayKey) {
            error = ExpensesChrome.tr("اكتب التاريخ بالشكل ده: يوم/شهر/سنة (مثال: 05/03/2026) ومش بعد النهارده.")
            return
        }
        if (editingId.isNotEmpty()) {
            val r = ExpensesLog.updateExpense(rows, editingId, amount, category, note, dateIso, CustomCategories.labelOf(category, customCats))
            if (!r.ok) {
                error = when (r.error) {
                    "missing" -> ExpensesChrome.tr("المصروف ده مش موجود. ممكن يكون اتمسح.")
                    "amount_too_large" -> ExpensesChrome.tr("المبلغ كبير قوي. راجعه تاني.")
                    else -> ExpensesChrome.tr("اكتب المبلغ بالأرقام (مثال: 150).")
                }
                return
            }
            error = ""
            // Only claim it saved once the write actually succeeded: the button must never show the saved
            // label while the red save error is on screen underneath it.
            if (!persist(r.rows ?: rows)) return
            cancelEdit()
            saved = "edit"
            return
        }
        val r = ExpensesLog.makeExpense(amount, category, note, dateIso, now, categoryLabel = CustomCategories.labelOf(category, customCats))
        if (!r.ok) {
            error = if (r.error == "amount_too_large") ExpensesChrome.tr("المبلغ كبير قوي. راجعه تاني.") else ExpensesChrome.tr("اكتب المبلغ بالأرقام (مثال: 150).")
            return
        }
        val entry = r.entry
        if (entry == null) {
            error = ExpensesChrome.tr("اكتب المبلغ بالأرقام (مثال: 150).")
            return
        }
        error = ""
        if (!persist(listOf(entry) + rows)) return
        amount = ""; note = ""
        saved = "add"
    }

    ScreenScaffold(ExpensesChrome.tr("مصروفاتي"), nav) {
        RfCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MutedText(ExpensesChrome.tr("صرفت الشهر ده"))
                Row(Modifier.heightIn(min = eg.rafeeq.app.ui.fusion.FusionTokens.minTarget).semantics { selected = settings }.clickable(role = Role.Button) { settings = !settings }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.rf_account_settings_2), contentDescription = ExpensesChrome.tr("إعدادات بداية الشهر"), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    MutedText(ExpensesChrome.tr("إعدادات بداية الشهر"))
                }
            }
            // Zero spend is not a figure (removal list v3, item 8): «0.00» in display size read as a computed
            // number, and it was printed three times with «ج.م» apart from it. With nothing spent the card says
            // so once, and the figures come back the moment there is data.
            if (sum.spent <= 0.0) {
                Text(
                    // Zero spend is only "no expenses" when the log was actually read. A corrupt log also
                    // sums to zero, and this card said «لسه مفيش مصروفات» over a log card that said the
                    // stored rows cannot be read — two statements about the same file, opposite each other.
                    if (rowsUnreadable) ExpensesChrome.tr("مصروفاتك المحفوظة على الجهاز مش قابلة للقراءة. ده مش معناه إن مفيش مصروفات.")
                    else ExpensesChrome.tr("لسه مفيش مصروفات الشهر ده"),
                    fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold, color = onInk(),
                )
                // The card now carries the action it is talking about (Ahmed, 22 Dec): it said «لسه مفيش مصروفات»
                // while the form that fixes that sat further down the page, so the sentence pointed at nothing.
                // Same action, reached from where the eye already is: focus the amount field, which brings it into
                // view inside the page's scroll. The corrupt-log case keeps its own sentence and gets no button —
                // there is nothing to add there until the file is readable.
                if (!rowsUnreadable) {
                    Spacer(Modifier.height(8.dp))
                    ExpensesSaveButton(ExpensesChrome.tr("سجّل المصروف"), amount, { amountFocus.requestFocus() }, { submit() })
                }
            } else {
            // «الأفق» (30 Dec): with a monthly limit the month is a half-circle - spent against the budget, the
            // figure in its bowl. Without one there is nothing to measure against, so the figure stands alone.
            val gaugeLimit = budgetLimit
            if (gaugeLimit != null && gaugeLimit > 0) {
                val share = (sum.spent / gaugeLimit).toFloat()
                eg.rafeeq.app.ui.kit.HorizonGauge(
                    fraction = share, height = 128.dp, modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
                    fill = if (share >= 0.9f) p.danger else eg.rafeeq.app.ui.kit.Hz.accent,
                ) {
                    Text(ExpensesLog.fmtMoney(sum.spent), fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display),
                        fontWeight = FontWeight.Bold, color = onInk())
                    Text(ExpensesChrome.tr("من {limit} ج.م", mapOf("limit" to "\u2066${ExpensesLog.fmtMoney(gaugeLimit)}\u2069")),
                        fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), color = p.mutedText)
                }
            } else Row(verticalAlignment = Alignment.Bottom) {
                Text(ExpensesLog.fmtMoney(sum.spent), fontSize = RafeeqType.display, fontWeight = FontWeight.Bold, color = onAccent())
                Spacer(Modifier.width(8.dp))
                MutedText(ExpensesChrome.tr("ج.م"))
            }
            if (period != null) MutedText(ExpensesChrome.tr("من {start} لحد {end}", mapOf("start" to ExpensesLog.fmtDay(period.start), "end" to ExpensesLog.fmtDay(lastDay))))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    MutedText(ExpensesChrome.tr("النهارده"))
                    Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to "\u2066${ExpensesLog.fmtMoney(sum.today)}\u2069")), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
                }
                Column(Modifier.weight(1f)) {
                    MutedText(ExpensesChrome.tr("متوسط اليوم"))
                    Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to "\u2066${ExpensesLog.fmtMoney(dailyAverage)}\u2069")), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
                }
            }
            }
            // One local read: budgetLimit is a delegated property, so it cannot be smart-cast.
            val limit = budgetLimit
            if (limit != null) {
                val remaining = limit - sum.spent
                val pct = ((sum.spent / limit) * 100).toInt().coerceIn(0, 100)
                Spacer(Modifier.height(8.dp))
                MutedText(
                    if (remaining >= 0) ExpensesChrome.tr("الميزانية {limit} · فاضل {remaining} ج.م", mapOf("limit" to "\u2066${ExpensesLog.fmtMoney(limit)}\u2069", "remaining" to "\u2066${ExpensesLog.fmtMoney(remaining)}\u2069"))
                    else ExpensesChrome.tr("الميزانية {limit} · عدّيتها بـ {over} ج.م", mapOf("limit" to "\u2066${ExpensesLog.fmtMoney(limit)}\u2069", "over" to "\u2066${ExpensesLog.fmtMoney(-remaining)}\u2069"))
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(RafeeqRadius.bar)).background(if (dark) p.night else p.mintWash)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(pct / 100f).background(if (pct >= 90) p.danger else p.brand))
                }
            }
            if (!rowsUnreadable && period != null) {
                limit?.let { Everyday.allowance(it - sum.spent, todayKey, period.end) }?.let {
                    MutedText(Everyday.perDay(it))
                }
                remember(rows, period, todayKey) { Everyday.comparison(rows, period, todayKey) }?.let {
                    MutedText(Everyday.changeText(catLabel(it.category, customCats), it.delta))
                }
            }
            if (daily.any { it.total > 0 }) {
                Spacer(Modifier.height(12.dp))
                MutedText(ExpensesChrome.tr("آخر 7 أيام"))
                Spacer(Modifier.height(4.dp))
                // A real axis (main, 19 Dec): the scale is printed once at the top of the plot, the bars stand on a
                // zero line, and the day numbers sit under it. Every height is read off the same rule — the plot is
                // 48dp and a bar is its share of the tallest day — so the tallest bar IS the top tick, and no label
                // has to be invented to make the chart look explained.
                val plotDp = 48
                // The caption above already names the week; this row carries the scale alone. Printing the
                // name a second time here put the same two words on the same chart twice, 4dp apart.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ExpensesLog.fmtMoney(maxDaily), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                }
                Row(
                    Modifier.fillMaxWidth().height(plotDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    for (day in daily) {
                        val h = if (maxDaily <= 0) 1 else Math.round(plotDp * (day.total / maxDaily)).toInt().coerceAtLeast(if (day.total > 0) 2 else 1)
                        Box(
                            Modifier.weight(1f).height(h.dp)
                                .clip(RoundedCornerShape(RafeeqRadius.small))
                                .semantics {
                                    contentDescription = "${ExpensesLog.fmtDay(day.date)} · ${ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ltr(ExpensesLog.fmtMoney(day.total))))}"
                                }
                                .background(
                                    if (dark) {
                                        if (day.date == todayKey) p.brandLight else p.brandLight.copy(alpha = 0.65f)
                                    } else if (day.date == todayKey) p.brand else p.brand.copy(alpha = 0.45f)
                                )
                                .then(
                                    if (dark) Modifier else Modifier.border(
                                        1.dp, p.brand, RoundedCornerShape(RafeeqRadius.small),
                                    )
                                )
                        )
                    }
                }
                // The zero line the bars stand on.
                Box(Modifier.fillMaxWidth().height(1.dp).background(if (dark) p.nightLine else p.line))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (day in daily) {
                        Text(
                            day.date.substring(8, 10).toInt().toString(),
                            fontSize = RafeeqType.caption, color = onInk(),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (settings) {
                Spacer(Modifier.height(8.dp))
                MutedText(ExpensesChrome.tr("الشهر عندي بيبدأ يوم"))
                val daysState = rememberLazyListState()
                LazyRow(state = daysState, modifier = Modifier.fadeHorizontalEdges(daysState), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DAYS) { d ->
                        RfChip("$d", selected = startDay == d, onClick = {
                            startDay = d
                            ExpensesLog.saveStartDay(d, kv)
                        })
                    }
                }
                MutedText(ExpensesChrome.tr("مثلاً لو مرتبك بينزل يوم 27، اختار 27. الأيام من 1 لـ 28 بس عشان تكون موجودة في كل شهر."))
            }
        }

        Spacer(Modifier.height(12.dp))

        RfCard {
            if (editingId.isEmpty() && amount.isBlank() && note.isBlank()) {
                var quick by remember { mutableStateOf("") }
                RfField(value = quick, onValueChange = { quick = it.take(110) }, label = Everyday.quick,
                    placeholder = Everyday.example, singleLine = true, modifier = Modifier.fillMaxWidth())
                remember(quick) { Everyday.draft(quick) }?.let { entry ->
                    RfButton(Everyday.review + " · " + catLabel(entry.category, customCats), onClick = {
                        amount = entry.amount; category = entry.category; note = entry.note
                        quick = ""; error = ""; saved = ""
                    })
                }
                Spacer(Modifier.height(8.dp))
            }
            if (editingId.isNotEmpty()) MutedText(ExpensesChrome.tr("بتعدّل مصروف مسجّل"))
            RfField(
                value = amount,
                onValueChange = { amount = it; error = ""; saved = "" },
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
                label = ExpensesChrome.tr("صرفت كام؟"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                placeholder = ExpensesChrome.tr("مثال: 150"))
            Spacer(Modifier.height(8.dp))
            RfField(
                value = dateText,
                onValueChange = { raw ->
                    val masked = WorshipDateFormat.maskDmy(raw)
                    dateText = masked
                    // Written unconditionally, blank included: a cleared or impossible date must clear the value
                    // the form would submit, not leave the last valid date standing under a new amount.
                    dateIso = WorshipDateFormat.dmyToIso(masked)
                    error = ""; saved = ""
                },
                modifier = Modifier.fillMaxWidth(),
                label = ExpensesChrome.tr("التاريخ"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = ltr("05/03/2026"))
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                val columns = when {
                    maxWidth.value < 180f * scale -> 1
                    maxWidth.value < 270f * scale -> 2
                    else -> 3
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (catRow in ExpensesLog.EXPENSE_CATS.chunked(columns)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (c in catRow) {
                                CatChip(ExpensesChrome.tr(c.label), category == c.id, { category = c.id }, Modifier.weight(1f))
                            }
                            repeat(columns - catRow.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    // Custom names can be long; allot at least half a row even on a wide display.
                    val customColumns = columns.coerceAtMost(2)
                    for (catRow in customCats.chunked(customColumns)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (c in catRow) {
                                CatChip(ExpensesChrome.tr(c.label), category == c.id, { category = c.id }, Modifier.weight(1f))
                            }
                            repeat(customColumns - catRow.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            MutedText(ExpensesChrome.tr("إضافة تصنيف مخصص"))
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newCatText,
                    onValueChange = { if (it.length <= 30) newCatText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(ExpensesChrome.tr("اسم التصنيف الجديد"), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                RfButton(text = ExpensesChrome.tr("أضف"), onClick = {
                    val result = CustomCategories.add(customCats, newCatText, ExpensesLog.EXPENSE_CATS.map { it.label })
                    if (result.ok) {
                        val wrote = runCatching { kv.set(CustomCategories.KEY, CustomCategories.write(result.items)) }.isSuccess
                        if (wrote) {
                            customCats = result.items
                            result.id?.let { category = it }
                            newCatText = ""; error = ""
                        } else {
                            error = ExpensesChrome.tr("مقدرتش أحفظ على الجهاز. تأكد إن فيه مساحة فاضية.")
                        }
                    } else if (newCatText.isNotBlank()) {
                        // Duplicate label or the 20-category cap: say so instead of
                        // leaving the button looking dead.
                        error = ExpensesChrome.tr("التصنيف ده موجود قبل كده أو وصلت لآخر عدد من التصنيفات.")
                    }
                })
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 80) note = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(ExpensesChrome.tr("ملحوظة (اختياري)"), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            if (error.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(error, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.danger)
            }
            Spacer(Modifier.height(8.dp))
            // The primary button stays the action. It used to morph into a
            // «✓ اتسجّل» status that was still the submit button, so a second
            // tap on the confirmation produced the amount error. The saved
            // line stands on its own; the ✓ glyph goes with it.
            if (saved.isNotEmpty()) {
                Text(
                    ExpensesChrome.tr(if (saved == "edit") "اتحفظ التعديل" else "اتسجّل المصروف"),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    fontWeight = FontWeight.SemiBold, color = p.brandText,
                )
                Spacer(Modifier.height(8.dp))
            }
            ExpensesSaveButton(
                ExpensesChrome.tr(if (editingId.isNotEmpty()) "احفظ التعديل" else "سجّل المصروف"),
                amount, { amountFocus.requestFocus() }, { submit() },
            )
            if (editingId.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                RfAction(ExpensesChrome.tr("إلغاء التعديل"), { cancelEdit() }, Modifier.fillMaxWidth(), family = RfActionFamily.Secondary)
            }
        }

        // The log comes straight after the chart, before the category breakdown (main, 19 Dec): the number, the
        // week, then what was actually spent — the three things a person opens this screen for, above the fold.
        if (!startAdd) {
        Spacer(Modifier.height(12.dp))
        RfCard {
            SectionTitle(ExpensesChrome.tr("آخر المصروفات"))
            val visible = sum.rows.take(shown)
            if (visible.isEmpty()) {
                EmptyState(
                    if (rowsUnreadable) ExpensesChrome.tr("مصروفاتك المحفوظة على الجهاز مش قابلة للقراءة. ده مش معناه إن مفيش مصروفات.")
                    else ExpensesChrome.tr("لسه مفيش مصروفات في الشهر ده"),
                    if (rowsUnreadable) ExpensesChrome.tr("جرّب تقفل التطبيق وتفتحه تاني، ولو فضلت كده ابعتلنا من الدعم.")
                    else ExpensesChrome.tr("اكتب المبلغ فوق واختار النوع."), art = eg.rafeeq.app.ui.kit.EmptyArt.WALLET
                )
            } else {
                var lastDate = ""
                for (r in visible) {
                    if (r.date != lastDate) {
                        lastDate = r.date
                        MutedText(if (r.date == todayKey) ExpensesChrome.tr("النهارده") else ExpensesLog.fmtDay(r.date))
                    }
                    val cat = ExpensesLog.catOf(r.category)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CatIcon(r.category, 17)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.note.ifBlank { catLabel(r.category, customCats) }, fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold, color = onInk())
                            if (r.note.isNotBlank()) MutedText(catLabel(r.category, customCats))
                        }
                        Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to "\u2066${ExpensesLog.fmtMoney(r.amount)}\u2069")), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
                        Spacer(Modifier.width(2.dp))
                        Box(Modifier.size(48.dp).clickable(role = Role.Button) { startEdit(r) }.semantics(mergeDescendants = true) { contentDescription = ExpensesChrome.tr("عدّل المصروف") }, contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.rf_pencil),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        val asking = confirmId == r.id
                        if (asking) {
                            // The confirm step says so in words: a tint change on a 16dp
                            // icon was the only sign the next tap deletes.
                            RfAction(
                                ExpensesChrome.tr("اضغط تاني للحذف"),
                                { confirmId = ""; deleteRow(r.id) },
                                family = RfActionFamily.Danger, small = true,
                                iconRes = R.drawable.rf_trash_2,
                            )
                        } else Box(
                            Modifier.size(48.dp).clickable(role = Role.Button) { confirmId = r.id }
                                .semantics(mergeDescendants = true) { contentDescription = ExpensesChrome.tr("حذف المصروف") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painterResource(R.drawable.rf_trash_2),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = onInk()
                            )
                        }
                    }
                }
                if (sum.rows.size > shown) RfButton(ExpensesChrome.tr("عرض أكتر"), onClick = { shown += SHOW_STEP })
            }
        }
        }
        if (!startAdd && sum.cats.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            RfCard {
                SectionTitle(ExpensesChrome.tr("راحت فين؟"))
                for (c in sum.cats) {
                    val cat = ExpensesLog.catOf(c.id)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CatIcon(c.id, 14)
                            Spacer(Modifier.width(4.dp))
                            Text(catLabel(c.id, customCats), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = onInk())
                        }
                        Text(ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to "\u2066${ExpensesLog.fmtMoney(c.total)}\u2069")), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onInk())
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(RafeeqRadius.bar)).background(if (dark) p.night else p.mintWash)) {
                        val frac = maxOf(4, Math.round(c.total / maxCat * 100)).coerceIn(0, 100) / 100f
                        Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(p.brand))
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }


        if (!startAdd) {
        Spacer(Modifier.height(12.dp))
        ExpensesExportCard(services = services, rows = rows, period = period, todayKey = todayKey)
        }

        if (!startAdd) {
        Spacer(Modifier.height(12.dp))
        SavingsGoalCard(services = services, todayKey = todayKey)
        }

        // The two cards sit next to each other and do not touch: the savings goal is one number a person aims at,
        // the recurring list is the bills they already owe (main, 29 Dec 2026).
        if (!startAdd) {
        Spacer(Modifier.height(12.dp))
        RecurringExpensesCard(services = services, todayKey = todayKey, onLog = { entry -> persist(listOf(entry) + rows) })
        }

        if (!startAdd) {
        Spacer(Modifier.height(12.dp))
        BudgetPanel(
            services = services,
            entries = rows,
            onAdd = { entry -> persist(listOf(entry) + rows) },
            onDelete = { id -> deleteRow(id) }
        )
        }

        Spacer(Modifier.height(12.dp))
        // Explicit bottom padding inside the scroll: the save button (and the
        // last card) can scroll fully clear of the tab bar instead of ending
        // cut underneath it.
        Spacer(Modifier.height(96.dp))
    }
}

/** period.end minus one day, as a date key (Expenses.jsx lastDay). */
private fun periodEndMinusOne(end: String): String = try {
    java.time.LocalDate.parse(end).minusDays(1).toString()
} catch (e: Exception) { end }

/** Text colour that reads on both themes: the palette's ink on paper, its paper on night. */
@androidx.compose.runtime.Composable
private fun onInk(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.paper else p.ink
}

/** Accent that keeps contrast in the dark theme. */
@androidx.compose.runtime.Composable
private fun onAccent(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.brandLight else p.brand
}
