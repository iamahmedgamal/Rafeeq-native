package eg.rafeeq.app.services.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ServiceCaseFlows
import eg.rafeeq.app.services.ServiceCatalog
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.search.SearchAliases
import eg.rafeeq.app.search.SearchIndex
import org.json.JSONArray
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

@Composable
fun ServicesScreen(services: AppServices, nav: Nav, route: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val catalog = remember { ServiceCatalog.load(context) }
    val selectedId = route?.takeIf { it.startsWith("service:") }?.removePrefix("service:")
    val selected = remember(catalog, selectedId) { catalog.firstOrNull { it.id == selectedId } }
    if (selected != null) ServiceDetail(selected, services, nav) else ServiceDirectory(catalog, services, nav)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ServiceDirectory(catalog: List<GovernmentService>, services: AppServices, nav: Nav) {
    var query by rememberSaveable { mutableStateOf("") }
    var showCategories by rememberSaveable { mutableStateOf(false) }
    var selectedSource by rememberSaveable { mutableStateOf<String?>(null) }
    var entered by rememberSaveable { mutableStateOf(false) }
    val dark = LocalIsDark.current
    val p = LocalRafeeq.current
    val sources = remember(catalog) { catalog.map { it.source }.filter { it.isNotBlank() }.distinct().sorted() }
    var recentIds by remember { mutableStateOf(loadRecent(services)) }
    val recent = recentIds.mapNotNull { id -> catalog.firstOrNull { it.id == id } }
    // Debounce the directory search: filtering (with a norm() per service
    // name and source) waits for a pause in typing instead of running on
    // every keystroke. Clearing the box applies at once.
    var debouncedQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.isBlank()) debouncedQuery = query
        else {
            kotlinx.coroutines.delay(200)
            debouncedQuery = query
        }
    }
    val filtered = remember(catalog, debouncedQuery, selectedSource) {
        val q = SearchIndex.norm(debouncedQuery)
        val aliasIds = SearchAliases.MAP.entries.filter { q.isNotBlank() && q.contains(SearchIndex.norm(it.key)) }
            .flatMap { it.value }.map { it.removePrefix("service:") }.toSet()
        catalog.filter { service ->
            (selectedSource == null || service.source == selectedSource) &&
                (q.isBlank() || SearchIndex.norm(service.name).contains(q) ||
                    SearchIndex.norm(service.source).contains(q) || service.id in aliasIds)
        }
    }
    LaunchedEffect(Unit) { entered = true }
    // The directory's own title row is the shared ScreenScaffold header now
    // («خلّص ورقك», back, home logo); the subtitle, search and count stay,
    // and the list owns the scrolling (scroll = false).
    ScreenScaffold("خلّص ورقك", nav, scroll = false, bottomClearance = false) {
        // ONE LazyColumn owns the whole directory — search, buttons,
        // chips and the 101 services. The old shape (fixed rows above a
        // weighted LazyColumn inside the scaffold column) left the list
        // a short viewport cut mid-card that did not scroll at all in
        // the sweep (02-vault top and bottom byte-identical).
        // Bounded Box + fillMaxSize list (the trains shape that scrolls):
        // a weighted LazyColumn straight in the scaffold column left the
        // viewport short and the gesture dead in the sweep.
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = androidx.compose.foundation.lazy.rememberLazyListState(),
            userScrollEnabled = true,
            contentPadding = PaddingValues(bottom = 102.dp),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
        item {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, shape = RoundedCornerShape(16.dp),
            placeholder = { Text("دوّر على خدمة أو إجراء", fontSize = RafeeqType.caption) },
            leadingIcon = { Icon(painterResource(R.drawable.lucide_search), contentDescription = "بحث", modifier = Modifier.size(20.dp)) }
        )
        }
        if (recent.isNotEmpty() && query.isBlank()) item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("خدماتي")
            recent.forEach { service ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ServiceListCard(service) { nav.push("service:${service.id}") } }
                    RfChip("ذكّرني", selected = false, onClick = {
                        services.notifier.scheduleDaily(9000 + (service.id.hashCode() and 0x3FF), 9, 0, "تذكير رفيق", service.name)
                    })
                }
            }
          }
        }
        item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RfButton("مشاويري", onClick = { nav.push("services") }, modifier = Modifier.weight(1f).height(48.dp))
            RfButton("أقرب مكتب", onClick = { nav.push("offices") }, modifier = Modifier.weight(1f).height(48.dp))
        }
        }
        item { RfButton("دليل مواقع المكاتب", onClick = { nav.push("offices") }, modifier = Modifier.fillMaxWidth().height(44.dp)) }
        item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RfChip("الكل", selected = query.isBlank() && selectedSource == null, onClick = { query = ""; selectedSource = null })
            RfChip("التصنيفات", selected = showCategories, onClick = { showCategories = !showCategories })
        }
        }
        if (showCategories) item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sources.forEach { source ->
                    RfChip(source, selected = selectedSource == source, onClick = {
                        selectedSource = if (selectedSource == source) null else source
                    })
                }
            }
        }
        item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (query.isBlank() && selectedSource == null) "دليل الخدمات" else "نتائج البحث", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(RafeeqSpacing.sm))
            Text("${filtered.size} خدمة", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.brand, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
        if (catalog.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("بيانات الخدمات مش متاحة", fontWeight = FontWeight.Bold)
                Text("جرّب تفتح التطبيق بعد التحقق من ملفات البيانات.", fontSize = RafeeqType.caption)
            }
        } else if (filtered.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("ملقيناش خدمة بالاسم ده", fontWeight = FontWeight.Bold)
                Text("جرّب كلمة تانية أو اسم الجهة.", fontSize = RafeeqType.caption)
            }
        } else {
            items(filtered, key = { it.id }) { service ->
                // A lazy item is not a ColumnScope, and AnimatedVisibility here is the ColumnScope overload.
                Column {
                    AnimatedVisibility(visible = entered, enter = fadeIn() + slideInVertically(initialOffsetY = { 4 })) {
                        ServiceListCard(service) { nav.push("service:${service.id}") }
                    }
                }
            }
        }
        }
        }
    }
}

