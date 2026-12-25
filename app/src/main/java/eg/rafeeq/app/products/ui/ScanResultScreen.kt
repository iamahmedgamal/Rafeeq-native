package eg.rafeeq.app.products.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.products.EvidenceKind
import eg.rafeeq.app.products.EvidenceNote
import eg.rafeeq.app.products.ListingBasis
import eg.rafeeq.app.products.ScanFacts
import eg.rafeeq.app.products.ScanResultLogic
import eg.rafeeq.app.products.ScanTone
import eg.rafeeq.app.products.ScanView
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.destructive
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.subtleText
import eg.rafeeq.app.ui.theme.warningTime
import eg.rafeeq.app.ui.theme.RafeeqRadius
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import eg.rafeeq.app.products.BarcodeLogic
import eg.rafeeq.app.products.ProductReporter
import eg.rafeeq.app.products.ProductSheetLogic
import kotlinx.coroutines.launch
import androidx.compose.material3.OutlinedTextField

/**
 * The screen a scanned barcode deserves: the verdict, and beside it what the
 * verdict rests on and when it was read.
 *
 * The old surface was two lines under the search field (`lookupNote` and
 * `unknownCode` in ProductsScreen), which meant a person could see «مقاطَع» with
 * nothing behind it. Here the verdict never stands alone: a card carries the
 * product, a second card carries the evidence — source page or recorded decision,
 * the date, and how the published list was read — and the missing case says so in
 * words instead of leaving a blank line that reads like a clean bill.
 */
