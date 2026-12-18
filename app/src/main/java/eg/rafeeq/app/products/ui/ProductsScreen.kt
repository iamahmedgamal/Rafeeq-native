@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.products.ui

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.ui.theme.mutedText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.products.BarcodeLogic
import eg.rafeeq.app.products.Product
import eg.rafeeq.app.products.ProductCatalog
import eg.rafeeq.app.products.FirestoreProductReporter
import eg.rafeeq.app.products.ProductLogic
import eg.rafeeq.app.products.ProductReporter
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.fusion.FusionPanel
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText

/**
 * Filter value for every product that is neither listed nor reviewed.
 * Deliberately not a data classification: the chip count is the remainder
 * (total − listed − reviewed), so the filter must select that same remainder
 * whatever classification strings future packs carry, or count and results
 * would disagree.
 */
private const val CLASS_UNCLASSIFIED = "unclassified"

/**
 * «دليل المنتجات» directory — batch 1 data/directory, batch 2 sheet.
 *
 * Replaces the placeholder screen that said no verified catalogue ships:
 * the bundled pack (375 products) now loads through the data-packs floor.
 * Search covers name/English name/aliases/brand/parent and barcode digits;
 * verdict chips («مقاطعة» / «مش في قائمة المقاطعة») and category chips filter,
 * results are ordered by category then verdict then name (closest name first
 * when searching) with category section headers while browsing, and each card
 * carries the product's own image from its record or a clean placeholder.
 * Tapping a product opens the
 * full product sheet (batch 2) in place, back returns to the directory
 * with query/filters intact.
 * Batch 3 adds barcode scan/manual lookup: a found code opens the sheet,
 * an unknown valid code gets the honest no-verdict card with a
 * missing-barcode report on the same barcodeMisses contract.
 */
