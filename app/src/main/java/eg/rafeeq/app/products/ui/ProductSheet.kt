package eg.rafeeq.app.products.ui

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import eg.rafeeq.app.products.Product
import eg.rafeeq.app.products.ProductLogic
import eg.rafeeq.app.products.ProductReporter
import eg.rafeeq.app.products.ProductSheetLogic
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import kotlinx.coroutines.launch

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
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(
                start = RafeeqSpacing.lg, top = RafeeqSpacing.md,
                end = RafeeqSpacing.lg, bottom = RafeeqSpacing.xl,
            ),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
    ) {
        TextButton(onClick = onBack) { Text("رجوع للدليل") }
        SheetHeader(product)
        FactRows(product)
        ProductSheetLogic.campaignBlock(product)?.let { CampaignCard(it) }
        AlternativesCards(product)
        SourceCard(product)
        RightsCard()
        LicenceCard()
        ReportCard(product, reporter)
    }
}

@Composable
private fun SheetHeader(product: Product) {
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        Text(
            product.name, fontSize = RafeeqType.title,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
        )
        product.nameEn?.takeIf { it.isNotBlank() && it != product.name }
            ?.let { MutedText(it) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            ProductVerdictBadge(product)
            MutedText(ProductLogic.categoryLabel(product.category))
        }
        MutedText(ProductSheetLogic.verdictNote(product))
        if (ProductSheetLogic.isBrandLevelRecord(product)) {
            MutedText(ProductSheetLogic.BRAND_LEVEL_NOTE)
        }
    }
}

@Composable
internal fun ProductVerdictBadge(product: Product) {
    val p = LocalRafeeq.current
    val listed = ProductSheetLogic.isListed(product)
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (listed) p.goldSurface else p.selectedFill)
            .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
    ) {
        Text(
            ProductSheetLogic.verdictLabel(product),
            fontSize = RafeeqType.caption, fontWeight = FontWeight.ExtraBold,
            color = if (listed) p.goldText else p.selectedText,
            maxLines = 1, softWrap = false,
        )
    }
}

@Composable
private fun FactRows(product: Product) {
    val rows = ProductSheetLogic.rows(product)
    if (rows.isEmpty()) return
    RfCard {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(
                    color = LocalRafeeq.current.mutedText,
                    modifier = Modifier.padding(vertical = RafeeqSpacing.xs),
                )
            }
            Row(Modifier.fillMaxWidth()) {
                MutedText(row.label)
                Spacer(Modifier.width(RafeeqSpacing.md))
                Text(
                    row.value, fontSize = RafeeqType.body,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CampaignCard(block: ProductSheetLogic.CampaignBlock) {
    RfCard {
        SectionTitle("سبب التصنيف")
        block.reason?.let { Text(it, fontSize = RafeeqType.body) }
        block.campaign?.let { MutedText(it) }
        block.sourceUrl?.let { SheetLink("مصدر الحملة", it) }
    }
}

@Composable
private fun AlternativesCards(product: Product) {
    ProductLogic.alternativesLayers(product).forEach { layer ->
        RfCard {
            SectionTitle(layer.label)
            layer.items.forEach { alternative ->
                val url = ProductSheetLogic.httpsUrl(alternative.source)
                if (url != null) {
                    SheetLink(alternative.name, url)
                } else {
                    Text(
                        alternative.name, fontSize = RafeeqType.body,
                        fontWeight = FontWeight.Bold,
                    )
                }
                alternative.reason?.takeIf { it.isNotBlank() }
                    ?.let { MutedText(it) }
            }
        }
    }
}

@Composable
private fun SourceCard(product: Product) {
    val source = ProductSheetLogic.sourceUrl(product)
    val verified = ProductSheetLogic.verifiedAt(product)
    if (source == null && verified == null) return
    RfCard {
        SectionTitle("المصدر")
        source?.let { SheetLink(ProductSheetLogic.linkHost(it), it) }
        verified?.let { MutedText("آخر مراجعة: $it") }
    }
}

@Composable
private fun RightsCard() {
    RfCard {
        SectionTitle("حقوقك كمستهلك")
        ProductSheetLogic.RIGHTS_CHECKLIST.forEach { item ->
            Text("• $item", fontSize = RafeeqType.body)
        }
        SheetLink(
            "صفحة الشكاوى — جهاز حماية المستهلك",
            ProductSheetLogic.CPA_COMPLAINT_URL,
        )
    }
}

@Composable
private fun LicenceCard() {
    RfCard {
        SectionTitle(ProductSheetLogic.LICENCE_TITLE)
        MutedText(ProductSheetLogic.LICENCE_NOTICE)
        SheetLink("Open Food Facts", ProductSheetLogic.OPEN_FOOD_FACTS_URL)
        SheetLink("ODbL 1.0", ProductSheetLogic.ODBL_URL)
        SheetLink("صفحة الإشعار", ProductSheetLogic.OFF_NOTICE_URL)
        MutedText(ProductSheetLogic.LICENCE_COVERAGE_NOTE)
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
            reporter == null -> MutedText(ProductSheetLogic.REPORT_UNAVAILABLE)
            state == "sending" -> MutedText(ProductSheetLogic.REPORT_SENDING)
            state == "sent" -> MutedText(ProductSheetLogic.REPORT_SENT)
            state == "already" -> MutedText(ProductSheetLogic.REPORT_SENT)
            state == "limit" -> MutedText(ProductSheetLogic.REPORT_LIMIT)
            state == "signin" -> MutedText(ProductSheetLogic.REPORT_SIGNIN)
            state == "failed" -> {
                MutedText(ProductSheetLogic.REPORT_FAILED)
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
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(ProductSheetLogic.REPORT_BUTTON)
    }
}

private fun ProductReporter.Outcome.stateKey(): String = when (this) {
    ProductReporter.Outcome.Sent -> "sent"
    ProductReporter.Outcome.Already -> "already"
    ProductReporter.Outcome.SignIn -> "signin"
    ProductReporter.Outcome.Limit -> "limit"
    ProductReporter.Outcome.Failed -> "failed"
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, fontSize = RafeeqType.body, fontWeight = FontWeight.ExtraBold,
        color = LocalRafeeq.current.brandText,
    )
}

@Composable
private fun SheetLink(label: String, url: String) {
    val context = LocalContext.current
    Text(
        label, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold,
        color = LocalRafeeq.current.brandText,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier.clickable {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }.padding(vertical = RafeeqSpacing.xs),
    )
}