@Composable
fun ScanResultScreen(
    facts: ScanFacts,
    onBack: () -> Unit,
    onScanAgain: () -> Unit,
    onOpenProduct: (() -> Unit)? = null,
    /**
     * The barcode report. Null on a build with no reporter, which keeps the button out instead of drawing a
     * control that cannot do anything.
     */
    reporter: ProductReporter? = null,
) {
    val view = remember(facts) { ScanResultLogic.view(facts) }
    // The optional name the report carries, kept above the button that sends it.
    var reportName by rememberSaveable(facts.code) { mutableStateOf("") }
    // No scaffold of its own (21 Dec review): this screen already renders inside ProductsScreen's scaffold,
    // so a second one drew two titles and two back arrows. The caller owns the frame; this owns the content.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        VerdictCard(view)
        EvidenceCard(view)
        if (view.reason != null || view.campaign != null || view.alternatives.isNotEmpty()) {
            WhyCard(view)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            RfButton(
                text = ProductsSearchAssistantChrome.tr("امسح تاني"),
                onClick = onScanAgain,
                modifier = Modifier.weight(1f),
            )
            if (view.productName != null && onOpenProduct != null && ScanResultLogic.showsVerdict(view)) {
                RfButtonSecondary(
                    text = ProductsSearchAssistantChrome.tr("افتح المنتج"),
                    onClick = onOpenProduct,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // The report, on the screen the person is actually standing on (main, 25 Dec): it used to exist only on
        // the card they reached by going back to the list, so a scan that ended in «مش في الكتالوج» offered no way
        // to say so. Same reporter, same target and same states as the card - the mapping lives in one file.
        // Only a real barcode the catalogue does not know - NOT an unreadable one. `showsVerdict` is false for
        // INVALID as well, and a misread would have taken one of the person's five daily reports and filed a
        // document keyed by the SHA-256 of a string nobody can scan again (main, 25 Dec). The code goes through
        // the same 8-14 digit rule the change-report path uses.
        val reportTarget = if (reporter != null && view.tone == ScanTone.NOT_IN_CATALOGUE) {
            ProductSheetLogic.codeReportTarget(facts.code, ProductSheetLogic.reportName(reportName))
        } else null
        if (reporter != null && reportTarget != null) {
            // The name the card asks for, asked here too (main, 25 Dec): the report is create-only, so a report
            // sent without a name closes that barcode with nothing in it for the person reviewing the list. It
            // stays optional - the card's own contract - but it is offered where the report is offered.
            OutlinedTextField(
                value = reportName,
                onValueChange = { reportName = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(ProductsSearchAssistantChrome.tr(BarcodeLogic.UNKNOWN_NAME_LABEL)) },
                shape = RoundedCornerShape(RafeeqRadius.control),
                colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
            )
            // "sending" is NOT in the saved state (main, 25 Dec, from the review): a rotation killed the coroutine
            // that would have cleared it and left the button reading «جارٍ التبليغ…» for good, with one of the
            // day's five reports possibly already spent. In flight lives in memory; only the outcome is saved.
            var reportOutcome by rememberSaveable(facts.code) { mutableStateOf("") }
            var sending by remember(facts.code) { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            RfButtonSecondary(
                text = ProductsSearchAssistantChrome.tr(BarcodeLogic.UNKNOWN_REPORT_BUTTON),
                onClick = {
                    // One report per tap, not one per double-tap - the card's own guard.
                    if (!sending) {
                        sending = true
                        reportOutcome = ""
                        scope.launch {
                            reportOutcome = barcodeReportState(reporter.report(reportTarget))
                            sending = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            barcodeReportMessage(if (sending) "sending" else reportOutcome)?.let { HonestyNote(it) }
        }
        HonestyNote(ProductsSearchAssistantChrome.tr("الحكم على المنتج من بيانات رفيق المؤرخة، مش رأي."))
    }
}

@Composable
private fun VerdictCard(view: ScanView) {
    val p = LocalRafeeq.current
    RfCard {
        // Announced politely when the card appears: a person who scanned a code hears the verdict without
        // hunting for it (21 Dec, Claude pass).
        // No verdict, no badge (locked rule; audit A32): a product with no
        // ruling gets the title and the honesty note below, never a pill
        // that reads as a third verdict. The live region only wraps a real
        // badge or the invalid-code status.
        if (view.tone != ScanTone.NOT_IN_CATALOGUE) {
            Box(
                Modifier.semantics(mergeDescendants = true) {
                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                },
            ) {
                VerdictPill(view.tone)
            }
        }
        val name = view.productName ?: view.productNameEn
        Text(
            text = when {
                name != null -> name
                view.tone == ScanTone.NOT_IN_CATALOGUE -> ProductsSearchAssistantChrome.tr("المنتج ده مش في كتالوج رفيق")
                else -> ProductsSearchAssistantChrome.tr("كود مش مقروء")
            },
            fontSize = RafeeqType.heading,
            lineHeight = RafeeqType.lineHeight(RafeeqType.heading),
            fontWeight = RafeeqType.titleWeight,
            color = p.onCardText,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = listOfNotNull(view.brand, view.category).joinToString(" · ")
        if (sub.isNotEmpty()) {
            Text(
                text = sub,
                fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = p.subtleText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The digits the person is holding, Western, never a padded GTIN.
        Text(
            text = ProductsSearchAssistantChrome.tr("الباركود {code}", mapOf("code" to ScanResultLogic.displayCode(view.code))),
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = p.mutedText,
            maxLines = 1,
        )
        when (view.tone) {
            ScanTone.NOT_IN_CATALOGUE -> HonestyNote(
                ProductsSearchAssistantChrome.tr("مفيش حكم: الكود صح، بس مش عندنا عنه بيانات. مش معناها إنه سليم."),
            )
            ScanTone.INVALID -> view.invalidReason?.let { HonestyNote(ProductsSearchAssistantChrome.tr(it)) }
            else -> Unit
        }
    }
}

@Composable
private fun VerdictPill(tone: ScanTone) {
    // The two real verdicts draw the app's one badge (21 Dec, Claude pass): a hand-built 8dp pill was a
    // second badge in the same app. No verdict draws nothing here (the caller
    // does not even compose this for NOT_IN_CATALOGUE); only an unreadable
    // code keeps a neutral status pill, because that is an error state,
    // not a ruling about the product.
    when (tone) {
        ScanTone.LISTED -> VerdictBadge(ProductsSearchAssistantChrome.tr("مقاطَع"), boycott = true)
        ScanTone.REVIEWED -> VerdictBadge(ProductsSearchAssistantChrome.tr("مش مقاطَع"), boycott = false)
        ScanTone.NOT_IN_CATALOGUE -> Unit
        ScanTone.INVALID -> NeutralPill(
            ProductsSearchAssistantChrome.tr("كود غلط"),
            LocalRafeeq.current.warningTime,
        )
    }
}

@Composable
private fun NeutralPill(label: String, ink: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(RafeeqRadius.small))
            .background(LocalRafeeq.current.selectedFill)
            .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
    ) {
        Text(
            text = label,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
        )
    }
}

/** An honesty note about what the data does and does not support: body size, card ink, never the faintest line. */
@Composable
private fun HonestyNote(text: String) {
    Text(
        text = text,
        fontSize = RafeeqType.body,
        lineHeight = RafeeqType.lineHeight(RafeeqType.body),
        color = LocalRafeeq.current.onCardText,
    )
}

@Composable
private fun EvidenceCard(view: ScanView) {
    val p = LocalRafeeq.current
    if (!ScanResultLogic.showsVerdict(view)) return
    RfCard {
        SectionTitle(ProductsSearchAssistantChrome.tr("على إيه الحكم"))
        EvidenceRow(
            label = ProductsSearchAssistantChrome.tr("المصدر"),
            value = view.source ?: ProductsSearchAssistantChrome.tr("مصدر غير مسجّل"),
            muted = view.source == null,
            link = view.source,
        )
        EvidenceRow(
            label = ProductsSearchAssistantChrome.tr("تاريخ القراءة"),
            value = view.verifiedAt ?: ProductsSearchAssistantChrome.tr("تاريخ غير مسجّل"),
            muted = view.verifiedAt == null,
        )
        EvidenceRow(
            label = ProductsSearchAssistantChrome.tr("أساس الحكم"),
            value = when (view.evidence) {
                EvidenceKind.PUBLISHED_PAGE -> ProductsSearchAssistantChrome.tr("صفحة منشورة")
                EvidenceKind.RECORDED_DECISION -> ProductsSearchAssistantChrome.tr("قرار مسجّل، من غير صفحة منشورة")
                EvidenceKind.NONE -> ProductsSearchAssistantChrome.tr("مفيش أساس مسجّل")
            },
            muted = view.evidence == EvidenceKind.NONE,
        )
        when (view.evidenceNote) {
            EvidenceNote.ABSENT_FROM_LIST -> HonestyNote(
                ProductsSearchAssistantChrome.tr("الحكم قايم على إن العلامة مش موجودة في القائمة المنشورة، مش على نص بيقولها."),
            )
            EvidenceNote.DECISION_ONLY -> HonestyNote(
                ProductsSearchAssistantChrome.tr("القرار ده مسجّل عندنا، ومفيش صفحة منشورة تقف وراه."),
            )
            EvidenceNote.NO_BASIS -> HonestyNote(
                ProductsSearchAssistantChrome.tr("الحكم ده من غير مصدر ولا تاريخ مسجّل — خده كإشارة، مش كدليل."),
            )
            EvidenceNote.NO_DATE -> HonestyNote(
                ProductsSearchAssistantChrome.tr("مفيش تاريخ مسجّل لآخر قراءة، فمش عارفين الحكم ده لسه صح ولا لأ."),
            )
            EvidenceNote.NONE -> Unit
        }
    }
}

@Composable
private fun EvidenceRow(label: String, value: String, muted: Boolean, link: String? = null) {
    val p = LocalRafeeq.current
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Row(
        // One node per row for TalkBack: label and value are one fact, not two (21 Dec, Claude pass).
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
    ) {
        Text(
            text = label,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = p.mutedText,
            modifier = Modifier.weight(0.38f),
        )
        Text(
            text = value,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            fontWeight = if (muted) FontWeight.Normal else FontWeight.SemiBold,
            color = if (muted) p.subtleText else p.onCardText,
            // A Latin URL inside an Arabic column flipped the whole row (21 Dec, Claude pass): the value
            // keeps the paragraph direction and starts at the row's edge. Text has no textDirection
            // parameter, so it rides the style.
            style = androidx.compose.material3.LocalTextStyle.current.copy(
                textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrRtl,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
            ),
            // A long source URL used to stretch the card and squeeze the row at 390dp.
            maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(0.62f)
                .then(
                    if (link != null) Modifier.clickable(
                        onClickLabel = ProductsSearchAssistantChrome.tr("افتح المصدر"),
                    ) { runCatching { uri.openUri(link) } } else Modifier,
                ),
        )
    }
}

@Composable
private fun WhyCard(view: ScanView) {
    val p = LocalRafeeq.current
    RfCard {
        SectionTitle(ProductsSearchAssistantChrome.tr("ليه"))
        view.reason?.let {
            Text(
                text = it,
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                color = p.onCardText,
            )
        }
        // Local vals before the null checks: a delegated view property cannot smart-cast, and reading it
        // twice is two reads of the same fact.
        val campaign = view.campaign
        val campaignSource = view.campaignSource
        if (campaign != null) {
            EvidenceRow(
                label = ProductsSearchAssistantChrome.tr("الحملة"),
                value = campaign,
                muted = false,
            )
            if (campaignSource != null) {
                EvidenceRow(
                    label = ProductsSearchAssistantChrome.tr("مصدر الحملة"),
                    value = campaignSource,
                    muted = false,
                    link = campaignSource,
                )
            }
        }
        if (view.alternatives.isNotEmpty()) {
            SectionTitle(ProductsSearchAssistantChrome.tr("بدايل من سجل المراجعة — مش تقييم حالي"))
            for (alt in view.alternatives) {
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                    verticalAlignment = Alignment.Top,
                ) {
                    // The bullet is drawn, not typed into the string: a screen reader used to read it out.
                    Box(
                        Modifier
                            .padding(top = 7.dp)
                            .size(4.dp)
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .background(p.goldText),
                    )
                    Text(
                        text = alt,
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        color = p.goldText,
                    )
                }
            }
        }
    }
}