@Composable
private fun ServiceListCard(service: GovernmentService, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    RfCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                // No line cap: the 2-line ellipsis cut long names/descriptions
                // mid-word. The card grows instead — a lazy list item can.
                Text(service.name, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold)
                // Polish (2026-12-10): the source title lived here — sources live only in
                // «مصادر المعلومات» in «حسابي». The card keeps the place of submission instead.
                if (service.office.isNotBlank()) Text(service.office, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
            }
            Spacer(Modifier.width(10.dp))
            Icon(painterResource(R.drawable.lucide_chevron_left), contentDescription = "فتح", modifier = Modifier.size(24.dp), tint = p.brand)
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun ServiceDetail(service: GovernmentService, services: AppServices, nav: Nav) {
    val p = LocalRafeeq.current
    val context2 = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(service.id) { saveRecent(services, service.id) }
    // Item 19 (2026-12-09): case first, then type, then checklist. The docs/steps/fees stay hidden until
    // a case is picked; a case with a `goto` navigates to its target service instead.
    val flow = ServiceCaseFlows.flowFor(service.id)
    var caseId by rememberSaveable(service.id) { mutableStateOf<String?>(null) }
    var typeIdx by rememberSaveable(service.id) { mutableStateOf(0) }
    val pickedCase = flow?.cases?.firstOrNull { it.id == caseId }
    val variant = pickedCase?.variantId?.let { ServiceCaseFlows.variantFor(service.id, it) }
    val casePicked = flow == null || pickedCase != null
    val docs = if (variant != null && variant.docs.isNotEmpty()) variant.docs else service.documents
    val steps = if (variant != null && variant.steps.isNotEmpty()) variant.steps else service.steps
    // The detail's own back row is the shared ScreenScaffold header now
    // («تفاصيل الخدمة», back, home logo); the list owns the scrolling.
    ScreenScaffold("تفاصيل الخدمة", nav, scroll = false, bottomClearance = false) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(top = RafeeqSpacing.xs, bottom = 102.dp), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            item {
                RfCard {
                    Text(service.name, fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(RafeeqSpacing.sm))
                    Text(service.online.ifBlank { "راجع الجهة الرسمية لمعرفة طريقة التقديم." }, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (service.phone.isNotBlank()) RfButton("اتصل", onClick = {
                            runCatching {
                                context2.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + service.phone.filter { it.isDigit() || it == '+' })))
                            }
                        }, modifier = Modifier.weight(1f).height(48.dp))
                        val official = service.link.ifBlank { service.sourceUrl }
                        if (official.startsWith("http")) RfButton("الموقع الرسمي", onClick = { services.urlOpener.open(official) }, modifier = Modifier.weight(1f).height(48.dp))
                    }
                    if (service.office.isNotBlank()) {
                        Spacer(Modifier.height(RafeeqSpacing.sm))
                        Text("مكان التقديم", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brand)
                        Text(service.office, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                    }
                }
            }
            // Item 19 (2026-12-09): the case picker comes first. Until a case is picked, the papers,
            // steps and fees stay hidden — the base lists mix the cases together.
            if (flow != null) item {
                SectionTitle("اختار حالتك")
                RfCard {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        flow.cases.forEach { c ->
                            RfChip(c.label, selected = c.id == caseId, onClick = {
                                val v = c.variantId?.let { ServiceCaseFlows.variantFor(service.id, it) }
                                if (v?.goto != null) nav.push("service:${v.goto}")
                                else { caseId = c.id; typeIdx = 0 }
                            })
                        }
                    }
                    if (pickedCase == null) {
                        Spacer(Modifier.height(RafeeqSpacing.sm))
                        Text("اختار حالتك الأول.", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
                    }
                }
            }
            // A case with no papers of its own shows its notice and nothing else (under-15 national ID:
            // no card is issued before 15 — the birth certificate is the document).
            // Instinct 2026-12-09, answer 3: hide «ضيف لمشاويري» while this notice-only state shows.
            // Native has no trips button on this screen at all (no trip basket is ported), so there is
            // nothing to hide here — if one is ever added, gate it on this same state.
            if (pickedCase != null && pickedCase.notice != null && pickedCase.hideDocs) item {
                RfCard { Text(pickedCase.notice, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)) }
            }
            if (casePicked && !(pickedCase != null && pickedCase.hideDocs)) {
                if (docs.isNotEmpty()) item {
                    SectionTitle("الأوراق المطلوبة")
                    RfCard {
                        docs.forEachIndexed { index, doc ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                                Text("${index + 1}.", color = p.brand, fontWeight = FontWeight.Bold, fontSize = RafeeqType.caption)
                                Spacer(Modifier.width(RafeeqSpacing.sm))
                                Text(doc, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (steps.isNotEmpty()) item {
                    SectionTitle("تعمل إيه؟")
                    RfCard {
                        steps.forEachIndexed { index, step ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.size(24.dp).background(p.brand.copy(alpha = .12f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                    Text("${index + 1}", color = p.brand, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(9.dp))
                                Text(step, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (service.fees.isNotEmpty()) item {
                    SectionTitle("الرسوم المنشورة")
                    RfCard {
                        // The type step is the fee-options step: with several fee rows the user picks a type
                        // first and sees its price; with one row there is no type to pick.
                        if (service.fees.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                service.fees.forEachIndexed { i, fee ->
                                    RfChip(fee.label, selected = i == typeIdx, onClick = { typeIdx = i })
                                }
                            }
                            Spacer(Modifier.height(RafeeqSpacing.sm))
                            FeeLine(service.fees[typeIdx.coerceIn(service.fees.indices)], service.feesReadAt ?: service.checkedAt, service.sourceDate, service.sourceTitle)
                        } else {
                            service.fees.forEach { fee -> FeeLine(fee, service.feesReadAt ?: service.checkedAt, service.sourceDate, service.sourceTitle) }
                        }
                        // Item 13 (2026-12-09): the fees stay, the source pointer moves to «مصادر المعلومات».
                        // Instinct 2026-12-09, answer 4: the DATES now show under each fee line above — the
                        // source date plus our reading date — while the source itself stays in «مصادر المعلومات».
                    }
                }
            }
            if (casePicked && (variant?.note?.isNotBlank() == true || service.note.isNotBlank())) item {
                SectionTitle("ملاحظات")
                Spacer(Modifier.height(8.dp))
                RfCard {
                    if (variant?.note?.isNotBlank() == true) Text(variant.note, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                    if (service.note.isNotBlank()) {
                        if (variant?.note?.isNotBlank() == true) Spacer(Modifier.height(RafeeqSpacing.sm))
                        Text(service.note, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                    }
                }
            }
        }
    }
}

@Composable
private fun FeeLine(fee: ServiceFee, readAt: String?, serviceSourceDate: String?, sourceTitle: String = "") {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(fee.label, modifier = Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
            Spacer(Modifier.width(RafeeqSpacing.sm))
            fee.price?.let { price -> Text(price, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brand, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        when (fee.state) {
            "undated" -> Text("صفحة بلا تاريخ", fontSize = RafeeqType.caption, color = p.goldText)
            // Item 13 (2026-12-09): the fee state stays, the source name does not.
            "unconfirmed" -> Text("مش منشورة", fontSize = RafeeqType.caption, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
            "not_published" -> Text("مش منشور", fontSize = RafeeqType.caption, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
            "missing" -> Text("مفيش قيمة منشورة", fontSize = RafeeqType.caption, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
        }
        // Ahmed 2026-12-14: no source/date filler beside fees — sources live only in
        // «حسابي» > «مصادر المعلومات». The fee and its state tag above stay.
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
    }
}

private const val RECENT_KEY = "rfq_recent_services"
private fun loadRecent(services: AppServices): List<String> = runCatching {
    val a = JSONArray(services.store.get(RECENT_KEY) ?: "[]")
    (0 until a.length()).mapNotNull { a.opt(it) as? String }.take(5)
}.getOrDefault(emptyList())
private fun saveRecent(services: AppServices, id: String) {
    val next = (listOf(id) + loadRecent(services).filter { it != id }).take(5)
    services.store.set(RECENT_KEY, JSONArray(next).toString())
}
