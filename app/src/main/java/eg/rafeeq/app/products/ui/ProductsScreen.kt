@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.products.ui

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.products.ProductSheetLogic
import eg.rafeeq.app.ui.theme.mutedText

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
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
import eg.rafeeq.app.products.ProductBrandGrouping
import eg.rafeeq.app.products.ProductReporter
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.products.toScanFacts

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
fun ProductsScreen(services: AppServices, nav: Nav, startRoute: String? = null) {
    val context = LocalContext.current
    // First entry parses ~3.3MB / ~6,500 rows (seed + OFF merge): that
    // read/parse/merge runs on IO, never on Main. Null = still loading,
    // distinct from a genuinely empty catalogue, so counts never flash 0.
    // Re-entry hits the process cache inside load() and returns at once.
    var catalogRetry by remember { mutableStateOf(0) }
    val productsState by produceState<List<Product>?>(initialValue = null, context, catalogRetry) {
        value = null
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ProductCatalog.load(context.applicationContext)
        }
    }
    val products = productsState ?: emptyList()
    // نتيجة المسح اللي الشاشة بتعرضها؛ null = مفيش مسح مفتوح.
    // rememberSaveable, not remember (21 Dec review): a rotation dropped the result and left `scanning`
    // true, so the camera reopened on its own with nothing to show.
    var scanFacts by rememberSaveable(stateSaver = ScanFactsSaver) {
        mutableStateOf<eg.rafeeq.app.products.ScanFacts?>(null)
    }
    var query by rememberSaveable { mutableStateOf("") }
    var classification by rememberSaveable { mutableStateOf(ProductLogic.CLASS_ALL) }
    var category by rememberSaveable { mutableStateOf(ProductLogic.CATEGORY_ALL) }
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedBrandKey by rememberSaveable { mutableStateOf<String?>(null) }
    var categoriesOpen by rememberSaveable { mutableStateOf(false) }
    var scanning by rememberSaveable(startRoute) { mutableStateOf(startRoute == "scan") }
    var alternativesOnly by rememberSaveable(startRoute) { mutableStateOf(startRoute == "alternatives") }
    var manualCode by rememberSaveable { mutableStateOf("") }
    // Manual barcode entry starts collapsed behind its labelled chip in
    // the filter row (see the header below); a restored half-typed code
    // reopens it so the typed digits are never hidden from their owner.
    var manualOpen by rememberSaveable { mutableStateOf(manualCode.isNotEmpty()) }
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

    // The suggestion queue's backends: a barcode the directory cannot place is reported by itself, and the
    // counter lives on the server (see eg.rafeeq.app.suggestions). Same guard as the change-report backend above.
    val suggestions = remember(services, context) {
        eg.rafeeq.app.suggestions.SuggestionWiring.of(services, context)
    }

    fun handleCode(raw: String) {
        selectedKey = null
        val result = BarcodeLogic.lookup(products, raw)
        // شاشة نتيجة المسح (٢١ ديسمبر): نتيجة القراءة بتتحوّل Facts مرة واحدة وتتعرض في شاشتها —
        // بدل ما الكود الغلط أو غير المعروف يتكتب في سطر تحت الفاحص.
        scanFacts = result.toScanFacts(raw)
        when (result) {
            is BarcodeLogic.Lookup.Found -> {
                unknownCode = null
                lookupNote = null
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

    // One call, one predicate: the list, the chips and their numbers all come
    // from ProductLogic.matchesClassification (item 13). The old branch filtered
    // the remainder by hand here, so the chip could count a different set than
    // the list showed.
    // The all-products filter and its counts share the same search pass.
    // The number beside a filter is the size of the set that filter selects
    // under the current search and category (item 14: «الكل» printed the whole
    // catalogue while the search showed fewer). With no search this is the
    // catalogue: 211 + 164 + 6189 = 6564.
    // Filtering/sorting on Main dropped rapid input in actual build496; stale snapshots cannot display wrong results.
    // Keep the full catalogue for barcode lookup. This filter only narrows browsing and category counts.
    val candidates by produceState<List<Product>?>(null, products, alternativesOnly) {
        value = if (!alternativesOnly) products else {
            value = null
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                products.filter { ProductSheetLogic.verdictIsBoycott(it) && ProductLogic.guideAlternatives(it).isNotEmpty() }
            }
        }
    }
    val directory = if (alternativesOnly) candidates.orEmpty() else products
    data class DirectorySnapshot(val source: List<Product>, val query: String, val category: String,
        val brand: ProductBrandGrouping.Group?, val rows: List<Product>)
    val snapshot by produceState<DirectorySnapshot?>(null, directory, query, category) {
        value = null
        if (query.isNotBlank()) kotlinx.coroutines.delay(140)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val brand = if (query.isBlank()) null else ProductBrandGrouping.find(ProductBrandGrouping.groups(directory), query)
            val rows = if (brand == null) ProductBrandGrouping.productResults(directory, query, category)
                else ProductLogic.filter(brand.records, "", ProductLogic.CLASS_ALL, category)
            DirectorySnapshot(directory, query, category, brand, rows)
        }
    }
    val ready = snapshot?.takeIf { it.source === directory && it.query == query && it.category == category }
    val searching = ready == null || (alternativesOnly && candidates == null)
    val brandMatch = ready?.brand
    val countBase = ready?.rows.orEmpty()
    val results = remember(countBase, classification) {
        if (classification == ProductLogic.CLASS_ALL) countBase
        else countBase.filter { ProductLogic.matchesClassification(it, classification) }
    }
    // Keep the catalogue position when a product detail replaces the list.
    val directoryState = rememberLazyListState()
    val counts = remember(directory) { ProductLogic.categoryCounts(directory) }
    // Muse (21 Dec, answer 1): «مش مقاطعة» inside the «مش مقاطعة» filter says nothing the chip has not already
    // said, so the badge is drawn only where the verdict is not the filter itself — «الكل» and «باقي المنتجات».
    val showVerdict = classification != ProductLogic.CLASS_LISTED && classification != ProductLogic.CLASS_REVIEWED

    // bottomClearance = false: the LazyColumn's own 96dp contentPadding
    // below is the one FAB clearance. With the scaffold's ~102dp stacked
    // on it the list ended in a ~198dp void.
    val openFacts = scanFacts
    ScreenScaffold(
        // One name for one family (Ahmed, 17 Dec): the lane, the card and the banner all say «دليل المنتجات»;
        // this title carried a retired «… والبدائل» label that the live config already bans.
        ProductsSearchAssistantChrome.tr("دليل المنتجات"),
        nav,
        scroll = false,
        bottomClearance = false,
    ) {
        if (openFacts != null) {
            // Inside the scaffold, not before it (21 Dec review): returning above it dropped the bottom nav
            // and left the floating R on its old state, so the button sat over the result.
            androidx.activity.compose.BackHandler(onBack = { scanFacts = null })
            // Reopen through the same canonical lookup that produced the result.
            // A scanned EAN-13 may be stored as GTIN-14, and a rotation must not
            // strand the button on a different raw length.
            if (productsState == null) {
                LoadingState(ProductsSearchAssistantChrome.tr("بنجهّز المنتجات…"))
                return@ScreenScaffold
            }
            val currentLookup = BarcodeLogic.lookup(products, openFacts.code)
            val matchedProduct = (currentLookup as? BarcodeLogic.Lookup.Found)?.product
            eg.rafeeq.app.products.ui.ScanResultScreen(
                facts = currentLookup.toScanFacts(openFacts.code),
                product = matchedProduct,
                onBack = { scanFacts = null },
                onScanAgain = { scanFacts = null; scanning = true },
                onOpenProduct = matchedProduct?.let { product ->
                    { scanFacts = null; selectedKey = productKey(product) }
                },
                onReportMissing = (currentLookup as? BarcodeLogic.Lookup.Unknown)?.let { missing ->
                    { unknownCode = missing.code; scanFacts = null }
                },
                alternativeProduct = { name ->
                    val key = name.trim().lowercase()
                    products.firstOrNull { ProductLogic.productTitle(it).trim().lowercase() == key || it.name.trim().lowercase() == key }
                },
                onOpenAlternative = { alt -> scanFacts = null; selectedKey = productKey(alt) },
            )
            return@ScreenScaffold
        }
        if (productsState == null) {
            LoadingState(ProductsSearchAssistantChrome.tr("بنجهّز المنتجات…"))
            return@ScreenScaffold
        }
        selected?.let { product ->
            ProductSheetContent(product, reporter, { selectedKey = null }, suggestions)
            return@ScreenScaffold
        }
        val openBrand = brandMatch?.takeIf { it.key == selectedBrandKey }
        if (openBrand != null) {
            androidx.activity.compose.BackHandler { selectedBrandKey = null }
            BrandDetail(openBrand, { selectedBrandKey = null }) { selectedKey = productKey(it) }
            return@ScreenScaffold
        }
        LazyColumn(
            state = directoryState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // No horizontal padding here: ScreenScaffold already insets its
            // content by RafeeqSpacing.lg (16dp) on both sides, like every
            // other screen. Adding lg again made this directory 32dp each
            // side — visibly narrower than the rest of the app (screenshot
            // 95-directory-en, measured 96px margins vs 48px elsewhere).
            contentPadding = PaddingValues(
                top = RafeeqSpacing.sm,
                // 96dp was 68dp short of the FAB: EdgeClearance needs offset 84 +
                // touch 48 + gap 32 = 164 (Muse, 2026-12-19, item 9: «زرار عايم
                // فوق نص»). Same formula the rest of the app uses, not a new number.
                bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding(),
            ),
            // Directory entries include their own inset and divider.
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            item {
                // Compact header (screenshot review 2026-12-18: the first
                // product sat at the fold even after scan moved beside
                // search). Search + scan share one row, the counter is
                // ONE line, and the verdict chips and category chips
                // wrap in FlowRows so every filter is visible whole —
                // none clipped at an edge (lane B, 22 Dec). The
                // verdict counts ride on the chips themselves
                // (listed + reviewed + remainder = the «الكل» chip), so
                // the counts still add up in the open. The remainder
                // chip is «باقي المنتجات» — a plain remainder, never an
                // uncertain verdict and never a clean bill (Ahmed,
                // relayed 2026-12-19); those products stay visible and
                // searchable under «الكل» exactly as before. Manual barcode entry is its labelled chip in
                // the same row: tapping it expands the same field +
                // button under the row, so no function is removed — it
                // just stops costing ~64dp before the first product for
                // everyone who never types a code (search itself
                // already matches barcode digits).
                // Every number below is ProductLogic.countFor over the same
                // base the list is drawn from, so chip == filter == number.
                val allCount = countBase.size
                val listedCount = ProductLogic.countFor(countBase, ProductLogic.CLASS_LISTED)
                val reviewedCount = ProductLogic.countFor(countBase, ProductLogic.CLASS_REVIEWED)
                val remainderCount = ProductLogic.countFor(countBase, CLASS_UNCLASSIFIED)
                Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    if (alternativesOnly) {
                        RfChip(if (services.settings.lang == "en") "With alternatives · Show all" else "ليها بدائل · اعرض الكل", true) {
                            alternativesOnly = false
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            if (lookupNote != null || unknownCode != null) {
                                lookupNote = null
                                unknownCode = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text(
                                // Short enough to sit whole inside the field at 320dp
                                // (the old «دوّر باسم المنتج أو العلامة التجارية» clipped
                                // to an ellipsis there and at 130% font): 22 Arabic
                                // characters at body 15sp measure ~150dp against the
                                // ~220dp the field leaves between its icon and edge.
                                ProductsSearchAssistantChrome.tr(
                                    "دوّر على منتج أو براند"
                                ),
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(
                                    RafeeqType.body
                                ),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painterResource(R.drawable.rf_search),
                                contentDescription = null,
                            )
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                eg.rafeeq.app.ui.kit.RfAction(
                                    text = ProductsSearchAssistantChrome.tr("مسح"),
                                    onClick = {
                                        query = ""
                                        lookupNote = null
                                        unknownCode = null
                                    },
                                    family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true,
                                )
                            }
                        } else {
                            null
                        },
                        shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                        ),colors = eg.rafeeq.app.ui.kit.rfFieldColors())

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            RafeeqSpacing.sm
                        ),
                    ) {
                        Text(
                            if (brandMatch != null && results.isNotEmpty()) ProductsSearchAssistantChrome.tr("براند واحد")
                            else ProductsSearchAssistantChrome.tr("{n} نتيجة", mapOf("n" to if (searching) "…" else results.size)),
                            fontSize = RafeeqType.caption,
                            lineHeight = RafeeqType.lineHeight(
                                RafeeqType.caption
                            ),
                            color = LocalRafeeq.current.mutedText,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )

                        if (!scanning) {
                            RfChip(
                                ProductsSearchAssistantChrome.tr(
                                    BarcodeLogic.SCAN_BUTTON
                                ),
                                selected = false,
                            ) {
                                lookupNote = null
                                unknownCode = null
                                scanning = true
                            }
                        }
                    }

                    if (scanning) {
                        BarcodeScanner(
                            onCode = { code -> handleCode(code) },
                            onClose = { scanning = false },
                            onManualEntry = { scanning = false; manualOpen = true },
                        )
                    }
                    // The four chips that split the total are a wrapped row, not a scrolling one (Ahmed, 22 Dec,
                    // from his video: «الكل 6669 · مقاطعة 1377 · مش مقاطعة 3689» - 1377 + 3689 is 5066, and the
                    // 1603 that were missing are «باقي المنتجات», the fourth chip that sat off the right edge of
                    // the scrolling row). Nothing was wrong with the arithmetic; the sum was just not on screen.
                    // These four wrap, so the four numbers are always visible together and always add up.
                    if (searching) MutedText(ProductsSearchAssistantChrome.tr("بنبحث في الدليل…"))
                    else FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    ) {
                        RfChip(
                            ProductsSearchAssistantChrome.tr("الكل {count}", mapOf("count" to allCount)),
                            classification == ProductLogic.CLASS_ALL,
                        ) { classification = ProductLogic.CLASS_ALL }
                        RfChip(
                            ProductsSearchAssistantChrome.tr("مقاطعة {count}", mapOf("count" to listedCount)),
                            classification == ProductLogic.CLASS_LISTED,
                        ) { classification = ProductLogic.CLASS_LISTED }
                        RfChip(
                            ProductsSearchAssistantChrome.tr("مش مقاطعة {count}", mapOf("count" to reviewedCount)),
                            classification == ProductLogic.CLASS_REVIEWED,
                        ) { classification = ProductLogic.CLASS_REVIEWED }
                        RfChip(
                            ProductsSearchAssistantChrome.tr(
                                "باقي المنتجات {count}",
                                mapOf("count" to remainderCount),
                            ),
                            classification == CLASS_UNCLASSIFIED,
                        ) { classification = CLASS_UNCLASSIFIED }
                    }
                    // The category chips wrap the same way (lane B, 22 Dec): in the scrolling row the
                    // last categories sat clipped at the edge behind a fade, so a filter a person
                    // could not see read as a filter that does not exist. Wrapped, every category is
                    // on screen whole; the manual-entry chip leads the row as before, with no divider
                    // boxes between groups.
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    ) {
                        RfChip(
                            ProductsSearchAssistantChrome.tr(BarcodeLogic.MANUAL_LABEL),
                            selected = manualOpen,
                        ) { manualOpen = !manualOpen }
                        val categoryName = if (category == ProductLogic.CATEGORY_ALL) ProductsSearchAssistantChrome.tr("كل التصنيفات")
                            else ProductsSearchAssistantChrome.tr(ProductLogic.categoryLabel(category))
                        RfChip(ProductsSearchAssistantChrome.tr("التصنيف: {name}", mapOf("name" to categoryName)), categoriesOpen) {
                            categoriesOpen = !categoriesOpen
                        }
                    }
                    if (categoriesOpen) FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                    ) {
                        RfChip(ProductsSearchAssistantChrome.tr("كل التصنيفات"), category == ProductLogic.CATEGORY_ALL) {
                            category = ProductLogic.CATEGORY_ALL; categoriesOpen = false
                        }
                        counts.forEach { (key, count) ->
                            RfChip(ProductsSearchAssistantChrome.tr(ProductLogic.categoryLabel(key)), category == key) {
                                category = key; categoriesOpen = false
                            }
                        }
                    }
                    // The manual-barcode field used to appear in one frame (21 Dec): it now expands from
                    // the top. Focus and the keyboard are untouched — the field is composed the moment the
                    // flag flips, exactly as before; only the reveal is animated.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = manualOpen,
                        enter = androidx.compose.animation.expandVertically(
                            animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE),
                            expandFrom = Alignment.Top,
                        ) + androidx.compose.animation.fadeIn(
                            animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE),
                        ),
                        exit = androidx.compose.animation.shrinkVertically(
                            animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE),
                            shrinkTowards = Alignment.Top,
                        ) + androidx.compose.animation.fadeOut(
                            animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE),
                        ),
                    ) {
                        // Field and button share one height, at least the
                        // field's natural 56dp (IntrinsicSize.Min lets the
                        // taller child set the row, both fill it), exactly
                        // as when this row was always visible.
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
                                shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                ),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                            RfButton(
                                text = ProductsSearchAssistantChrome.tr(BarcodeLogic.MANUAL_BUTTON),
                                modifier = Modifier.fillMaxHeight(),
                                onClick = { handleCode(manualCode) },
                            )
                        }
                    }
                    lookupNote?.let { note -> MutedText(ProductsSearchAssistantChrome.tr(note)) }
                    unknownCode?.let { code ->
                        UnknownBarcodeCard(code, reporter, suggestions)
                    }
                }
            }
            if (searching) {
                item { LoadingState(ProductsSearchAssistantChrome.tr("بنبحث في الدليل…")) }
            } else if (products.isEmpty()) {
                item {
                    // The kit's empty state, not a private one (21 Dec): one shape for "nothing here".
                    EmptyProducts(
                        title = ProductsSearchAssistantChrome.tr("الدليل مش قابل للقراءة دلوقتي"),
                        body = ProductsSearchAssistantChrome.tr("ده مش معناه إن مفيش منتجات. جرّب تفتح القسم تاني، ولو استمرت المشكلة حدّث التطبيق."),
                        actionLabel = ProductsSearchAssistantChrome.tr("حاول تاني"),
                        onAction = { catalogRetry++ },
                    )
                }
            } else if (results.isEmpty()) {
                item {
                    EmptyProducts(
                        title = ProductsSearchAssistantChrome.tr("ملقيناش منتج مطابق"),
                        // No hedge, and what is missing is named instead (main, 20 Dec): the empty result is «we have no
                        // information yet», not a verdict either way.
                        body = ProductsSearchAssistantChrome.tr("معندناش معلومات كفاية عن المنتج ده لسه. جرّب اسم تاني أو امسح الفلاتر."),
                        actionLabel = ProductsSearchAssistantChrome.tr("امسح البحث والفلاتر"),
                        onAction = { query = ""; classification = ProductLogic.CLASS_ALL; category = ProductLogic.CATEGORY_ALL; alternativesOnly = false },
                    )
                }
            } else if (brandMatch != null) {
                item(key = "brand:" + brandMatch.key) {
                    BrandResultRow(brandMatch) { selectedBrandKey = brandMatch.key }
                }
            } else if (query.isBlank() && category == ProductLogic.CATEGORY_ALL) {
                // Browsing: one clear section per category, in display order
                // (filter() already sorted category → verdict → name).
                val groups = results.groupBy { ProductLogic.normaliseCategory(it.category) }
                groups.forEach { (key, group) ->
                    item(key = "header:$key") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ProductsSearchAssistantChrome.tr(ProductLogic.categoryLabel(key)),
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                fontWeight = FontWeight.Bold,
                                color = LocalRafeeq.current.brandText,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                    itemsIndexed(
                        group,
                        key = { index, product -> "$key:${productKey(product)}:$index" },
                    ) { _, product ->
                        ProductCard(product, showVerdict) { selectedKey = productKey(product) }
                    }
                }
            } else {
                itemsIndexed(
                    results,
                    key = { index, product -> "${productKey(product)}:$index" },
                ) { _, product ->
                    ProductCard(product, showVerdict) { selectedKey = productKey(product) }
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
 * line, and — only when a settled verdict exists — the verdict badge under the
 * name: «مقاطعة» in solid red, or «مش في قائمة المقاطعة» in green. A product
 * with no settled verdict shows NO badge (Ahmed, relayed 2026-12-19: yes/no
 * with source, «غير مؤكد» forbidden) and stays in the list and search as-is.
 * The barcode lives on the sheet, not cluttering every card.
 *
 * Fusion measurements: the card surface (RfCard, the app radius), the
 * 48dp / radius-12 logo slot, a >=65dp row, 12dp gaps. [ProductImage]'s own tile
 * already switches to dark Nile for light artwork, so no second white slot.
 *
 * The verdict badge sits on the name's own line, flush at the row's start — the left in Arabic (Ahmed, 20 Dec, then
 * Muse's choice «(أ) على نفس سطر الاسم شمالًا», 21 Dec). It is not a column of its own and not a second line, so the
 * row keeps the height it had before the badge moved.
 */
@Composable
private fun BrandResultRow(group: ProductBrandGrouping.Group, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    eg.rafeeq.app.ui.fusion.DirectoryEntry(onClick = onClick) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            // The brand's real existing asset only; no barcode photo is promoted to brand artwork.
            ProductImage(group.records.first().copy(name = group.name, brand = group.name, gtin = null, imageUrl = group.logo), size = 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                Text(group.name, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.brandText)
                MutedText(ProductsSearchAssistantChrome.tr("{count} منتج في الدليل", mapOf("count" to group.products.size)))
                BrandEvidence(group)
                MutedText(ProductsSearchAssistantChrome.tr("اعرض منتجات البراند ومصادرها"))
            }
        }
    }
}

@Composable
private fun BrandEvidence(group: ProductBrandGrouping.Group) {
    val verdict = group.explicitVerdict
    if (verdict != null) {
        ProductVerdictBadge(verdict)
        MutedText(ProductsSearchAssistantChrome.tr("تصنيف البراند مسجّل بمصدر؛ افتح سجل العلامة"))
    } else {
        MutedText(ProductsSearchAssistantChrome.tr(
            if (group.listed > 0 && group.reviewed > 0) "تصنيفات المنتجات مختلفة؛ مفيش حكم موحد للبراند"
            else "مفيش حكم موحد متحقق للبراند"
        ))
    }
    val detail = ProductsSearchAssistantChrome.tr("منتجات مقاطعة: {yes} · مش مقاطعة: {no} · بدون تصنيف: {unknown}",
        mapOf("yes" to group.listed, "no" to group.reviewed, "unknown" to group.unclassified))
    MutedText(detail)
}

@Composable
private fun BrandDetail(group: ProductBrandGrouping.Group, onBack: () -> Unit, onProduct: (Product) -> Unit) {
    var query by rememberSaveable(group.key) { mutableStateOf("") }
    var classification by rememberSaveable(group.key) { mutableStateOf(ProductLogic.CLASS_ALL) }
    val members = remember(group, query, classification) { ProductBrandGrouping.members(group, query, classification) }
    val items = members.filter { it.identity != "brand" }
    val brandRecords = members.filter { it.identity == "brand" }
    LazyColumn(modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        contentPadding = PaddingValues(top = RafeeqSpacing.sm, bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                RfButton(ProductsSearchAssistantChrome.tr("رجوع للبحث"), onBack)
                Text(group.name, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = LocalRafeeq.current.brandText)
                MutedText(ProductsSearchAssistantChrome.tr("{count} منتج في الدليل", mapOf("count" to group.products.size)))
                BrandEvidence(group)
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(ProductsSearchAssistantChrome.tr("ابحث في منتجات البراند")) },
                    colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    listOf(ProductLogic.CLASS_ALL to "الكل", ProductLogic.CLASS_LISTED to "مقاطعة",
                        ProductLogic.CLASS_REVIEWED to "مش مقاطعة", CLASS_UNCLASSIFIED to "باقي المنتجات").forEach { (key, label) ->
                        RfChip(ProductsSearchAssistantChrome.tr(label), classification == key) { classification = key }
                    }
                }
                MutedText(ProductsSearchAssistantChrome.tr("كل منتج بحكمه ومصدره؛ حكم براند مش بيتنقل لمنتجاته تلقائيًا."))
            }
        }
        if (items.isEmpty() && brandRecords.isEmpty()) item {
            EmptyProducts(ProductsSearchAssistantChrome.tr("ملقيناش منتج مطابق"),
                ProductsSearchAssistantChrome.tr("معندناش معلومات كفاية عن المنتج ده لسه. جرّب اسم تاني أو امسح الفلاتر."),
                ProductsSearchAssistantChrome.tr("امسح البحث والفلاتر")) { query = ""; classification = ProductLogic.CLASS_ALL }
        }
        if (brandRecords.isNotEmpty()) {
            item { Text(ProductsSearchAssistantChrome.tr("سجلات العلامة التجارية"), fontWeight = FontWeight.Bold) }
            itemsIndexed(brandRecords, key = { index, record -> "record:" + productKey(record) + ":" + index }) { _, record ->
                ProductCard(record, true) { onProduct(record) }
            }
        }
        itemsIndexed(items, key = { index, product -> "member:" + productKey(product) + ":" + index }) { _, product ->
            ProductCard(product, true) { onProduct(product) }
        }
    }
}

