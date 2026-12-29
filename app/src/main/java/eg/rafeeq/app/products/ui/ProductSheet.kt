package eg.rafeeq.app.products.ui

import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.i18n.Strings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.products.Product
import eg.rafeeq.app.products.ProductLogic
import eg.rafeeq.app.share.ShareCards
import eg.rafeeq.app.share.ShareResultButton
import eg.rafeeq.app.products.ProductReporter
import eg.rafeeq.app.products.ProductSheetLogic
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SourceEntry
import eg.rafeeq.app.ui.kit.SourcesIconButton
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.boycottFill
import eg.rafeeq.app.ui.theme.boycottText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import kotlinx.coroutines.launch
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Full product sheet — batch 2, replacing the batch-1 summary dialog.
 * Same record the directory card uses; everything the record holds on
 * one screen: verdict with its hedge, fact rows (absent rows hidden),
 * campaign + reason + campaign source for listed products, source +
 * verified date, alternatives in their two labelled layers, the CPA
 * consumer-rights checklist verbatim, the ODbL licence notice verbatim,
 * and the change report (barcode + printed name only, 5/day device cap).
 *
 * [reporter] is null when the app has no Firebase config; the sheet then
 * shows the honest unavailable line instead of a dead button.
 */
@Composable
fun ProductSheetContent(
    product: Product,
    reporter: ProductReporter?,
    onBack: () -> Unit,
    // The suggestion queue, opened on this product as a correction — the web opens the same sheet from its product
    // sheet with initialType="edit" (ProductSheet.jsx:133). Null in a build with no Firebase config.
    suggestions: eg.rafeeq.app.suggestions.SuggestionWiring? = null,
) {
    androidx.activity.compose.BackHandler(
        onBack = onBack,
    )

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            // No horizontal padding here: the sheet's only host is
            // ProductsScreen's ScreenScaffold, which already insets its
            // content 16dp on both sides. Adding lg again made the sheet
            // 32dp each side — narrower than the directory it opened from
            // (Ahmed, 2026-12-18: full width, 16dp both sides, no shift).
            .padding(
                top = RafeeqSpacing.md,
                bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding(),
            ),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
    ) {
        RfTextAction(ProductsSearchAssistantChrome.tr("رجوع للدليل"), onBack)
        SheetHeader(product)
        // Share this verdict as a clean card with the download link.
        ShareResultButton(ProductsSearchAssistantChrome.tr("شارك بطاقة المنتج"), kind = "product") {
            ShareCards.product(
                name = ProductLogic.productTitle(product),
                // No settled verdict -> blank, and ShareCards omits the verdict row.
                verdict = ProductSheetLogic.verdictLabel(product, Strings.lang == "en") ?: "",
                category = ProductsSearchAssistantChrome.tr(ProductLogic.categoryLabel(product.category)),
                origin = product.origin ?: "",
                alternatives = product.alternatives.map { it.name },
                english = Strings.lang == "en",
            )
        }
        FactRows(product)
        ProductSheetLogic.campaignBlock(product)?.let { CampaignCard(it) }
        AlternativesCards(product)
        // Muse 2026-12-18: sources behind one icon in the header (SourcesSheet),
        // never a link beside every row; licence stays in «حسابي» > «مصادر المعلومات».
        RightsCard()
        ReportCard(product, reporter)
        // «اقترح تعديل» on the row the person is looking at: the target carries the record's own id (the barcode
        // when the record has one), so the reviewer opens what was corrected instead of a message about a name.
        suggestions?.let {
            eg.rafeeq.app.suggestions.ui.SuggestionQueueCard(
                sender = it.sender,
                source = it.source,
                unavailableLine = ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_UNAVAILABLE),
                initialType = "edit",
                target = eg.rafeeq.app.suggestions.SuggestionQueue.Target(
                    kind = "product",
                    id = product.id ?: product.gtin ?: "",
                    label = ProductLogic.productTitle(product),
                ),
            )
        }
    }
}

/** Every source behind this sheet, labelled for the sources sheet. */
private fun productSources(product: Product): List<SourceEntry> = buildList {
    ProductSheetLogic.sourceUrl(product)?.let {
        // The record's own link IS the verdict's basis, so the sources sheet names it as that rather than as a
        // generic «المصدر» the person has to guess the role of.
        add(SourceEntry(ProductSheetLogic.verdictSourceLabel(product, Strings.lang == "en"), it))
    }
    ProductSheetLogic.httpsUrl(product.campaignSource)?.let {
        add(SourceEntry(ProductsSearchAssistantChrome.tr("سبب التصنيف"), it))
    }
    product.alternatives.forEach { alternative ->
        ProductSheetLogic.httpsUrl(alternative.source)?.let {
            add(SourceEntry(alternative.name, it))
        }
    }
}

