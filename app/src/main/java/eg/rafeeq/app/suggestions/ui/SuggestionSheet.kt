package eg.rafeeq.app.suggestions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.SuggestionsChrome
import eg.rafeeq.app.suggestions.BarcodeMissQueue
import eg.rafeeq.app.suggestions.BarcodeMissSender
import eg.rafeeq.app.suggestions.MySuggestion
import eg.rafeeq.app.suggestions.MySuggestionSource
import eg.rafeeq.app.suggestions.SentCodeStore
import eg.rafeeq.app.suggestions.SuggestionQueue
import eg.rafeeq.app.suggestions.SuggestionSender
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.mutedText
import kotlinx.coroutines.launch

/**
 * «اقترح أو بلّغ» — the queue's home, ported from the live web support card (`App.jsx` 1490-1497 and
 * `src/components/SuggestionSheet.jsx`): one card, one button, the four kinds, and the person's own rows with
 * their status underneath.
 *
 * A sheet, not a dialog: the app draws cards in place (the product sheet's own suggestion card does the same), and
 * a popup cannot be rendered in the screenshot harness at all, so a state that only exists in a popup would never
 * be looked at.
 *
 * `sender` is null when the build has no Firebase config: the card still opens, and the sheet says the queue is
 * unavailable instead of offering a button that goes nowhere.
 */
@Composable
fun SuggestionQueueCard(
    sender: SuggestionSender?,
    source: MySuggestionSource?,
    unavailableLine: String,
    initialType: String = "general",
    target: SuggestionQueue.Target = SuggestionQueue.Target("app", "", ""),
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var revision by rememberSaveable { mutableStateOf(0) }
    var rows by remember { mutableStateOf<List<MySuggestion>>(emptyList()) }
    LaunchedEffect(source, revision) { rows = source?.load().orEmpty() }

    RfCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    SuggestionsChrome.tr("اقترح أو بلّغ"),
                    fontSize = RafeeqType.title,
                    fontWeight = FontWeight.Bold,
                    color = LocalRafeeq.current.brandText,
                )
                MutedText(
                    SuggestionsChrome.tr("منتج ناقص، تعديل على خط أو خدمة، معلومة غلط، أو فكرة."),
                )
            }
            Spacer(Modifier.width(RafeeqSpacing.sm))
            RfChip(SuggestionsChrome.tr("اقتراح جديد"), selected = open) { open = !open }
        }
        if (open) {
            SuggestionSheet(
                sender = sender,
                unavailableLine = unavailableLine,
                initialType = initialType,
                target = target,
                onSent = { revision += 1 },
                onClose = { open = false },
            )
        }
        if (rows.isNotEmpty()) {
            Spacer(Modifier.height(RafeeqSpacing.sm))
            Text(
                SuggestionsChrome.tr("اقتراحاتك"),
                fontSize = RafeeqType.label,
                fontWeight = FontWeight.Bold,
                color = LocalRafeeq.current.mutedText,
            )
            for (row in rows.take(5)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            SuggestionsChrome.tr(SuggestionQueue.TYPES[row.type] ?: "اقتراح") +
                                row.target.label.trim().let { if (it.isEmpty()) "" else " · " + it },
                            fontSize = RafeeqType.body,
                            fontWeight = FontWeight.Bold,
                        )
                        MutedText(row.text.take(120))
                    }
                    Spacer(Modifier.width(RafeeqSpacing.sm))
                    val status = SuggestionsChrome.tr(SuggestionQueue.statusLabel(row.status))
                    val award = if (row.points > 0) {
                        " · " + SuggestionsChrome.tr("+{points} نقطة", mapOf("points" to row.points.toString()))
                    } else ""
                    MutedText(status + award)
                }
            }
        } else if (source != null) {
            MutedText(SuggestionsChrome.tr("اقتراحاتك من الجهاز ده بتظهر هنا مع حالتها."))
        }
    }
}

/**
 * The form itself. The four kinds are two lines of two, the way the web lays them out: three-then-one left the
 * last chip alone on its own line, which read as a lesser option.
 *
 * Nothing is claimed until the server has the row: a send that did not land keeps the person's words on screen
 * and says so, and a row that already exists today is told as "already reached us", not as a failure.
 */