@Composable
private fun ProductCard(
    product: Product,
    showVerdict: Boolean,
    onClick: () -> Unit,
) {
    val subtitle = remember(product) {
        ProductLogic.guideSubtitle(product)
    }

    val alternatives = remember(product) {
        if (ProductSheetLogic.verdictIsBoycott(product)) {
            ProductLogic.guideAlternatives(product)
        } else {
            emptyList()
        }
    }

    eg.rafeeq.app.ui.fusion.DirectoryEntry(onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = FusionTokens.rowMinHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.md
                ),
            ) {
                ProductImage(
                    product,
                    size = 64.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(
                        RafeeqSpacing.xs
                    ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            RafeeqSpacing.xs
                        ),
                    ) {
                        Text(
                            text = ProductLogic.productTitle(product),
                            fontSize = RafeeqType.body,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = RafeeqType.lineHeight(
                                RafeeqType.body
                            ),
                            modifier = Modifier.weight(1f),
                        )

                        if (showVerdict) {
                            ProductVerdictBadge(product)
                        }
                    }

                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            fontSize = RafeeqType.caption,
                            lineHeight = RafeeqType.lineHeight(
                                RafeeqType.caption
                            ),
                            color = LocalRafeeq.current.mutedText,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (alternatives.isNotEmpty()) {
                ProductCardAlternatives(alternatives)
            }
        }
    }
}