@Composable
private fun SheetHeader(product: Product) {
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
            ProductImage(product, size = 72.dp)
            Text(
                ProductLogic.productTitle(product), fontSize = RafeeqType.title,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                lineHeight = RafeeqType.lineHeight(RafeeqType.title),
            )
            // One icon for every source behind this sheet (product, campaign,
            // alternatives) — seven sourced alternatives are one tap, not
            // seven external links down the page.
            SourcesIconButton(
                title = ProductLogic.productTitle(product),
                sources = productSources(product),
            )
        }
        // The Latin name under the Arabic one — the same rule the directory row follows (Muse, 21 Dec: Arabic
        // primary, Latin beneath). [ProductLogic.latinName] drops a code, so the supplier number that used to sit
        // here («3316993OH») never reaches the screen again (review, 21 Dec).
        ProductLogic.latinName(product)?.let { MutedText(it) }
        // No badge and no second sentence: a product with no verdict says its one fact in [verdictNote] below, and
        // the badge alone is what tells the two states apart (main, 20 Dec: «سيب سطر واحد بس … والفرق بين الحالتين
        // يبقى الشعار»). An extra «no sourced verdict yet» line said the same thing twice and brought the doubt back.
        ProductVerdictBadge(product)
        // The category is already a fact row below («التصنيف»), so the muted line here printed it twice — and for a
        // record with no known category that read as «أخرى» twice on one screen (removal list v3, item 7).
        if (ProductSheetLogic.missingVerdictEvidence(product)) {
            MutedText(ProductsSearchAssistantChrome.tr("ده تصنيف مسجّل في الدليل، لكن مصدر التصنيف مش مسجّل."))
        } else {
            ProductSheetLogic.verdictNote(product, Strings.lang == "en")?.let { MutedText(it) }
        }
        if (ProductSheetLogic.isBrandLevelRecord(product)) {
            MutedText(ProductsSearchAssistantChrome.tr(ProductSheetLogic.BRAND_LEVEL_NOTE))
        }
    }
}

/**
 * The one verdict badge in the app: red for boycott, green for not-boycotted, 10dp, white ink.
 *
 * Extracted (21 Dec, Claude pass) so the scan-result screen draws the same badge instead of building a
 * second one at 8dp. [ProductVerdictBadge] is the product-shaped caller; the scan screen has a verdict
 * with no Product, so it passes the label straight in.
 */
@Composable
internal fun VerdictBadge(label: String, boycott: Boolean) {
    Box(
        Modifier.clip(RoundedCornerShape(RafeeqRadius.small))
            .background(if (boycott) Color(0xFFB42318) else Color(0xFF11643E))
            .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
    ) {
        Text(
            label,
            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
            color = Color.White,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
    }
}

@Composable
internal fun ProductVerdictBadge(product: Product) {
    // Ahmed (relayed 2026-12-19): yes/no with source only. No settled
    // verdict -> no badge at all, and no empty row left behind (the
    // parents' spacedBy arrangement simply has one child fewer).
    val label = ProductSheetLogic.verdictLabel(product, Strings.lang == "en") ?: return
    VerdictBadge(label, ProductSheetLogic.verdictIsBoycott(product))
}

@Composable
private fun FactRows(product: Product) {
    val visibleProduct = product.copy(
        brand = ProductLogic.displayBrand(product),
    )

    val rows = ProductSheetLogic.rows(visibleProduct)
    if (rows.isEmpty()) return
    RfCard {
        // Labels are chrome (dictionary); values are record data and stay
        // verbatim, labelled as Arabic source in English mode. The category
        // value is fixed chrome vocabulary, so it translates and does not
        // trigger the source label.
        SourceNoteLabel(rows.filter { it.label != "التصنيف" }.map { it.value })
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(
                    color = LocalRafeeq.current.dividerLine,
                    modifier = Modifier.padding(vertical = RafeeqSpacing.xs),
                )
            }
            Row(Modifier.fillMaxWidth()) {
                MutedText(ProductsSearchAssistantChrome.tr(row.label), Modifier.weight(0.45f))
                Spacer(Modifier.width(RafeeqSpacing.md))
                Text(
                    if (row.label == "التصنيف") {
                        ProductsSearchAssistantChrome.tr(row.value)
                    } else {
                        row.value
                    },
                    fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f),
                )
            }
        }
    }
}

@Composable
private fun CampaignCard(block: ProductSheetLogic.CampaignBlock) {
    RfCard {
        SectionTitle(ProductsSearchAssistantChrome.tr("سبب التصنيف"))
        // Reason/campaign are research source text: Arabic verbatim,
        // explicitly labelled in English mode, never translated here.
        SourceNoteLabel(listOf(block.reason, block.campaign))
        block.reason?.let { Text(it, fontSize = RafeeqType.body) }
        block.campaign?.let { MutedText(it) }
    }
}