@Composable
fun ProductsScreen(services: AppServices, nav: Nav) {
    val context = LocalContext.current
    // First entry parses ~3.3MB / ~6,500 rows (seed + OFF merge): that
    // read/parse/merge runs on IO, never on Main. Null = still loading,
    // distinct from a genuinely empty catalogue, so counts never flash 0.
    // Re-entry hits the process cache inside load() and returns at once.
    val productsState by produceState<List<Product>?>(initialValue = null, context) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ProductCatalog.load(context.applicationContext)
        }
    }
    val products = productsState ?: emptyList()
    var query by rememberSaveable { mutableStateOf("") }
    var classification by rememberSaveable { mutableStateOf(ProductLogic.CLASS_ALL) }
    var category by rememberSaveable { mutableStateOf(ProductLogic.CATEGORY_ALL) }
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var manualCode by rememberSaveable { mutableStateOf("") }
    var lookupNote by rememberSaveable { mutableStateOf<String?>(null) }
    var unknownCode by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = remember(products, selectedKey) {
        products.firstOrNull { productKey(it) == selectedKey }
    }
    // Change-report backend only with a Firebase config (transit-lane
    // guard); without one the sheet shows its honest unavailable line.
    val reporter: ProductReporter? = remember(services, context) {
        try {
            if (com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()) {
                FirestoreProductReporter(
                    context,
                    com.google.firebase.firestore.FirebaseFirestore.getInstance(),
                    services.auth,
                )
            } else null
        } catch (e: Exception) {
            null
        }
    }

    fun handleCode(raw: String) {
        selectedKey = null
        when (val result = BarcodeLogic.lookup(products, raw)) {
            is BarcodeLogic.Lookup.Found -> {
                unknownCode = null
                lookupNote = null
                selectedKey = productKey(result.product)
            }
            is BarcodeLogic.Lookup.Unknown -> {
                unknownCode = result.code
                lookupNote = BarcodeLogic.gs1Hint(result.code)
            }
            is BarcodeLogic.Lookup.Invalid -> {
                unknownCode = null
                lookupNote = result.reason
            }
        }
        scanning = false
    }

    val results = remember(products, query, classification, category) {
        if (classification == CLASS_UNCLASSIFIED) {
            ProductLogic.filter(products, query, ProductLogic.CLASS_ALL, category)
                .filter {
                    it.classification != ProductLogic.CLASS_LISTED &&
                        it.classification != ProductLogic.CLASS_REVIEWED
                }
        } else {
            ProductLogic.filter(products, query, classification, category)
        }
    }
    val categoryListState = rememberLazyListState()
    val counts = remember(products) { ProductLogic.categoryCounts(products) }
    // Counts sit on the chips themselves, in the open: listed + reviewed + the
    // remainder = the total (Ahmed's defect ٢: the numbers must add up). The
    // remainder keeps its hedged wording — not listed is not a clean bill —
    // and its count is the leftover, never a fourth figure to reconcile.


    // bottomClearance = false: the LazyColumn's own 96dp contentPadding
    // below is the one FAB clearance. With the scaffold's ~102dp stacked
    // on it the list ended in a ~198dp void.
    ScreenScaffold(ProductsSearchAssistantChrome.tr("دليل المنتجات"), nav, scroll = false, bottomClearance = false) {
        if (productsState == null) {
            LoadingState(ProductsSearchAssistantChrome.tr("بنجهّز المنتجات…"))
            return@ScreenScaffold
        }
        selected?.let { product ->
            ProductSheetContent(product, reporter) { selectedKey = null }
            return@ScreenScaffold
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // No horizontal padding here: ScreenScaffold already insets its
            // content by RafeeqSpacing.lg (16dp) on both sides, like every
            // other screen. Adding lg again made this directory 32dp each
            // side — visibly narrower than the rest of the app (screenshot
            // 95-directory-en, measured 96px margins vs 48px elsewhere).
            contentPadding = PaddingValues(
                top = RafeeqSpacing.sm,
                bottom = 96.dp, // clear of the floating R button
            ),
            // Fusion gap between list items.
            verticalArrangement = Arrangement.spacedBy(FusionTokens.gap),
        ) {
            item {
                // Search and barcode are ONE control block (screenshot 62:
                // search field, scan chip and manual-code row stacked as
                // three separate controls pushed the first product below
                // the fold). The scan chip now sits beside the search
                // field on the same row; the manual-code row stays
                // directly under it, and the scanner still opens
                // full-width below the row. No function is removed.
                Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    ) {
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            modifier = Modifier.weight(1f), singleLine = true,
                            placeholder = { Text(ProductsSearchAssistantChrome.tr("اسم المنتج أو العلامة أو الباركود"), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                            leadingIcon = {
                                Icon(painterResource(R.drawable.lucide_search), contentDescription = null)
                            },
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        )
                        if (!scanning) {
                            RfChip(ProductsSearchAssistantChrome.tr(BarcodeLogic.SCAN_BUTTON), selected = false) {
                                scanning = true
                            }
                        }
                    }
                    if (scanning) {
                        BarcodeScanner(
                            onCode = { code -> handleCode(code) },
                            onClose = { scanning = false },
                        )
                    }
                    // Field and button share one height, at least the
                    // field's natural 56dp: the field's natural height
                    // next to a 38dp chip read as two mismatched controls
                    // (screenshot 95-directory-en). A fixed 48dp squeezed
                    // the field under its floating label and the button
                    // under its 50dp action height, and neither could
                    // grow with the system font size; IntrinsicSize.Min
                    // lets the taller child set the row, both fill it.
                    Row(
                        modifier = Modifier.heightIn(min = 56.dp).height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    ) {
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = { manualCode = it },
                            modifier = Modifier.weight(1f).fillMaxHeight(), singleLine = true,
                            label = { Text(ProductsSearchAssistantChrome.tr(BarcodeLogic.MANUAL_LABEL)) },
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                            ),
                        )
                        RfButton(
                            text = ProductsSearchAssistantChrome.tr(BarcodeLogic.MANUAL_BUTTON),
                            modifier = Modifier.fillMaxHeight(),
                            onClick = { handleCode(manualCode) },
                        )
                    }
                    lookupNote?.let { note -> MutedText(ProductsSearchAssistantChrome.tr(note)) }
                    unknownCode?.let { code ->
                        UnknownBarcodeCard(code, reporter)
                    }
                }
            }
            item {
                // All three verdict states are chips in the same visual
                // language, so the counts add up in the open:
                // listed + reviewed + remainder = total (211 + 164 + 6189
                // = 6564 in the 2026-12-17 screenshot). The remainder used
                // to be a muted text line under the chips, which read as a
                // footnote instead of the third state it is. Its wording
                // must never sound like a clean bill: not on the list is
                // not the same as not boycotted.
                // Filters occupy at most two rows total: this verdict row
                // and the category row below, both single-row LazyRows.
                // Count line under the verdict chips: all + listed +
                // reviewed + remainder, computed from the same rows the
                // filter reads, so the three states add up in the open.
                val listedCount = products.count { it.classification == ProductLogic.CLASS_LISTED }
                val reviewedCount = products.count { it.classification == ProductLogic.CLASS_REVIEWED }
                // ONE counter line for the whole screen (screenshot 62
                // showed this line, a separate «النتائج» header with its
                // own count, and a count on every category header): the
                // results count leads this line, the verdict counts
                // follow, and no other counter is drawn.
                Text(
                    ProductsSearchAssistantChrome.tr("النتائج") + " " + results.size +
                        " · " + ProductsSearchAssistantChrome.tr("الكل") + " " + products.size +
                        " · " + ProductsSearchAssistantChrome.tr("مقاطعة") + " " + listedCount +
                        " · " + ProductsSearchAssistantChrome.tr("مش مقاطعة") + " " + reviewedCount +
                        " · " + ProductsSearchAssistantChrome.tr("مش في قائمة المقاطعة — غير مؤكد") + " " +
                        (products.size - listedCount - reviewedCount),
                    fontSize = RafeeqType.caption,
                    color = LocalRafeeq.current.mutedText,
                )
                // End padding like the category row below: the last
                // verdict chip scrolls fully into view with a margin
                // instead of stopping flush against the edge.
                LazyRow(
                    contentPadding = PaddingValues(end = RafeeqSpacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                ) {
                    item {
                        RfChip(ProductsSearchAssistantChrome.tr("الكل"), classification == ProductLogic.CLASS_ALL) {
                            classification = ProductLogic.CLASS_ALL
                        }
                    }
                    item {
                        RfChip(ProductsSearchAssistantChrome.tr("مقاطعة"), classification == ProductLogic.CLASS_LISTED) {
                            classification = ProductLogic.CLASS_LISTED
                        }
                    }
                    item {
                        RfChip(ProductsSearchAssistantChrome.tr("مش مقاطعة"), classification == ProductLogic.CLASS_REVIEWED) {
                            classification = ProductLogic.CLASS_REVIEWED
                        }
                    }
                    item {
                        RfChip(
                            ProductsSearchAssistantChrome.tr("مش في قائمة المقاطعة — غير مؤكد"),
                            classification == CLASS_UNCLASSIFIED,
                        ) {
                            classification = CLASS_UNCLASSIFIED
                        }
                    }
                }
            }
            item {
                // End padding lets the last chip scroll fully into view
                // with a margin instead of stopping flush against the edge,
                // and while more chips are off-screen a fade + chevron at
                // the end edge says so — a chip cut mid-word («Drinks 8…»,
                // count invisible) is the only scroll cue otherwise.
                Box {
                    LazyRow(
                        state = categoryListState,
                        contentPadding = PaddingValues(end = RafeeqSpacing.xl),
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    ) {
                        item {
                            RfChip(ProductsSearchAssistantChrome.tr("كل التصنيفات"), category == ProductLogic.CATEGORY_ALL) {
                                category = ProductLogic.CATEGORY_ALL
                            }
                        }
                        items(counts, key = { it.first }) { (key, count) ->
                            RfChip(
                                ProductsSearchAssistantChrome.tr(ProductLogic.categoryLabel(key)),
                                category == key,
                            ) { category = key }
                        }
                    }
                    if (categoryListState.canScrollForward) {
                        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        val fade = MaterialTheme.colorScheme.background
                        Box(
                            // Fixed height, not fillMaxHeight: inside a
                            // LazyColumn item the height constraint is the
                            // whole viewport, so filling it would blow the
                            // item up to screen height. 48dp matches the
                            // chip's own minimum height, so the fade covers
                            // the whole chip edge, not a band across it.
                            Modifier.align(Alignment.CenterEnd)
                                .width(40.dp).height(48.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        if (rtl) listOf(fade, fade.copy(alpha = 0f))
                                        else listOf(fade.copy(alpha = 0f), fade),
                                    ),
                                ),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Icon(
                                painterResource(
                                    if (rtl) R.drawable.lucide_chevron_left
                                    else R.drawable.lucide_chevron_right,
                                ),
                                contentDescription = null,
                                tint = LocalRafeeq.current.brandText,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            if (products.isEmpty()) {
                item {
                    EmptyProducts(
                        title = ProductsSearchAssistantChrome.tr("الدليل مش قابل للقراءة دلوقتي"),
                        body = ProductsSearchAssistantChrome.tr("ده مش معناه إن مفيش منتجات. جرّب تفتح القسم تاني، ولو استمرت المشكلة حدّث التطبيق."),
                    )
                }
            } else if (results.isEmpty()) {
                item {
                    EmptyProducts(
                        title = ProductsSearchAssistantChrome.tr("ملقيناش منتج مطابق"),
                        body = ProductsSearchAssistantChrome.tr("عدم الظهور في الدليل مش معناه إن المنتج مش مقاطعة — معناه إن معندناش معلومات كفاية عنه لسه. جرّب اسم تاني أو امسح الفلاتر."),
                    )
                }
            } else if (query.isBlank() && category == ProductLogic.CATEGORY_ALL) {
                // Browsing: one clear section per category, in display order
                // (filter() already sorted category → verdict → name).
                val groups = results.groupBy { it.category }
                groups.forEach { (key, group) ->
                    item(key = "header:$key") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ProductsSearchAssistantChrome.tr(ProductLogic.categoryLabel(key)),
                                fontSize = RafeeqType.body,
                                fontWeight = FontWeight.ExtraBold,
                                color = LocalRafeeq.current.brandText,
                            )
                        }
                    }
                    itemsIndexed(
                        group,
                        key = { index, product -> "$key:${productKey(product)}:$index" },
                    ) { _, product ->
                        ProductCard(product) { selectedKey = productKey(product) }
                    }
                }
            } else {
                itemsIndexed(
                    results,
                    key = { index, product -> "${productKey(product)}:$index" },
                ) { _, product ->
                    ProductCard(product) { selectedKey = productKey(product) }
                }
            }
            item {
                // «اقترح منتج أو تصحيح» — same queue as the web: pending in
                // Radar for team review, never a direct edit or auto-publish.
                // It sits AFTER the products (screenshot 62: it was one of
                // the controls stacked before the first product); the
                // LazyColumn's 96dp bottom contentPadding above keeps this
                // and the last product clear of the floating R button, so
                // the FAB never covers a product logo at rest. Content
                // stays full-width — bottom clearance only, no side lane.
                ProductSuggestCard(services)
            }
            // No source footer here: sources live only in «حسابي» > «مصادر المعلومات».
        }
    }

}