@Composable
private fun ProductCardAlternatives(
    layers: List<ProductLogic.AlternativesLayer>,
) {
    val p = LocalRafeeq.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(p.mutedText.copy(alpha = 0.20f)),
        )

        layers.forEach { layer ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.xs
                ),
            ) {
                Text(
                    text = ProductsSearchAssistantChrome.tr(layer.label),
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(
                        RafeeqType.caption
                    ),
                    fontWeight = FontWeight.Bold,
                    color = p.brandText,
                )

                Text(
                    text = layer.items.joinToString(" · ") {
                        ProductLogic.displayName(it.name).trim()
                    },
                    fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(
                        RafeeqType.body
                    ),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun EmptyProducts(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = RafeeqSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.rf_search), contentDescription = null,
            // brandText, not brand: brand is a palette field (no import
            // needed), but on the night background it measures ~3.2:1;
            // brandText is the same hue at readable strength both themes.
            tint = LocalRafeeq.current.brandText, modifier = Modifier.size(24.dp),
        )
        Text(title, fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
        MutedText(body)
        RfButton(actionLabel, onClick = onAction)
    }
}

/**
 * Unknown valid barcode: honest no-verdict card + missing-barcode report
 * on the batch-2 barcodeMisses contract (create-only, real account,
 * 5/day device cap shared with change reports).
 */
