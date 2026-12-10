package eg.rafeeq.app.products.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.products.ProductDirectory
import eg.rafeeq.app.products.ProductSuggestion
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText

@Composable
fun ProductsScreen(services: AppServices, nav: Nav) {
    val p = LocalRafeeq.current
    var query by rememberSaveable { mutableStateOf("") }
    var barcode by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var showForm by rememberSaveable { mutableStateOf(false) }
    var savedMessage by rememberSaveable { mutableStateOf<String?>(null) }
    // A stored list that will not parse is not an empty list: «لسه مفيش اقتراحات» would be a claim about a list the
    // app never read.
    val productState = remember { ProductDirectory.decodeState(services.store.get(ProductDirectory.STORE_KEY)) }
    var suggestions by remember { mutableStateOf(eg.rafeeq.app.storage.StoredRead.valueOrEmpty(productState)) }
    val productsUnreadable = productState is eg.rafeeq.app.storage.Stored.Broken
    val matches = remember(query, suggestions) {
        val q = query.trim()
        if (q.isBlank()) suggestions else suggestions.filter {
            it.name.contains(q, true) || it.brand.contains(q, true) || it.barcode.contains(ProductDirectory.normaliseBarcode(q))
        }
    }
    val code = ProductDirectory.normaliseBarcode(barcode)
    val validCode = code.isNotEmpty() && ProductDirectory.isValidGtin(code)

    // The screen's own title row is the shared ScreenScaffold header now
    // («دليل المنتجات», back, home logo); the list owns the scrolling (scroll = false).
    ScreenScaffold("دليل المنتجات", nav, scroll = false) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = RafeeqSpacing.lg, top = RafeeqSpacing.md, end = RafeeqSpacing.lg, bottom = RafeeqSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("اسم المنتج أو الشركة أو الباركود") },
                    leadingIcon = { Icon(painterResource(R.drawable.lucide_search), contentDescription = null) },
                    shape = RoundedCornerShape(12.dp)
                )
            }
            item {
                Column(Modifier.fillMaxWidth().background(p.cardSurface, RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.lucide_package_search), contentDescription = null, tint = p.brand)
                        Spacer(Modifier.width(8.dp))
                        Text("فحص رقم الباركود", fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
                    }
                    OutlinedTextField(
                        value = barcode, onValueChange = { barcode = it.filter(Char::isDigit).take(14) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("اكتب الرقم الموجود تحت الخطوط") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = { Text(if (barcode.isBlank()) "الأرقام فقط، من غير مسافات" else if (validCode) "صيغة الرقم سليمة؛ ده مش معناه إن المنتج اتعرّف." else "راجع الرقم؛ الطول أو رقم التحقق مش مطابق.") },
                        isError = barcode.isNotBlank() && !validCode
                    )
                    if (validCode) {
                        Text("مفيش قاعدة منتجات موثّقة مضمّنة في النسخة دي لحد دلوقتي.", fontSize = RafeeqType.caption, color = p.onCardText)
                        Text("تقدر تسجل اقتراح بالمنتج، وهيتحفظ على جهازك للمراجعة لاحقًا.", fontSize = RafeeqType.caption, color = p.mutedText)
                        Text("إضافة المنتج", color = p.brandText, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showForm = true }.padding(vertical = 4.dp))
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("اقتراحات محفوظة على جهازك", fontSize = RafeeqType.title, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.weight(1f))
                    Text(matches.size.toString(), fontSize = RafeeqType.caption, color = p.brandText, fontWeight = FontWeight.Bold)
                }
            }
            if (matches.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(R.drawable.lucide_search), contentDescription = null, tint = p.brand, modifier = Modifier.size(28.dp))
                        Text(
                            if (query.isNotBlank()) "ملقيناش اقتراح مطابق"
                            else if (productsUnreadable) "اقتراحاتك المحفوظة على الجهاز مش قابلة للقراءة. ده مش معناه إن مفيش اقتراحات."
                            else "لسه مفيش اقتراحات",
                            fontWeight = FontWeight.Bold
                        )
                        MutedText(if (query.isBlank()) "دليل المنتجات الموثّق مش متاح في النسخة دي. تقدر تحفظ اقتراح من غير ما نعرض تصنيف غير مؤكد." else "جرّب اسم تاني أو امسح البحث.")
                        if (query.isNotBlank()) Text("مسح البحث", color = p.brandText, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { query = "" }.padding(8.dp))
                    }
                }
            } else {
                items(matches, key = { "${it.name}:${it.createdAt}" }) { item ->
                    Column(Modifier.fillMaxWidth().background(p.cardSurface, RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp)).padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.name, fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
                        if (item.brand.isNotBlank()) MutedText(item.brand)
                        if (item.barcode.isNotBlank()) MutedText("باركود: ${item.barcode}")
                        if (item.note.isNotBlank()) MutedText(item.note)
                        Text("اقتراح محلي — مش تصنيف رسمي", fontSize = RafeeqType.caption, color = p.goldText)
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HorizontalDivider(color = p.dividerLine)
                    Text("رفيق مش بيحكم على المنتج من الباركود أو بلد التسجيل. أي تصنيف محتاج مصدر واضح ومراجعة.", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                }
            }
        }

        if (showForm) {
            AlertDialog(
                onDismissRequest = { showForm = false },
                title = { Text("اقتراح منتج") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(name, { name = it.take(80) }, label = { Text("اسم المنتج") }, singleLine = true)
                        OutlinedTextField(brand, { brand = it.take(60) }, label = { Text("الشركة أو العلامة (اختياري)") }, singleLine = true)
                        OutlinedTextField(barcode, { barcode = it.filter(Char::isDigit).take(14) }, label = { Text("الباركود (اختياري)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(note, { note = it.take(240) }, label = { Text("ملاحظة أو مصدر (اختياري)") }, minLines = 2)
                        Text("الاقتراح هيتحفظ على جهازك بس، ومش هيتبعت لأي جهة.", fontSize = RafeeqType.caption, color = p.mutedText)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val clean = ProductDirectory.cleanSuggestion(name, brand, barcode, note)
                        if (clean != null) {
                            suggestions = ProductDirectory.add(suggestions, clean, services.clock().toEpochMilli())
                            services.store.set(ProductDirectory.STORE_KEY, ProductDirectory.encode(suggestions))
                            savedMessage = "اتحفظ الاقتراح على جهازك."
                            showForm = false; name = ""; brand = ""; note = ""
                        } else savedMessage = "اكتب اسم منتج صحيح، وراجع رقم الباركود لو ضفته."
                    }) { Text("حفظ") }
                },
                dismissButton = { TextButton(onClick = { showForm = false }) { Text("إلغاء") } }
            )
        }
        savedMessage?.let { message ->
            AlertDialog(onDismissRequest = { savedMessage = null }, confirmButton = { TextButton(onClick = { savedMessage = null }) { Text("تمام") } }, text = { Text(message) })
        }
    }
}