/** Stable selection key across rotation/process death. */
private fun productKey(product: Product): String =
    product.gtin ?: product.id ?: product.name


/**
 * One product, clearly: its own image (or the clean placeholder), name, one meta
 * line, and the verdict badge under the name — «مقاطعة» in solid red, or the calm
 * «مش في قائمة المقاطعة». The barcode lives on the sheet, not cluttering every card.
 *
 * Fusion measurements: FusionPanel surface (radius 18, 16dp sides), the
 * 48dp / radius-12 logo slot, a >=65dp row, 12dp gaps — and the verdict
 * badge stays under the name, where the long unconfirmed label («Not on
 * the boycott list — not confirmed» / «التصنيف غير مؤكد», the majority
 * state here) wraps instead of squeezing the name column as a trailing
 * pill would at 320dp in English. [ProductImage]'s own tile already
 * switches to dark Nile for light artwork, so no second white slot.
 * Verdict wording and colours are untouched (ProductVerdictBadge).
 */
@Composable
private fun ProductCard(product: Product, onClick: () -> Unit) {
    FusionPanel(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = FusionTokens.rowMinHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
            ProductImage(product, size = FusionTokens.logoSize)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
            ) {
                Text(
                    ProductLogic.displayName(product.name), fontSize = RafeeqType.body,
                    fontWeight = FontWeight.Bold, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                )
                val meta = listOfNotNull(
                    product.brand?.takeIf { it.isNotBlank() },
                    ProductLogic.categoryLabel(product.category).takeIf { it.isNotBlank() }
                        ?.let { ProductsSearchAssistantChrome.tr(it) },
                    product.origin?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    MutedText(meta)
                }
                ProductVerdictBadge(product)
            }
        }
    }
}

