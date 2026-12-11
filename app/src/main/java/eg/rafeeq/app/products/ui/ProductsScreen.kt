package eg.rafeeq.app.products.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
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
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText

/**
 * «بدّل منتجك» directory — batch 1 data/directory, batch 2 sheet.
 *
 * Replaces the placeholder screen that said no verified catalogue ships:
 * the bundled pack (375 products) now loads through the data-packs floor.
 * Search covers name/English name/aliases/brand/parent and barcode digits;
 * classification and category chips filter; tapping a product opens the
 * full product sheet (batch 2) in place, back returns to the directory
 * with query/filters intact.
 * Batch 3 adds barcode scan/manual lookup: a found code opens the sheet,
 * an unknown valid code gets the honest no-verdict card with a
 * missing-barcode report on the same barcodeMisses contract.
 */
@Composable
fun ProductsScreen(services: AppServices, nav: Nav) {
    val context = LocalContext.current
    val products = remember { ProductCatalog.load(context) }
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
        ProductLogic.filter(products, query, classification, category)
    }
    val counts = remember(products) { ProductLogic.categoryCounts(products) }

    ScreenScaffold("بدّل منتجك", nav, scroll = false) {
        selected?.let { product ->
            ProductSheetContent(product, reporter) { selectedKey = null }
            return@ScreenScaffold
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = RafeeqSpacing.lg, top = RafeeqSpacing.md,
                end = RafeeqSpacing.lg, bottom = RafeeqSpacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
            item { ProductsBand(total = products.size) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    if (scanning) {
                        BarcodeScanner(
                            onCode = { code -> handleCode(code) },
                            onClose = { scanning = false },
                        )
                    } else {
                        RfChip(BarcodeLogic.SCAN_BUTTON, selected = false) {
                            scanning = true
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    ) {
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = { manualCode = it },
                            modifier = Modifier.weight(1f), singleLine = true,
                            label = { Text(BarcodeLogic.MANUAL_LABEL) },
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                            ),
                        )
                        RfChip(BarcodeLogic.MANUAL_BUTTON, selected = false) {
                            handleCode(manualCode)
                        }
                    }
                    lookupNote?.let { note -> MutedText(note) }
                    unknownCode?.let { code ->
                        UnknownBarcodeCard(code, reporter)
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("اسم المنتج أو العلامة أو الباركود") },
                    leadingIcon = {
                        Icon(painterResource(R.drawable.lucide_search), contentDescription = null)
                    },
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    RfChip("الكل", classification == ProductLogic.CLASS_ALL) {
                        classification = ProductLogic.CLASS_ALL
                    }
                    RfChip("مدرج", classification == ProductLogic.CLASS_LISTED) {
                        classification = ProductLogic.CLASS_LISTED
                    }
                    RfChip("تمت مراجعته", classification == ProductLogic.CLASS_REVIEWED) {
                        classification = ProductLogic.CLASS_REVIEWED
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    item {
                        RfChip("كل التصنيفات", category == ProductLogic.CATEGORY_ALL) {
                            category = ProductLogic.CATEGORY_ALL
                        }
                    }
                    items(counts, key = { it.first }) { (key, count) ->
                        RfChip(
                            "${ProductLogic.categoryLabel(key)} $count",
                            category == key,
                        ) { category = key }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "النتائج", fontSize = RafeeqType.title,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        results.size.toString(), fontSize = RafeeqType.caption,
                        color = LocalRafeeq.current.brandText, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (products.isEmpty()) {
                item {
                    EmptyProducts(
                        title = "الدليل مش قابل للقراءة دلوقتي",
                        body = "ده مش معناه إن مفيش منتجات. جرّب تفتح القسم تاني، ولو استمرت المشكلة حدّث التطبيق.",
                    )
                }
            } else if (results.isEmpty()) {
                item {
                    EmptyProducts(
                        title = "ملقيناش منتج مطابق",
                        body = "عدم الظهور في الدليل مش معناه إن المنتج مش مقاطعة — معناه إن معندناش معلومات كفاية عنه لسه. جرّب اسم تاني أو امسح الفلاتر.",
                    )
                }
            } else {
                itemsIndexed(
                    results,
                    key = { index, product ->
                        product.gtin ?: product.id ?: "${product.name}:$index"
                    },
                ) { _, product ->
                    ProductCard(product) { selectedKey = productKey(product) }
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = RafeeqSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                ) {
                    HorizontalDivider(color = LocalRafeeq.current.mutedText)
                    MutedText(
                        "التصنيف هنا نقل عن مصادر مذكورة لكل منتج، مش حكم من رفيق. " +
                            "عدم الظهور في الدليل مش معناه إن المنتج مش مقاطعة."
                    )
                }
            }
        }
    }

}

/** Stable selection key across rotation/process death. */
private fun productKey(product: Product): String =
    product.gtin ?: product.id ?: product.name


/** Designed band, same language as transport/home: Nile → teal, brass dotted route inside. */
@Composable
private fun ProductsBand(total: Int) {
    val p = LocalRafeeq.current
    val transition = rememberInfiniteTransition(label = "products-route")
    val progress by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "products-dot",
    )
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(p.nile, p.brand)))
            .padding(RafeeqSpacing.md),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Text(
                "بدّل منتجك", color = Color.White, fontWeight = FontWeight.ExtraBold,
                fontSize = RafeeqType.title,
                lineHeight = RafeeqType.lineHeight(RafeeqType.title),
            )
            Text(
                "ابحث بالاسم أو العلامة أو الباركود وراجع المصدر والبدائل",
                color = p.mint, fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            )
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val y = size.height / 2f
                val startX = size.width
                val endX = 0f
                var x = startX
                while (x > endX) {
                    drawLine(
                        color = p.brass, start = Offset(x, y),
                        end = Offset(maxOf(endX, x - 8f), y),
                        strokeWidth = 3f, cap = StrokeCap.Round,
                    )
                    x -= 16f
                }
                val dotX = startX + (endX - startX) * progress
                drawCircle(color = p.brass, radius = 6f, center = Offset(dotX, y))
            }
            Text(
                "$total منتج في الدليل", color = Color.White,
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ProductCard(product: Product, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    RfCard(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                product.name, fontSize = RafeeqType.body,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(RafeeqSpacing.sm))
            ProductVerdictBadge(product)
        }
        val meta = listOfNotNull(
            product.brand?.takeIf { it.isNotBlank() },
            ProductLogic.categoryLabel(product.category),
            product.origin?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (meta.isNotBlank()) MutedText(meta)
        product.gtin?.let { MutedText("باركود: $it") }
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
            tint = LocalRafeeq.current.brand, modifier = Modifier.size(28.dp),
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
            BarcodeLogic.UNKNOWN_TITLE, fontSize = RafeeqType.body,
            fontWeight = FontWeight.Bold,
        )
        MutedText("باركود: $code")
        MutedText(BarcodeLogic.UNKNOWN_BODY)
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(BarcodeLogic.UNKNOWN_NAME_LABEL) },
            shape = RoundedCornerShape(12.dp),
        )
        if (reporter == null) {
            MutedText(eg.rafeeq.app.products.ProductSheetLogic.REPORT_UNAVAILABLE)
        } else {
            RfChip(BarcodeLogic.UNKNOWN_REPORT_BUTTON, selected = false) {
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
            "sending" -> eg.rafeeq.app.products.ProductSheetLogic.REPORT_SENDING
            "sent" -> "وصل البلاغ ومعاه الباركود، من غير أي بيانات عنك. شكراً إنك نبهتنا."
            "already" -> "الباركود ده مبلغ عنه قبل كده وهو في قايمة المراجعة."
            "signin" -> eg.rafeeq.app.products.ProductSheetLogic.REPORT_SIGNIN
            "limit" -> eg.rafeeq.app.products.ProductSheetLogic.REPORT_LIMIT
            "failed" -> eg.rafeeq.app.products.ProductSheetLogic.REPORT_FAILED
            else -> null
        }
        message?.let { MutedText(it) }
    }
}
