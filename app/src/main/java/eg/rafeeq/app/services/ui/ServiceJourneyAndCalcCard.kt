package eg.rafeeq.app.services.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.services.ServiceFeeCalculator
import eg.rafeeq.app.services.ServiceJourneyStore
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText

/**
 * Interactive per-service execution checklist (Item 9) + verified fee calculator (Item 10).
 */
@Composable
fun ServiceJourneyAndCalcSection(
    services: AppServices,
    service: GovernmentService,
    docs: List<String>,
    steps: List<String>,
    fees: List<ServiceFee>,
) {
    val p = LocalRafeeq.current
    val checklistItems = remember(docs, steps) {
        (docs.map { it.trim() } + steps.map { it.trim() }).filter { it.isNotEmpty() }.distinct()
    }
    if (checklistItems.isNotEmpty()) {
        var done by remember(service.id) { mutableStateOf(ServiceJourneyStore.read(services.store, service.id)) }
        var expanded by remember(service.id) { mutableStateOf(done.isNotEmpty()) }
        val (completed, total) = ServiceJourneyStore.progress(done, checklistItems.size)

        Spacer(Modifier.height(RafeeqSpacing.sm))
        RfCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle(TransitServicesChrome.tr("رحلة تنفيذ الإجراءات"))
                    MutedText(
                        TransitServicesChrome.tr("خلصت {done} من {total} خطوة (بيتحفظ على جهازك).", mapOf(
                            "done" to ltr("$completed"),
                            "total" to ltr("$total"),
                        ))
                    )
                }
                RfButtonSecondary(
                    text = TransitServicesChrome.tr(if (expanded) "إخفاء" else if (completed > 0) "كمّل" else "ابدأ الإجراءات"),
                    onClick = { expanded = !expanded },
                )
            }
            if (expanded) {
                Spacer(Modifier.height(RafeeqSpacing.xs))
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                val review = eg.rafeeq.app.core.rememberReviewMoment()
                checklistItems.forEachIndexed { idx, label ->
                    val checked = idx in done
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                // The same tick as RfCheckbox: a step done is felt, a step undone is silent.
                                if (!checked) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                done = ServiceJourneyStore.toggle(services.store, service.id, idx)
                                // The last step of the service ticked: a good moment for the Play rating sheet.
                                if (!checked && checklistItems.indices.all { it in done }) review()
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { done = ServiceJourneyStore.toggle(services.store, service.id, idx) },
                        )
                        Text(
                            label,
                            fontSize = RafeeqType.caption,
                            color = if (checked) p.mutedText else p.onCardText,
                            textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (completed > 0) {
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    RfButtonSecondary(
                        text = TransitServicesChrome.tr("إعادة تعيين الرحلة"),
                        onClick = {
                            ServiceJourneyStore.reset(services.store, service.id)
                            done = emptySet()
                        },
                    )
                }
            }
        }
    }

    val priced = remember(fees) { ServiceFeeCalculator.extractPriced(fees) }
    if (priced.size >= 2) {
        var selected by remember(service.id, priced) { mutableStateOf(setOf(priced.first().index)) }
        val totalEgp = ServiceFeeCalculator.total(priced, selected)

        Spacer(Modifier.height(RafeeqSpacing.sm))
        RfCard {
            SectionTitle(TransitServicesChrome.tr("حاسبة تكلفة الإجراءات"))
            MutedText(TransitServicesChrome.tr("اختر الرسوم الرسمية المعلنة لحساب الإجمالي التقريبي."))
            Spacer(Modifier.height(RafeeqSpacing.xs))
            priced.forEach { item ->
                val isChecked = item.index in selected
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { selected = if (isChecked) selected - item.index else selected + item.index }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = { selected = if (isChecked) selected - item.index else selected + item.index },
                    )
                    Text(item.label, Modifier.weight(1f), fontSize = RafeeqType.caption, color = p.onCardText)
                    Text(item.rawPrice, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.brandText)
                }
            }
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Text(
                TransitServicesChrome.tr("الإجمالي المحسوب: {total} ج.م", mapOf("total" to ltr(ExpensesLog.fmtMoney(totalEgp)))),
                fontSize = RafeeqType.body,
                fontWeight = FontWeight.Bold,
                color = p.brandText,
            )
        }
    }
}
