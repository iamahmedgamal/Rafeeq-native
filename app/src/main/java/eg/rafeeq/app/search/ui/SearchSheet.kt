package eg.rafeeq.app.search.ui

import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

import android.content.Context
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The home search box, one screen over everything the app holds on the phone: services, metro and train stations,
 * schools and the surahs. Results are grouped, a group with nothing in it is not drawn at all, and a query that finds
 * nothing says so in one plain Arabic line and offers the nearest things instead of an empty list.
 *
 * Tapping a result opens the lane it belongs to through [onOpen] and closes the sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchSheet(context: Context, onOpen: (String) -> Unit, onClose: () -> Unit, disabled: Set<String> = emptySet(),
    spending: String? = null, prayer: eg.rafeeq.app.worship.WorshipHelpers.DatedState? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) Color.White else p.ink
    val sub = LocalRafeeq.current.inkMuted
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
    LaunchedEffect(q, items, spending, prayer?.today) {
        val rows = items ?: return@LaunchedEffect
        val query = q
        if (query.isBlank()) return@LaunchedEffect
        kotlinx.coroutines.delay(120)
        last = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            eg.rafeeq.app.product.QuickFind.enrich(
                SearchIndex.search(query, rows, aliases = SearchAliases.MAP), rows, disabled,
                spending, prayer?.today?.timings.orEmpty()
            )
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
                        placeholder = { Text(ProductsSearchAssistantChrome.tr("خدمة، محطة، أتوبيس، طوارئ، سورة…"), fontSize = RafeeqType.label) },
                        trailingIcon = if (q.isNotEmpty()) {{ RfTextAction(ProductsSearchAssistantChrome.tr("مسح"), { q = "" }) }} else null,
                        modifier = Modifier.weight(1f).focusRequester(focus), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    RfTextAction(ProductsSearchAssistantChrome.tr("إغلاق"), onClose)
                }
                Spacer(Modifier.height(12.dp))
                when {
                    q.isBlank() -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            ProductsSearchAssistantChrome.tr("اكتب اسم خدمة حكومية، منتج، محطة، أتوبيس، ميكروباص، رقم طوارئ، مدرسة، أو سورة."),
                            fontSize = RafeeqType.label, color = sub
                        )
                        // A blank box with one instruction line is a wall for a first-time user:
                        // three real starting points, each a query the index actually answers.
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("بطاقة", "ميكروباص", "طوارئ", "سورة الكهف").forEach { chip ->
                                RfChip(ProductsSearchAssistantChrome.tr(chip), selected = q == chip) { q = chip }
                            }
                        }
                    }
                    // Loading, empty and no-match are three states with three components (21 Dec).
                    items == null -> eg.rafeeq.app.ui.kit.LoadingState(
                        ProductsSearchAssistantChrome.tr("بنجهّز دليل البحث…"),
                        skeletons = true,
                    )
                    items?.isEmpty() == true -> eg.rafeeq.app.ui.kit.EmptyState(
                        ProductsSearchAssistantChrome.tr("الدليل مش متاح دلوقتي."),
                        ProductsSearchAssistantChrome.tr("جرّب تاني بعد شوية."), art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH
                    )
                    result == null -> eg.rafeeq.app.ui.kit.LoadingState(
                        ProductsSearchAssistantChrome.tr("بندوّر…"),
                        skeletons = false,
                    )
                    result.isEmpty && result.nearest.isEmpty() -> eg.rafeeq.app.ui.kit.EmptyState(
                        ProductsSearchAssistantChrome.tr("ملقيناش حاجة اسمها «{q}».", mapOf("q" to q)),
                        ProductsSearchAssistantChrome.tr("جرّب كلمة أقصر أو جزء من الاسم."), art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH
                    )
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                        result.groups.forEach { group ->
                            item {
                                Text(
                                    ProductsSearchAssistantChrome.tr(group.name), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                                )
                            }
                            items(group.items) { hit -> SearchRow(hit, ink, sub, onOpen, onClose) }
                        }
                        if (result.nearest.isNotEmpty()) {
                            item {
                                Text(
                                    ProductsSearchAssistantChrome.tr("يمكن تقصد"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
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
            .clip(RoundedCornerShape(RafeeqRadius.control))
            .clickable(role = Role.Button) { onClose(); onOpen(hit.target) }
            .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Text(ProductsSearchAssistantChrome.tr(hit.title), fontSize = RafeeqType.label, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (hit.subtitle.isNotEmpty()) {
            Text(ProductsSearchAssistantChrome.tr(hit.subtitle), fontSize = RafeeqType.caption, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