@Composable
private fun EmptyProducts(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = RafeeqSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.lucide_search), contentDescription = null,
            // brandText, not brand: brand is a palette field (no import
            // needed), but on the night background it measures ~3.2:1;
            // brandText is the same hue at readable strength both themes.
            tint = LocalRafeeq.current.brandText, modifier = Modifier.size(28.dp),
        )
        Text(title, fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
        MutedText(body)
    }
}

/**
 * Unknown valid barcode: honest no-verdict card + missing-barcode report
 * on the batch-2 barcodeMisses contract (create-only, real account,
 * 5/day device cap shared with change reports).
 */
@Composable
private fun UnknownBarcodeCard(code: String, reporter: ProductReporter?) {
    var name by rememberSaveable(code) { mutableStateOf("") }
    var state by rememberSaveable(code) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    RfCard {
        Text(
            ProductsSearchAssistantChrome.tr(BarcodeLogic.UNKNOWN_TITLE), fontSize = RafeeqType.body,
            fontWeight = FontWeight.Bold,
        )
        MutedText(ProductsSearchAssistantChrome.tr("باركود: {code}", mapOf("code" to code)))
        MutedText(ProductsSearchAssistantChrome.tr(BarcodeLogic.UNKNOWN_BODY))
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(ProductsSearchAssistantChrome.tr(BarcodeLogic.UNKNOWN_NAME_LABEL)) },
            shape = RoundedCornerShape(12.dp),
        )
        if (reporter == null) {
            MutedText(ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_UNAVAILABLE))
        } else {
            RfChip(ProductsSearchAssistantChrome.tr(BarcodeLogic.UNKNOWN_REPORT_BUTTON), selected = false) {
                if (state == "sending") return@RfChip // one report per tap, not one per double-tap
                state = "sending"
                scope.launch {
                    val outcome = reporter.report(
                        eg.rafeeq.app.products.ProductSheetLogic.ReportTarget(
                            code,
                            eg.rafeeq.app.products.ProductSheetLogic.reportName(name),
                        ),
                    )
                    state = when (outcome) {
                        ProductReporter.Outcome.Sent -> "sent"
                        ProductReporter.Outcome.Already -> "already"
                        ProductReporter.Outcome.SignIn -> "signin"
                        ProductReporter.Outcome.Limit -> "limit"
                        ProductReporter.Outcome.Failed -> "failed"
                    }
                }
            }
        }
        val message = when (state) {
            "sending" -> ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_SENDING)
            "sent" -> ProductsSearchAssistantChrome.tr("وصل البلاغ ومعاه الباركود، من غير أي بيانات عنك. شكراً إنك نبهتنا.")
            "already" -> ProductsSearchAssistantChrome.tr("الباركود ده مبلغ عنه قبل كده وهو في قايمة المراجعة.")
            "signin" -> ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_SIGNIN)
            "limit" -> ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_LIMIT)
            "failed" -> ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_FAILED)
            else -> null
        }
        message?.let { MutedText(it) }
    }
}