@Composable
fun SuggestionSheet(
    sender: SuggestionSender?,
    unavailableLine: String,
    initialType: String = "general",
    target: SuggestionQueue.Target = SuggestionQueue.Target("app", "", ""),
    onSent: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    var type by rememberSaveable { mutableStateOf(initialType.takeIf { it in SuggestionQueue.TYPES } ?: "general") }
    var text by rememberSaveable { mutableStateOf("") }
    var productName by rememberSaveable { mutableStateOf("") }
    var gtin by rememberSaveable { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var productIntent by rememberSaveable { mutableStateOf("unsure") }
    var alternativeTo by rememberSaveable { mutableStateOf("") }
    var targetKind by rememberSaveable { mutableStateOf("app") }
    var targetLabel by rememberSaveable { mutableStateOf("") }
    var evidence by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val isProduct = type == "product"
    val isCorrection = type == "edit" || type == "error"
    val needsTarget = isCorrection && target.id.isBlank()
    val targetFor = if (needsTarget) SuggestionQueue.manualTarget(targetKind, targetLabel) else target
    val subject = target.label.trim()

    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        MutedText(
            if (subject.isNotEmpty()) SuggestionsChrome.tr("عن: {name}", mapOf("name" to subject))
            else SuggestionsChrome.tr("كل اقتراح بيتراجع قبل ما يتحط، ولو اتقبل بتاخد نقاط."),
        )
        for (pair in SuggestionQueue.TYPE_KEYS.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                for (key in pair) {
                    Row(Modifier.weight(1f)) {
                        RfChip(SuggestionsChrome.tr(SuggestionQueue.TYPES.getValue(key)), selected = type == key) {
                            type = key
                            state = ""
                        }
                    }
                }
            }
        }
        if (needsTarget) {
            MutedText(SuggestionsChrome.tr("حدّد الاقتراح عن إيه"))
            for (pair in SuggestionQueue.TARGET_KINDS.chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    pair.forEach { kind ->
                        Row(Modifier.weight(1f)) {
                            RfChip(SuggestionsChrome.tr(SuggestionQueue.TARGET_KIND_LABELS.getValue(kind)), selected = targetKind == kind) {
                                targetKind = kind; state = ""
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = targetLabel, onValueChange = { targetLabel = it.take(SuggestionQueue.Limits.TARGET_LABEL_MAX) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(SuggestionsChrome.tr("اسم الخدمة أو الخط أو الحاجة اللي بتتكلم عنها"), fontSize = RafeeqType.caption) },
                shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
            )
        }
        if (isProduct) {
            MutedText(SuggestionsChrome.tr("نوع طلب المراجعة"))
            for (pair in eg.rafeeq.app.products.ProductReviewIntent.labels.entries.toList().chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    pair.forEach { (key, label) ->
                        Row(Modifier.weight(1f)) {
                            RfChip(SuggestionsChrome.tr(label), selected = productIntent == key) { productIntent = key; state = "" }
                        }
                    }
                }
            }
            if (productIntent == "alternative") OutlinedTextField(
                value = alternativeTo, onValueChange = { alternativeTo = it.take(eg.rafeeq.app.products.ProductReviewIntent.ALTERNATIVE_MAX) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(SuggestionsChrome.tr("بديل عن أي منتج؟"), fontSize = RafeeqType.caption) },
                shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
            )
            OutlinedTextField(
                value = productName,
                onValueChange = { productName = it.take(SuggestionQueue.Limits.PAYLOAD_VALUE_MAX) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(SuggestionsChrome.tr("اسم المنتج"), fontSize = RafeeqType.caption) },
                shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            OutlinedTextField(
                value = gtin,
                onValueChange = { gtin = it.filter(Char::isDigit).take(14) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(SuggestionsChrome.tr("الباركود (اختياري)"), fontSize = RafeeqType.caption) },
                shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(SuggestionQueue.Limits.TEXT_MAX) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 8,
            placeholder = {
                Text(
                    if (isProduct) SuggestionsChrome.tr("إيه المنتج اللي ناقص؟ ولو تعرف البديل اكتبه.")
                    else if (isCorrection) SuggestionsChrome.tr("إيه المعلومة الغلط؟ والصحيح إيه؟")
                    else SuggestionsChrome.tr("اكتب الاقتراح بالتفصيل"),
                    fontSize = RafeeqType.body,
                )
            },
            shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        if (isCorrection || isProduct) OutlinedTextField(
            value = evidence, onValueChange = { evidence = it.take(SuggestionQueue.Limits.SOURCE_MAX) },
            modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
            label = { Text(SuggestionsChrome.tr("مصدر أو تاريخ ومكان التجربة (اختياري)"), fontSize = RafeeqType.caption) },
            shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
            colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
        )
        if (isCorrection || isProduct) MutedText(SuggestionsChrome.tr("ماتكتبش رقم قومي أو تليفون أو أي بيانات شخصية."))
        val message = when {
            state.startsWith("problem:") -> state.removePrefix("problem:")
            state == "signin" -> SuggestionsChrome.tr("سجّل دخولك بحساب Google الأول عشان الاقتراح يتحسب لصاحب حساب.")
            state == "already" -> SuggestionsChrome.tr("الاقتراح ده وصلنا قبل كده النهاردة.")
            state == "failed" -> SuggestionsChrome.tr("الاقتراح ما وصلش للسيرفر. اللي كتبته لسه عندك، جرّب تاني.")
            state == "pending" -> SuggestionsChrome.tr("لسه ماجاش تأكيد من السيرفر. ممكن الاقتراح يوصل لما النت يرجع؛ اللي كتبته لسه هنا.")
            state == "unavailable" -> unavailableLine
            else -> null
        }
        message?.let {
            Text(it, fontSize = RafeeqType.caption, color = LocalRafeeq.current.failure)
        }
        when {
            state == "sent" -> {
                Text(
                    SuggestionsChrome.tr("وصلنا اقتراحك واتحفظ على السيرفر. فريق رفيق بيراجعه، ولو اتقبل بتاخد نقاط على حسابك."),
                    fontSize = RafeeqType.body,
                    fontWeight = FontWeight.Bold,
                )
                RfButton(SuggestionsChrome.tr("تمام"), onClick = onClose, modifier = Modifier.fillMaxWidth())
            }
            else -> RfButton(
                text = if (state == "sending") SuggestionsChrome.tr("جارٍ الإرسال…") else SuggestionsChrome.tr("إرسال الاقتراح"),
                enabled = state != "sending",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (state == "sending") return@RfButton
                    if (sender == null) {
                        state = "unavailable"
                        return@RfButton
                    }
                    if (isCorrection && SuggestionQueue.collapse(text).length < SuggestionQueue.Limits.TEXT_MIN) {
                        state = "problem:" + SuggestionsChrome.tr("اكتب الاقتراح في سطر واضح")
                        return@RfButton
                    }
                    if (isProduct && productName.isBlank() && gtin.isBlank()) {
                        state = "problem:" + SuggestionsChrome.tr("اكتب اسم المنتج أو الباركود")
                        return@RfButton
                    }
                    if (isProduct) {
                        val problem = eg.rafeeq.app.products.ProductReviewIntent.problem(productIntent, alternativeTo)
                        if (problem != null) { state = "problem:" + SuggestionsChrome.tr(problem); return@RfButton }
                        if (SuggestionQueue.collapse(text).length < SuggestionQueue.Limits.TEXT_MIN) {
                            state = "problem:" + SuggestionsChrome.tr("اكتب الاقتراح في سطر واضح")
                            return@RfButton
                        }
                    }
                    val body = when {
                        isProduct -> eg.rafeeq.app.products.ProductReviewIntent.note(productIntent, alternativeTo) + " — " + SuggestionQueue.correctionText(text, evidence)
                        isCorrection -> SuggestionQueue.correctionText(text, evidence)
                        else -> text
                    }
                    val draft = SuggestionQueue.draft(
                        type = type,
                        text = body,
                        target = targetFor,
                        productName = productName,
                        gtin = gtin,
                    )
                    val problem = SuggestionQueue.problem(draft)
                    if (problem != null) {
                        // {max} is the only placeholder any of these keys carries, so passing it always is harmless
                        // and keeps the length message translatable (28 Dec).
                        state = "problem:" + SuggestionsChrome.tr(problem, mapOf("max" to "${SuggestionQueue.Limits.TEXT_MAX}"))
                        return@RfButton
                    }
                    state = "sending"
                    scope.launch {
                        state = when (sender.send(draft)) {
                            SuggestionSender.Outcome.Sent -> "sent"
                            SuggestionSender.Outcome.Already -> "already"
                            SuggestionSender.Outcome.SignIn -> "signin"
                            SuggestionSender.Outcome.Invalid -> "failed"
                            SuggestionSender.Outcome.Failed -> "failed"
                            SuggestionSender.Outcome.Pending -> "pending"
                        }
                        if (state == "sent") onSent()
                    }
                },
            )
        }
        MutedText(SuggestionsChrome.tr("مش بنطلبش منك بيانات زيادة عن حسابك، ومفيش حاجة بتتنشر باسمك."))
    }
}

/**
 * The automatic half: a barcode the directory could not place is reported once, without a tap, and the card says
 * so only when the report actually landed (`silentAutoReportState`). A code this device already sent is skipped
 * before the network, so a person who rescans the same shelf adds nothing to the counter.
 *
 * Renders one quiet line at most; the card's own one-tap button stays where it was for a retry.
 */
@Composable
fun UnknownBarcodeAutoReport(
    code: String?,
    sender: BarcodeMissSender?,
    store: SentCodeStore?,
    appVersion: String,
    name: String? = null,
) {
    var state by rememberSaveable(code) { mutableStateOf("") }
    LaunchedEffect(code, sender) {
        val target = code ?: return@LaunchedEffect
        if (sender == null || !BarcodeMissQueue.validCode(target)) return@LaunchedEffect
        if (store?.read()?.contains(target) == true) {
            state = BarcodeMissQueue.silentAutoReportState(BarcodeMissQueue.Outcome.Already)
            return@LaunchedEffect
        }
        val outcome = sender.report(target, name, appVersion)
        if (outcome == BarcodeMissQueue.Outcome.Sent) store?.remember(target)
        state = BarcodeMissQueue.silentAutoReportState(outcome)
    }
    val line = when (state) {
        "sent" -> SuggestionsChrome.tr("الباركود ده اتسجل للمراجعة.")
        "already" -> SuggestionsChrome.tr("الباركود ده مبلغ عنه قبل كده وهو في قايمة المراجعة.")
        else -> ""
    }
    if (line.isNotEmpty()) MutedText(line)
}
