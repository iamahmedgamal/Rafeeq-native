@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package eg.rafeeq.app.goals.ui

import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.i18n.HomeProfileChrome
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.worship.WorshipDateFormat
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * أهدافك وإنجازاتك, ported from src/components/Goals.jsx (2.10.53).
 * Copy is legacy verbatim; the logic lives in GoalsStore and is parity-tested.
 */
@Composable
fun GoalsScreen(services: AppServices, nav: Nav) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val store = services.store
    // «لسه مفيش أهداف» is a claim about the list. A payload that would not parse cannot support that claim, so the
    // screen gets the read's own outcome instead of an empty list it did not read.
    val goalState = remember { GoalsStore.readState(store.get(GoalsStore.KEY), store.get(GoalsStore.DELETED_KEY)) }
    var items by remember { mutableStateOf(eg.rafeeq.app.storage.StoredRead.valueOrEmpty(goalState)) }
    val goalsUnreadable = goalState is eg.rafeeq.app.storage.Stored.Broken
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(GoalsStore.CATEGORIES.first()) }
    var dueText by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    // Which list the screen is showing. «الشهر» is the default because most goals are monthly; «قادم» answers the
    // question the user actually asks («إيه الجاي»), and «الكل» is the old screen.
    var tab by remember { mutableStateOf("month") }
    var period by remember { mutableStateOf("month") }
    var reminderOn by remember { mutableStateOf(false) }
    var reminderTime by remember { mutableStateOf("") }
    var reminderError by remember { mutableStateOf("") }
    val nowMs = services.clock().toEpochMilli()
    var dueError by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<GoalsStore.Goal?>(null) }
    val titleFocus = remember { FocusRequester() }

    fun save(next: List<GoalsStore.Goal>): Boolean {
        // The same guard ExpensesScreen carries (main, 24 Dec): a payload that would not parse cannot be written
        // over, or the only copy of the person's goals is replaced by whatever this screen holds. Refuse, and say
        // why on the line that already carries the form's errors.
        val current = runCatching { GoalsStore.readState(store.get(GoalsStore.KEY), store.get(GoalsStore.DELETED_KEY)) }.getOrNull()
        if (goalsUnreadable || current == null || current is eg.rafeeq.app.storage.Stored.Broken) {
            dueError = ExpensesChrome.tr("أهدافك المحفوظة على الجهاز مش قابلة للقراءة. ده مش معناه إن مفيش أهداف.")
            return false
        }
        val latest = eg.rafeeq.app.storage.StoredRead.valueOrEmpty(current)
        if (!GoalsStore.matchesSnapshot(items, latest)) {
            items = latest
            dueError = ExpensesChrome.tr("الأهداف اتغيّرت. راجعها وجرّب تاني.")
            return false
        }
        val kept = try {
            val sidecar = store.get(GoalsStore.DELETED_KEY)
            GoalsStore.withoutDeleted(next, sidecar).also { store.set(GoalsStore.KEY, GoalsStore.write(it, sidecar)) }
        } catch (e: Exception) {
            dueError = ExpensesChrome.tr("مقدرتش أحفظ على الجهاز. تأكد إن فيه مساحة فاضية.")
            return false
        }
        items = kept
        // One call keeps the alarms equal to the list: a goal switched off, finished or deleted stops ringing, and a
        // goal added with a reminder starts. Same notifier and same re-arm path as the khatma reminder.
        eg.rafeeq.app.goals.GoalReminders.sync(store, kept, services.notifier)
        return true
    }

    fun deleteGoal(doomed: GoalsStore.Goal) {
        // List first, tombstone after (main, 24 Dec): the tombstone used to be written before the save, so a save
        // the device refused still left a tombstone behind that deleted the goal on the next load anyway. The
        // tombstone's job is to stop another device resurrecting it, which only matters once this write landed.
        val (next, sidecar) = GoalsStore.delete(items, doomed.id, store.get(GoalsStore.DELETED_KEY), services.clock().toEpochMilli())
        if (save(next)) store.set(GoalsStore.DELETED_KEY, sidecar)
    }

    // Milestones count everything ever finished; the header counts the list you are looking at. «أنجزت 10» earned
    // from ten different months is still earned; «3 من 5» said about a whole year would be a different, wrong fact.
    val stats = GoalsStore.stats(items)
    val scopeRows = when (tab) {
        "month" -> GoalsStore.inPeriod(items, "month", nowMs)
        "year" -> GoalsStore.inPeriod(items, "year", nowMs)
        "upcoming" -> GoalsStore.upcoming(items, nowMs)
        else -> items
    }
    val scopeStats = GoalsStore.stats(scopeRows)
    val visible = GoalsStore.visible(scopeRows, filter)
    val ink = if (dark) p.paper else p.ink
    val soft = if (dark) p.paper.copy(alpha = 0.7f) else p.ink.copy(alpha = 0.6f)

    // The app's own confirm, not Material's (main, 22 Dec).
    confirmDelete?.let { doomed ->
        eg.rafeeq.app.ui.kit.ConfirmModal(
            open = true,
            title = ExpensesChrome.tr("تحذف الهدف؟"),
            message = ExpensesChrome.tr("«{title}» هيتمسح نهائيًا، ومش هتقدر ترجعه.", mapOf("title" to doomed.title)),
            confirmText = ExpensesChrome.tr("احذف"),
            cancelText = ExpensesChrome.tr("إلغاء"),
            danger = true,
            onConfirm = { deleteGoal(doomed); confirmDelete = null },
            onCancel = { confirmDelete = null },
        )
    }

    ScreenScaffold(ExpensesChrome.tr("أهدافك"), nav) {
    Column(Modifier.fillMaxWidth()) { // ScreenScaffold already pads horizontally; a second 16dp squeezed every card

        // Header card: bg-nile, mint accent, white text (Goals.jsx:40-52).
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.sheet)).background(p.nile).padding(20.dp)
        ) {
            // The scaffold above already says «أهدافك» (Gemini's 48-shot review, item 7): the card repeated the
            // screen's own name in its biggest type, and that line plus its 16dp was the height that pushed the
            // save button under the fold on every width. The card keeps the numbers it exists for.
            if (items.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${scopeStats.done}", fontSize = RafeeqType.display, fontWeight = FontWeight.Bold, color = p.paper)
                            Text(" / ${scopeRows.size}", fontSize = RafeeqType.title, color = p.paper.copy(alpha = 0.6f))
                        }
                        Text(ExpensesChrome.tr("هدف تم إنجازه"), fontSize = RafeeqType.caption, color = p.paper.copy(alpha = 0.7f))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${scopeStats.progress}%", fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = p.paper)
                        Text(ExpensesChrome.tr("نسبة التقدم"), fontSize = RafeeqType.caption, color = p.paper.copy(alpha = 0.7f))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(RafeeqRadius.small))
                        .background(p.paper.copy(alpha = 0.15f))
                ) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(scopeStats.progress / 100f).background(p.mint)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when (tab) {
                        "month" -> ExpensesChrome.tr("خلصت {done} من {total} أهداف الشهر ده", mapOf("done" to scopeStats.done, "total" to scopeRows.size))
                        "year" -> ExpensesChrome.tr("خلصت {done} من {total} أهداف السنة دي", mapOf("done" to scopeStats.done, "total" to scopeRows.size))
                        else -> GoalsStore.activeLine(scopeStats.active)
                    },
                    fontSize = RafeeqType.caption, color = p.paper.copy(alpha = 0.65f)
                )
            } else {
                Spacer(Modifier.height(16.dp))
                Text(
                    ExpensesChrome.tr("لسه ما حددتش أهداف. ابدأ بهدف واحد صغير تحت، وكل خطوة هتفرق."),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.paper.copy(alpha = 0.8f)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Add form (Goals.jsx:54-62).
        RfCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.rf_plus), null, Modifier.size(16.dp), tint = p.brandText)
                Spacer(Modifier.width(8.dp))
                Text(ExpensesChrome.tr("ضيف هدف جديد"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 100) title = it },
                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
                singleLine = true,
                placeholder = { Text(ExpensesChrome.tr("مثلاً: أخلص ورق تجديد الرخصة"), fontSize = RafeeqType.body) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            Spacer(Modifier.height(8.dp))
            // The six categories had no heading (Gemini's 48-shot review, item 7): three rows of chips between
            // two fields read as part of the title field above them. The caption names the row, like «الفترة»
            // names the one under it.
            Text(
                ExpensesChrome.tr("التصنيف"),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = LocalRafeeq.current.mutedText,
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (cat in GoalsStore.CATEGORIES) {
                    // Translated for display only (review item, 25 Dec): the stored value stays the Arabic key, so a
                    // goal saved in English mode still matches its category, and a missing key falls back to itself.
                    RfChip(ExpensesChrome.tr(cat), selected = category == cat, onClick = { category = cat })
                }
            }
            Spacer(Modifier.height(8.dp))
            // The period decides which list the goal lands in. «الشهر» is the default: most goals are monthly.
            // «الفترة: » moved out of the three chips and became the row's own caption (Gemini's 48-shot review,
            // item 1): repeating it inside each chip made every chip carry 8 characters it did not need, so at 320
            // the third one was squeezed to an empty 18dp strip with no text at all, and at 390 it wrapped to two
            // lines. The caption says it once, and the three chips are now one word each.
            Text(
                ExpensesChrome.tr("الفترة"),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = LocalRafeeq.current.mutedText,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RfChip(ExpensesChrome.tr("الشهر"), period == "month") { period = "month" }
                RfChip(ExpensesChrome.tr("السنة"), period == "year") { period = "year" }
                // «مفتوح» lives in HomeProfileChrome already; a second copy in ExpensesChrome would make two
                // dictionaries define one key, which TranslationKeyCoverageTest refuses.
                RfChip(HomeProfileChrome.tr("مفتوح"), period == "open") { period = "open" }
            }
            Spacer(Modifier.height(8.dp))
            // Item 13: this was a placeholder and a cursor in an empty box, so it read as decoration rather than a
            // field. It has a label and a calendar that opens a real picker now; the masked form still types.
            var showDuePicker by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = dueText,
                onValueChange = { dueText = WorshipDateFormat.maskDmy(it); dueError = "" },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(ExpensesChrome.tr("الموعد المستهدف (اختياري)"), fontSize = RafeeqType.body) },
                trailingIcon = {
                    eg.rafeeq.app.ui.kit.RfAction(
                        text = ExpensesChrome.tr("اختار الموعد المستهدف من التقويم"),
                        onClick = { showDuePicker = true },
                        modifier = Modifier.semantics { contentDescription = ExpensesChrome.tr("اختار الموعد المستهدف من التقويم") },
                        family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, iconOnly = true, iconRes = R.drawable.rf_calendar,
                    )
                }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            if (showDuePicker) {
                val duePicker = rememberDatePickerState()
                DatePickerDialog(
                    onDismissRequest = { showDuePicker = false },
                    confirmButton = {
                        RfTextAction(ExpensesChrome.tr("اختار"), {
                            duePicker.selectedDateMillis?.let { ms ->
                                val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                                // Latin digits: this text is parsed back by WorshipDateFormat.dmyToIso.
                                dueText = "%02d/%02d/%04d".format(java.util.Locale.US, d.dayOfMonth, d.monthValue, d.year)
                                dueError = ""
                            }
                            showDuePicker = false
                        })
                    },
                    dismissButton = { RfTextAction(ExpensesChrome.tr("إلغاء"), { showDuePicker = false }) },
                ) { eg.rafeeq.app.ui.kit.ArabicDatePicker(state = duePicker) }
            }
            if (dueError.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(dueError, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.danger)
            }
            Spacer(Modifier.height(8.dp))
            // The reminder is the same daily alarm the khatma reminder uses, so it survives a reboot; the screen only
            // decides which goals are armed (see GoalReminders: never a finished goal).
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RfChip(ExpensesChrome.tr("تذكير يومي بالهدف"), reminderOn) {
                    reminderOn = !reminderOn
                    reminderError = ""
                }
                if (reminderOn) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = reminderTime,
                        onValueChange = { reminderTime = it.filter { c -> c.isDigit() || c == ':' }.take(5); reminderError = "" },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(ExpensesChrome.tr("الساعة (مثال: 20:30)"), fontSize = RafeeqType.body) },colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                }
            }
            if (reminderError.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(reminderError, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.danger)
            }
            Spacer(Modifier.height(12.dp))
            // Item 32: the button was grey and silent. It says what it is waiting for instead of being a dead control.
            if (title.isBlank()) {
                Text(ExpensesChrome.tr("اكتب اسم الهدف الأول عشان «إضافة الهدف» يتفعّل."), fontSize = RafeeqType.caption, color = p.mutedText)
                Spacer(Modifier.height(4.dp))
            }
            RfButton(
                text = ExpensesChrome.tr("إضافة الهدف"),
                enabled = title.isNotBlank(),
                onClick = {
                    // GoalsStore.add turns an unparsable due date into an empty one with no message, so the date is
                    // checked here, before the goal is written, and the message sits under the field that is wrong.
                    val due = WorshipDateFormat.dmyToIso(dueText)
                    if (dueText.isNotBlank() && due.isBlank()) {
                        dueError = ExpensesChrome.tr("اكتب التاريخ بالشكل ده: يوم/شهر/سنة (مثال: 20/12/2026).")
                        return@RfButton
                    }
                    if (reminderOn && eg.rafeeq.app.worship.KhatmaReminder.parse(reminderTime) == null) {
                        reminderError = ExpensesChrome.tr("الساعة مش مفهومة. اكتبها كده: 20:30")
                        return@RfButton
                    }
                    if (!save(
                        GoalsStore.add(
                            items, title, category, due, services.clock().toEpochMilli(),
                            period = period,
                            reminderEnabled = reminderOn,
                            reminderTime = if (reminderOn) reminderTime else "",
                        )
                    )) return@RfButton
                    title = ""
                    dueText = ""
                    dueError = ""
                    reminderTime = ""
                    reminderOn = false
                }
            )
        }

        Spacer(Modifier.height(12.dp))

        // Which list: the month you are in, the year, what is coming, or everything.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RfChip(ExpensesChrome.tr("الشهر"), tab == "month") { tab = "month"; filter = "all" }
            RfChip(ExpensesChrome.tr("السنة"), tab == "year") { tab = "year"; filter = "all" }
            RfChip(ExpensesChrome.tr("قادم"), tab == "upcoming") { tab = "upcoming"; filter = "all" }
            RfChip(ExpensesChrome.tr("الكل"), tab == "all") { tab = "all"; filter = "all" }
        }

        Spacer(Modifier.height(12.dp))

        // List + filters (Goals.jsx:64-71).
        RfCard {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(ExpensesChrome.tr("قائمة أهدافك"), Modifier.weight(1f).align(Alignment.CenterVertically), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RfChip(ExpensesChrome.tr("الكل"), filter == "all") { filter = "all" }
                    RfChip(ExpensesChrome.tr("لسه"), filter == "active") { filter = "active" }
                    RfChip(ExpensesChrome.tr("اتعملت"), filter == "done") { filter = "done" }
                }
            }
            Spacer(Modifier.height(12.dp))
            // A first-run empty list is already said once, in the header card above, and saying it twice makes the
            // screen look unsure it is empty. This card speaks only when it has a different fact: a filter with no
            // matches, or a store that could not be read (which is not the same as "no goals" and must never look
            // like it). The "اكتب أول هدف" button went with the duplicate: the add form is right above it.
            if (visible.isEmpty()) {
                if (items.isNotEmpty() || goalsUnreadable) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(R.drawable.rf_expenses_target), null, Modifier.size(24.dp), tint = p.brandText)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (items.isNotEmpty()) ExpensesChrome.tr("مفيش أهداف في الفلتر ده")
                            else ExpensesChrome.tr("أهدافك المحفوظة على الجهاز مش قابلة للقراءة. ده مش معناه إن مفيش أهداف."),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink
                        )
                        Spacer(Modifier.height(4.dp))
                        MutedText(
                            if (items.isNotEmpty()) ExpensesChrome.tr("جرّب فلتر تاني، أو أضف هدف جديد من الفورم فوق.")
                            // The unreadable state said what happened and stopped there: it now says what to do, with
                            // the same words the expenses screen already uses (main, 20 Dec).
                            else ExpensesChrome.tr("جرّب تقفل التطبيق وتفتحه تاني، ولو فضلت كده ابعتلنا من الدعم.")
                        )
                    }
                }
            } else {
                var shownGroup: String? = null
                for (goal in visible) {
                    if (tab == "upcoming") {
                        val due = GoalsStore.dueDay(goal.due)
                        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        val group = when {
                            due == null -> "بعد كده"
                            due.isBefore(today) -> "فات وقته"
                            due == today -> "النهارده"
                            else -> "بعد كده"
                        }
                        if (group != shownGroup) {
                            shownGroup = group
                            Spacer(Modifier.height(8.dp))
                            Text(
                                ExpensesChrome.tr(group),
                                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                                // Overdue is the one group that is a warning, not a heading.
                                color = if (group == "فات وقته") p.danger else p.mutedText,
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // A toggle, not a bare clickable icon: it announces its state, and the touch target is 48dp
                        // around the 21dp glyph instead of being the glyph itself.
                        Box(
                            Modifier
                                .size(48.dp)
                                .toggleable(
                                    value = goal.done,
                                    role = Role.Checkbox,
                                    onValueChange = { save(GoalsStore.toggle(items, goal.id, services.clock().toEpochMilli())) }
                                )
                                .semantics {
                                    contentDescription = if (goal.done) "إلغاء الإنجاز" else "تحديد كمنجز"
                                    stateDescription = if (goal.done) "منجز" else "مش منجز"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painterResource(if (goal.done) R.drawable.rf_check_circle_2 else R.drawable.rf_expenses_circle),
                                contentDescription = null,
                                Modifier.size(20.dp),
                                tint = p.brandText
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                goal.title,
                                fontSize = RafeeqType.caption,
                                fontWeight = FontWeight.Bold,
                                color = if (goal.done) soft else ink,
                                textDecoration = if (goal.done) TextDecoration.LineThrough else null
                            )
                            Spacer(Modifier.height(2.dp))
                            MutedText(
                                ExpensesChrome.tr(goal.category) + if (goal.due.isNotBlank()) ExpensesChrome.tr(" · الموعد {date}", mapOf("date" to WorshipDateFormat.isoToDmy(goal.due))) else ""
                            )
                        }
                        // One tap deletes a goal with no way back, so it asks first.
                        Box(
                            Modifier.size(48.dp).clickable { confirmDelete = goal }.semantics { contentDescription = ExpensesChrome.tr("حذف الهدف") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painterResource(R.drawable.rf_trash_2),
                                contentDescription = null,
                                Modifier.size(16.dp),
                                tint = soft
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Milestones (Goals.jsx:73-77).
        RfCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.rf_account_trophy), null, Modifier.size(16.dp), tint = p.brass)
                Spacer(Modifier.width(8.dp))
                Text(ExpensesChrome.tr("إنجازاتك"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
            }
            Spacer(Modifier.height(12.dp))
            for (row in GoalsStore.MILESTONES.chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (m in row) {
                        val unlocked = stats.done >= m.count
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(RafeeqRadius.row))
                                .background(
                                    if (unlocked) p.brass.copy(alpha = 0.1f)
                                    else if (dark) p.night2 else p.paper
                                )
                                .padding(12.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Icon(
                                    painterResource(R.drawable.rf_account_award), null, Modifier.size(16.dp),
                                    tint = if (unlocked) p.brass else soft
                                )
                                Text("${minOf(stats.done, m.count)}/${m.count}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (unlocked) ink else soft)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(m.title, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (unlocked) ink else soft)
                            Spacer(Modifier.height(2.dp))
                            Text(m.detail, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = soft)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(96.dp)) // clear of the floating R button
    }
}
}