/**
 * Suggestion form, mirroring the web directory: name + (https source or a
 * valid barcode). Sending needs a signed-in verified account; the server
 * queues it pending in Radar and nothing publishes itself.
 */
@Composable
private fun ProductSuggestCard(services: AppServices) {
    var open by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("") }
    var gtin by rememberSaveable { mutableStateOf("") }
    var state by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val suggester = remember(services) {
        eg.rafeeq.app.products.HttpProductSuggester(services.http, services.auth)
    }
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        Text(
            ProductsSearchAssistantChrome.tr("اقترح منتج أو تصحيح"),
            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
            color = LocalRafeeq.current.brandText,
            modifier = Modifier
                .widthIn(min = FusionTokens.minTarget).heightIn(min = FusionTokens.minTarget)
                .clickable { open = !open }
                .padding(vertical = 4.dp).wrapContentHeight(Alignment.CenterVertically),
        )
        if (open) {
            RfCard {
                Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    MutedText(ProductsSearchAssistantChrome.tr("اقتراح للمراجعة، مش تعديل مباشر على سجل منشور. الفريق بيراجعه قبل أي نشر."))
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(100) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(ProductsSearchAssistantChrome.tr("اسم المنتج")) }, shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = source, onValueChange = { source = it.take(500) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(ProductsSearchAssistantChrome.tr("رابط المصدر (HTTPS)")) }, shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    OutlinedTextField(
                        value = gtin, onValueChange = { gtin = it.take(14) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(ProductsSearchAssistantChrome.tr("الباركود لو موجود")) }, shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    RfButton(
                        text = if (state == "sending") ProductsSearchAssistantChrome.tr("بيتبعت…") else ProductsSearchAssistantChrome.tr("ابعت للمراجعة"),
                        enabled = state != "sending",
                        onClick = {
                            val draft = eg.rafeeq.app.products.ProductSuggestLogic.Draft(name, source, gtin)
                            val problem = eg.rafeeq.app.products.ProductSuggestLogic.problem(draft)
                            if (problem != null) {
                                state = "problem:$problem"
                            } else {
                                state = "sending"
                                scope.launch {
                                    state = when (suggester.suggest(draft)) {
                                        eg.rafeeq.app.products.ProductSuggester.Outcome.Sent -> "sent"
                                        eg.rafeeq.app.products.ProductSuggester.Outcome.Already -> "already"
                                        eg.rafeeq.app.products.ProductSuggester.Outcome.SignIn -> "signin"
                                        eg.rafeeq.app.products.ProductSuggester.Outcome.Invalid -> "failed"
                                        eg.rafeeq.app.products.ProductSuggester.Outcome.Failed -> "failed"
                                    }
                                }
                            }
                        },
                    )
                    val message = when {
                        state == "sent" -> ProductsSearchAssistantChrome.tr("الاقتراح وصل لرادار للمراجعة. شكرًا إنك ساعدتنا.")
                        state == "already" -> ProductsSearchAssistantChrome.tr("الاقتراح ده متسجل النهارده وهو في قايمة المراجعة.")
                        state == "signin" -> ProductsSearchAssistantChrome.tr("سجّل الدخول بحساب ببريد مؤكد عشان تبعت الاقتراح.")
                        state == "failed" -> ProductsSearchAssistantChrome.tr("الاقتراح ما اتبعتش. اتأكد من الاتصال وحاول تاني.")
                        state.startsWith("problem:") -> state.removePrefix("problem:")
                        else -> null
                    }
                    message?.let { MutedText(it) }
                }
            }
        }
    }
}