@Composable
private fun UnknownBarcodeCard(
    code: String,
    reporter: ProductReporter?,
    suggestions: eg.rafeeq.app.suggestions.SuggestionWiring? = null,
) {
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
            shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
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
            "sent" -> ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_SENT)
            "already" -> ProductsSearchAssistantChrome.tr("الباركود ده مبلغ عنه قبل كده وهو في قائمة المراجعة.")
            "signin" -> ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_SIGNIN)
            "limit" -> ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_LIMIT)
            "failed" -> ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_FAILED)
            else -> null
        }
        message?.let { MutedText(it) }
        // The report the person did not ask for: one quiet line, and only when it landed.
        suggestions?.let {
            eg.rafeeq.app.suggestions.ui.UnknownBarcodeAutoReport(
                code = code,
                sender = it.barcodeSender,
                store = it.sentCodes,
                appVersion = eg.rafeeq.app.BuildConfig.VERSION_NAME,
            )
        }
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
    var state by remember { mutableStateOf("") }
    var reviewIntent by rememberSaveable { mutableStateOf("unsure") }
    var alternativeTo by rememberSaveable { mutableStateOf("") }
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
                    MutedText(ProductsSearchAssistantChrome.tr("نوع طلب المراجعة"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        eg.rafeeq.app.products.ProductReviewIntent.labels.forEach { (key, label) ->
                            RfChip(ProductsSearchAssistantChrome.tr(label), selected = reviewIntent == key) {
                                if (state != "sending") { reviewIntent = key; state = "" }
                            }
                        }
                    }
                    if (reviewIntent == "alternative") OutlinedTextField(
                        value = alternativeTo, onValueChange = { alternativeTo = it.take(eg.rafeeq.app.products.ProductReviewIntent.ALTERNATIVE_MAX) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(ProductsSearchAssistantChrome.tr("بديل عن أي منتج؟")) },
                        shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                        colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
                    )
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(100) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(ProductsSearchAssistantChrome.tr("اسم المنتج")) }, shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    OutlinedTextField(
                        value = source, onValueChange = { source = it.take(500) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(ProductsSearchAssistantChrome.tr("رابط المصدر (HTTPS)")) }, shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    OutlinedTextField(
                        value = gtin, onValueChange = { gtin = it.take(14) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(ProductsSearchAssistantChrome.tr("الباركود لو موجود")) }, shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    RfButton(
                        text = if (state == "sending") ProductsSearchAssistantChrome.tr("بيتبعت…") else ProductsSearchAssistantChrome.tr("ابعت للمراجعة"),
                        enabled = state != "sending",
                        onClick = {
                            val draft = eg.rafeeq.app.products.ProductSuggestLogic.Draft(name, source, gtin, reviewIntent = reviewIntent, alternativeTo = alternativeTo)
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
                        state == "sent" -> ProductsSearchAssistantChrome.tr("الاقتراح وصل للمراجعة. شكرًا إنك ساعدتنا.")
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

/**
 * [ScanFacts] across a rotation (21 Dec review). A list saver, because the class is a plain data class and
 * every field is a String, Boolean or list of String — nothing here needs a Parcelable.
 *
 * Every read is a safe cast with a length check: a bundle written by an older build must degrade to "no
 * result" instead of throwing ClassCastException or IndexOutOfBounds in a restored activity.
 */
private val ScanFactsSaver: androidx.compose.runtime.saveable.Saver<eg.rafeeq.app.products.ScanFacts?, Any> =
    androidx.compose.runtime.saveable.listSaver(
        save = { facts ->
            if (facts == null) emptyList<Any?>() else listOf(
                facts.code, facts.productName, facts.productNameEn, facts.brand, facts.category,
                facts.listed, facts.source, facts.verifiedAt, facts.verdictBasis, facts.sourceStatus,
                facts.reason, facts.campaign, facts.campaignSource, facts.alternatives, facts.invalidReason,
            )
        },
        restore = { raw ->
            val v = raw as? List<*> ?: return@listSaver null
            if (v.size < 15) return@listSaver null
            val code = v[0] as? String ?: return@listSaver null
            eg.rafeeq.app.products.ScanFacts(
                code = code,
                productName = v[1] as? String,
                productNameEn = v[2] as? String,
                brand = v[3] as? String,
                category = v[4] as? String,
                listed = v[5] as? Boolean,
                source = v[6] as? String,
                verifiedAt = v[7] as? String,
                verdictBasis = v[8] as? String,
                sourceStatus = v[9] as? String,
                reason = v[10] as? String,
                campaign = v[11] as? String,
                campaignSource = v[12] as? String,
                alternatives = (v[13] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                invalidReason = v[14] as? String,
            )
        },
    )
