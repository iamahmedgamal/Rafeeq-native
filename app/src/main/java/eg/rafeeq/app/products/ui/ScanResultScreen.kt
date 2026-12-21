package eg.rafeeq.app.products.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.ScreenScaffold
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
) {
    val view = remember(facts) { ScanResultLogic.view(facts) }
    ScreenScaffold(
        title = ProductsSearchAssistantChrome.tr("نتيجة المسح"),
        onBack = onBack,
    ) {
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
        MutedText(ProductsSearchAssistantChrome.tr("الحكم على المنتج من بيانات رفيق المؤرخة، مش رأي."))
    }
}

@Composable
private fun VerdictCard(view: ScanView) {
    val p = LocalRafeeq.current
    RfCard {
        VerdictPill(view.tone)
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
            ScanTone.NOT_IN_CATALOGUE -> MutedText(
                ProductsSearchAssistantChrome.tr("مفيش حكم في الحالتين: الكود صح، بس مش عندنا عنه بيانات. مش معناها إنه سليم."),
            )
            ScanTone.INVALID -> view.invalidReason?.let { MutedText(ProductsSearchAssistantChrome.tr(it)) }
            else -> Unit
        }
    }
}

@Composable
private fun VerdictPill(tone: ScanTone) {
    val p = LocalRafeeq.current
    val label: String
    val fill: androidx.compose.ui.graphics.Color
    val ink: androidx.compose.ui.graphics.Color
    when (tone) {
        ScanTone.LISTED -> {
            label = ProductsSearchAssistantChrome.tr("مقاطَع")
            fill = p.destructive
            ink = if (LocalIsDark.current) p.ink else p.paper
        }
        ScanTone.REVIEWED -> {
            label = ProductsSearchAssistantChrome.tr("مش مقاطَع")
            fill = p.statusBadgeFill
            ink = p.statusBadgeText
        }
        ScanTone.NOT_IN_CATALOGUE -> {
            // No verdict at all, so no verdict colour (21 Dec review): it shared statusBadgeFill/Text
            // with REVIEWED and the two different outcomes looked identical. Neutral tokens, nothing new.
            label = ProductsSearchAssistantChrome.tr("مش في الكتالوج")
            fill = p.selectedFill
            ink = p.mutedText
        }
        ScanTone.INVALID -> {
            label = ProductsSearchAssistantChrome.tr("كود غلط")
            fill = p.statusBadgeFill
            ink = p.warningTime
        }
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(FusionTokens.actionRadius))
            .background(fill)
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
            EvidenceNote.ABSENT_FROM_LIST -> MutedText(
                ProductsSearchAssistantChrome.tr("الحكم قايم على إن العلامة مش موجودة في القائمة المنشورة، مش على نص بيقولها."),
            )
            EvidenceNote.DECISION_ONLY -> MutedText(
                ProductsSearchAssistantChrome.tr("القرار ده مسجّل عندنا، ومفيش صفحة منشورة تقف وراه."),
            )
            EvidenceNote.NO_BASIS -> MutedText(
                ProductsSearchAssistantChrome.tr("الحكم ده من غير مصدر ولا تاريخ مسجّل — خده كإشارة، مش كدليل."),
            )
            EvidenceNote.NO_DATE -> MutedText(
                ProductsSearchAssistantChrome.tr("مفيش تاريخ مسجّل لآخر قراءة، فمش عارفين الحكم ده لسه صح ولا لأ."),
            )
            EvidenceNote.NONE -> Unit
        }
        Box(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.sm).height(1.dp).background(p.dividerLine))
    }
}

@Composable
private fun EvidenceRow(label: String, value: String, muted: Boolean) {
    val p = LocalRafeeq.current
    Row(
        Modifier.fillMaxWidth(),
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
            // A long source URL used to stretch the card and squeeze the row at 390dp.
            maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.62f),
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
        if (view.campaign != null) {
            EvidenceRow(
                label = ProductsSearchAssistantChrome.tr("الحملة"),
                value = view.campaign,
                muted = false,
            )
            view.campaignSource?.let {
                EvidenceRow(
                    label = ProductsSearchAssistantChrome.tr("مصدر الحملة"),
                    value = it,
                    muted = false,
                )
            }
        }
        if (view.alternatives.isNotEmpty()) {
            SectionTitle(ProductsSearchAssistantChrome.tr("بدايل"))
            for (alt in view.alternatives) {
                Text(
                    text = "• $alt",
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.goldText,
                )
            }
        }
    }
}
