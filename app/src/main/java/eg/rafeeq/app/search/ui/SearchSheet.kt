package eg.rafeeq.app.search.ui

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eg.rafeeq.app.search.SearchIndex
import eg.rafeeq.app.search.SearchAliases
import eg.rafeeq.app.search.SearchItem
import eg.rafeeq.app.search.SearchItems
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText

/**
 * The home search box, one screen over everything the app holds on the phone: services, metro and train stations,
 * schools and the surahs. Results are grouped, a group with nothing in it is not drawn at all, and a query that finds
 * nothing says so in one plain Arabic line and offers the nearest things instead of an empty list.
 *
 * Tapping a result opens the lane it belongs to through [onOpen] and closes the sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchSheet(context: Context, onOpen: (String) -> Unit, onClose: () -> Unit, disabled: Set<String> = emptySet()) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) Color.White else p.ink
    val sub = if (dark) Color(0xFFC4D6D2) else Color(0xFF2E4449)
    var q by rememberSaveable { mutableStateOf("") } // rotation/process death must not eat the typed query
    var items by remember(context, disabled) { mutableStateOf<List<SearchItem>?>(null) }
    LaunchedEffect(context, disabled) {
        items = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            // A broken index is the «الدليل مش متاح» state below, never a crash.
            runCatching { SearchItems.build(context) }.getOrDefault(emptyList())
                // «service:<id>» belongs to the «services» section for the
                // disabled check; every other target names its section first.
                .filterNot { (if (it.target.startsWith("service:")) "services" else it.target.substringBefore(':')) in disabled }
        }
    }
    var last by remember(items) { mutableStateOf<eg.rafeeq.app.search.SearchResult?>(null) }
    LaunchedEffect(q, items) {
        val rows = items ?: return@LaunchedEffect
        val query = q
        if (query.isBlank()) return@LaunchedEffect
        kotlinx.coroutines.delay(120)
        last = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            SearchIndex.search(query, rows, aliases = SearchAliases.MAP)
        }
    }
    val result = last?.takeIf { it.query == q }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = q, onValueChange = { q = it.take(120) }, singleLine = true,
                        placeholder = { Text(ProductsSearchAssistantChrome.tr("خدمة، محطة، أتوبيس، طوارئ، سورة…"), fontSize = 13.sp) },
                        trailingIcon = if (q.isNotEmpty()) {{ TextButton(onClick = { q = "" }) { Text(ProductsSearchAssistantChrome.tr("مسح"), color = p.brandText, fontSize = 13.sp, fontWeight = FontWeight.Bold) } }} else null,
                        modifier = Modifier.weight(1f).focusRequester(focus)
                    )
                    TextButton(onClick = onClose) { Text(ProductsSearchAssistantChrome.tr("إغلاق"), color = p.brandText, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(10.dp))
                when {
                    q.isBlank() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            ProductsSearchAssistantChrome.tr("اكتب اسم خدمة حكومية، منتج، محطة، أتوبيس، ميكروباص، رقم طوارئ، مدرسة، أو سورة."),
                            fontSize = 13.sp, color = sub
                        )
                        // A blank box with one instruction line is a wall for a first-time user:
                        // three real starting points, each a query the index actually answers.
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("بطاقة", "ميكروباص", "طوارئ", "سورة الكهف").forEach { chip ->
                                TextButton(onClick = { q = chip }) {
                                    Text(ProductsSearchAssistantChrome.tr(chip), color = p.brandText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    items == null -> Text(ProductsSearchAssistantChrome.tr("بنجهّز دليل البحث…"), color = sub)
                    items?.isEmpty() == true -> Text(ProductsSearchAssistantChrome.tr("الدليل مش متاح دلوقتي. اقفل البحث وافتحه تاني."), color = sub)
                    result == null -> Text(ProductsSearchAssistantChrome.tr("بندوّر…"), color = sub)
                    result.isEmpty && result.nearest.isEmpty() -> Text(
                        ProductsSearchAssistantChrome.tr("ملقيناش حاجة اسمها «{q}». جرّب كلمة أقصر أو جزء من الاسم.", mapOf("q" to q)),
                        fontSize = 13.sp, color = sub
                    )
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                        result.groups.forEach { group ->
                            item {
                                Text(
                                    ProductsSearchAssistantChrome.tr(group.name), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = p.brand,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                                )
                            }
                            items(group.items) { hit -> SearchRow(hit, ink, sub, onOpen, onClose) }
                        }
                        if (result.nearest.isNotEmpty()) {
                            item {
                                Text(
                                    ProductsSearchAssistantChrome.tr("يمكن تقصد"), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = p.brand,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                                )
                            }
                            items(result.nearest) { hit -> SearchRow(hit, ink, sub, onOpen, onClose) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(hit: SearchItem, ink: Color, sub: Color, onOpen: (String) -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable { onClose(); onOpen(hit.target) }
            .background(Color.Transparent, RoundedCornerShape(12.dp))
            .padding(horizontal = 6.dp, vertical = 12.dp)
    ) {
        Text(ProductsSearchAssistantChrome.tr(hit.title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (hit.subtitle.isNotEmpty()) {
            Text(ProductsSearchAssistantChrome.tr(hit.subtitle), fontSize = 12.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
