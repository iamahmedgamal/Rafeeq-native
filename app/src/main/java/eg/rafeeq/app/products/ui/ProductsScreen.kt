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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import eg.rafeeq.app.products.Product
import eg.rafeeq.app.products.ProductCatalog
import eg.rafeeq.app.products.ProductLogic
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText

/**
 * «بدّل منتجك» directory — batch 1 (data + directory).
 *
 * Replaces the placeholder screen that said no verified catalogue ships:
 * the bundled pack (375 products) now loads through the data-packs floor.
 * Search covers name/English name/aliases/brand/parent and barcode digits;
 * classification and category chips filter; tapping a product opens an
 * honest summary until the full product sheet lands in batch 2.
 * Local suggestions/barcode-note UI from the placeholder is superseded by
 * the catalogue; missing-barcode reporting returns in batch 4.
 */
@Composable
fun ProductsScreen(services: AppServices, nav: Nav) {
    val context = LocalContext.current
    val products = remember { ProductCatalog.load(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var classification by rememberSaveable { mutableStateOf(ProductLogic.CLASS_ALL) }
    var category by rememberSaveable { mutableStateOf(ProductLogic.CATEGORY_ALL) }
    var selected by remember { mutableStateOf<Product?>(null) }

    val results = remember(products, query, classification, category) {
        ProductLogic.filter(products, query, classification, category)
    }
    val counts = remember(products) { ProductLogic.categoryCounts(products) }

    ScreenScaffold("بدّل منتجك", nav, scroll = false) {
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
                    ProductCard(product) { selected = product }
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

    selected?.let { product ->
        ProductSummaryDialog(product) { selected = null }
    }
}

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
            VerdictBadge(product)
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
private fun VerdictBadge(product: Product) {
    val p = LocalRafeeq.current
    val listed = product.classification == ProductLogic.CLASS_LISTED
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (listed) p.goldSurface else p.selectedFill)
            .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
    ) {
        Text(
            if (listed) "مدرج" else "تمت مراجعته",
            fontSize = RafeeqType.caption, fontWeight = FontWeight.ExtraBold,
            color = if (listed) p.goldText else p.selectedText,
            maxLines = 1, softWrap = false,
        )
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
 * Batch-1 summary on tap. The full product sheet (campaign, source links,
 * rights checklist) is batch 2; this shows only what the directory already
 * knows, with the two alternatives layers under their distinct labels.
 */
@Composable
private fun ProductSummaryDialog(product: Product, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(product.name, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MutedText(ProductLogic.categoryLabel(product.category))
                    VerdictBadge(product)
                }
                product.brand?.let { MutedText("العلامة: $it") }
                product.parent?.let { MutedText("الشركة الأم: $it") }
                product.origin?.let { MutedText("المنشأ: $it") }
                product.verifiedAt?.let { MutedText("آخر مراجعة: $it") }
                ProductLogic.alternativesLayers(product).forEach { layer ->
                    Text(
                        layer.label, fontSize = RafeeqType.caption,
                        fontWeight = FontWeight.ExtraBold,
                        color = LocalRafeeq.current.brandText,
                    )
                    layer.items.forEach { alternative ->
                        MutedText("• ${alternative.name}")
                    }
                }
                MutedText("صفحة المنتج الكاملة بالمصادر والحملة جاية في الدفعة اللي بعدها.")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("تمام") }
        },
    )
}