@Composable
private fun AlternativesCards(product: Product) {
    var compareOpen by remember(product.name) { mutableStateOf(false) }
    val allAlts = remember(product) { ProductLogic.alternativesLayers(product).flatMap { it.items } }
    if (compareOpen && allAlts.isNotEmpty()) {
        ProductCompareSheet(product = product, alternatives = allAlts, onClose = { compareOpen = false })
    }
    ProductLogic.alternativesLayers(product).forEach { layer ->
        RfCard {
            SectionTitle(ProductsSearchAssistantChrome.tr(layer.label))
            // Alternative names are proper names from data; their reasons
            // are research source text, Arabic verbatim + EN source label.
            SourceNoteLabel(layer.items.flatMap { listOf(it.name, it.reason) })
            layer.items.forEach { alternative ->
                // The alternative's source lives behind the header icon's
                // sheet, labelled with this name — not as a link on the row.
                Text(
                    alternative.name, fontSize = RafeeqType.body,
                    fontWeight = FontWeight.Bold,
                )
                ProductSheetLogic.cleanReason(alternative.reason)
                    ?.let { MutedText(it) }
            }
            if (allAlts.isNotEmpty()) {
                Spacer(Modifier.height(RafeeqSpacing.xs))
                eg.rafeeq.app.ui.kit.RfButtonSecondary(
                    text = ProductsSearchAssistantChrome.tr("قارن مع بديل"),
                    onClick = { compareOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}


@Composable
private fun RightsCard() {
    RfCard {
        SectionTitle(ProductsSearchAssistantChrome.tr("حقوقك كمستهلك"))
        // Checklist is verbatim consumer-protection source wording with no
        // dictionary entries: Arabic as-is, labelled in English mode.
        SourceNoteLabel(ProductSheetLogic.RIGHTS_CHECKLIST)
        ProductSheetLogic.RIGHTS_CHECKLIST.forEach { item ->
            Text("• $item", fontSize = RafeeqType.body)
        }
        SheetLink(
            ProductsSearchAssistantChrome.tr("صفحة الشكاوى — جهاز حماية المستهلك"),
            ProductSheetLogic.CPA_COMPLAINT_URL,
        )
    }
}

@Composable
private fun ReportCard(product: Product, reporter: ProductReporter?) {
    val target = ProductSheetLogic.changeReportTarget(product) ?: return
    var state by rememberSaveable(product.gtin, product.name) {
        mutableStateOf("")
    }
    val scope = rememberCoroutineScope()
    RfCard {
        when {
            reporter == null -> MutedText(ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_UNAVAILABLE))
            state == "sending" -> MutedText(ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_SENDING))
            state == "sent" -> MutedText(ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_SENT))
            state == "already" -> MutedText(ProductsSearchAssistantChrome.tr("المنتج ده مبلغ عنه قبل كده وهو في قائمة المراجعة."))
            state == "limit" -> MutedText(ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_LIMIT))
            state == "signin" -> MutedText(ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_SIGNIN))
            state == "failed" -> {
                MutedText(ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_FAILED))
                ReportButton {
                    state = "sending"
                    scope.launch { state = reporter.report(target).stateKey() }
                }
            }
            else -> ReportButton {
                state = "sending"
                scope.launch { state = reporter.report(target).stateKey() }
            }
        }
    }
}

@Composable
private fun ReportButton(onClick: () -> Unit) {
    RfTextAction(ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_BUTTON), onClick, Modifier.fillMaxWidth())
}

private fun ProductReporter.Outcome.stateKey(): String = when (this) {
    ProductReporter.Outcome.Sent -> "sent"
    ProductReporter.Outcome.Already -> "already"
    ProductReporter.Outcome.SignIn -> "signin"
    ProductReporter.Outcome.Limit -> "limit"
    ProductReporter.Outcome.Failed -> "failed"
}

/**
 * English-only "Source note — Arabic" label above source text that stays
 * Arabic verbatim. Arabic mode (and all-Latin source text) shows nothing.
 */
@Composable
private fun SourceNoteLabel(texts: List<String?>) {
    ProductSheetLogic.sourceLabel(Strings.lang == "en", texts)?.let { MutedText(it) }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold,
        color = LocalRafeeq.current.brandText,
    )
}

@Composable
private fun SheetLink(label: String, url: String) {
    val context = LocalContext.current
    var failed by androidx.compose.runtime.remember { mutableStateOf(false) }
    Column {
        Text(
            label, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            color = LocalRafeeq.current.brandText,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier.clickable {
                failed = runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.isFailure
            }.padding(vertical = RafeeqSpacing.xs),
        )
        if (failed) MutedText(ProductsSearchAssistantChrome.tr("الرابط ما فتحش على الجهاز ده."))
    }
}
