package eg.rafeeq.app.services.ui

import eg.rafeeq.app.core.ArabicDigits
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import org.json.JSONObject
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.PaperGuide
import eg.rafeeq.app.services.ServiceCaseFlows
import eg.rafeeq.app.services.ServiceCatalog
import eg.rafeeq.app.services.ServicePapers
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.services.ServiceReminders
import eg.rafeeq.app.search.SearchAliases
import eg.rafeeq.app.share.ShareCards
import eg.rafeeq.app.share.ShareResultButton
import eg.rafeeq.app.search.SearchIndex
import org.json.JSONArray
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfAction
import eg.rafeeq.app.ui.kit.RfActionFamily
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius

@Composable
fun ServicesScreen(services: AppServices, nav: Nav, route: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // First entry reads/parses the 558KB catalogue: on IO, never on Main.
    // Null = still loading (a deep link to one service waits for its row
    // instead of flashing the directory); re-entry hits the process cache.
    var catalogRetry by remember { mutableStateOf(0) }
    val catalogState by produceState<List<GovernmentService>?>(initialValue = null, context, catalogRetry) {
        value = null
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ServiceCatalog.load(context.applicationContext)
        }
    }
    val catalog = catalogState
    if (catalog == null) {
        ScreenScaffold(TransitServicesChrome.tr("خلّص ورقك"), nav, scroll = false, bottomClearance = false) {
            LoadingState(TransitServicesChrome.tr("بنجهّز الخدمات…"))
        }
        return
    }
    if (catalog.isEmpty()) {
        ScreenScaffold(TransitServicesChrome.tr("خلّص ورقك"), nav) {
            eg.rafeeq.app.ui.kit.ErrorState(
                message = TransitServicesChrome.tr("بيانات الخدمات مش متاحة"),
                onRetry = { catalogRetry++ },
                retryLabel = TransitServicesChrome.tr("حاول تاني"),
                description = TransitServicesChrome.tr("لو المشكلة فضلت موجودة، حدّث التطبيق."),
            )
        }
        return
    }
    // The entity page (v3 map): the 10 entities that hold several procedures open here; everything else opens its
    // service straight from the card.
    val entityRouteId = route?.takeIf { it.startsWith("entity:") }?.removePrefix("entity:")
    if (entityRouteId != null) {
        val entitiesForRoute = eg.rafeeq.app.services.ServicesEntities.load(context.applicationContext)
        val entity = eg.rafeeq.app.services.ServicesEntities.byId(entitiesForRoute, entityRouteId)
        if (entity != null) { ServiceEntityPage(entity, nav); return }
    }
    val selectedId = route?.takeIf { it.startsWith("service:") }?.removePrefix("service:")
    val selected = remember(catalog, selectedId) { catalog.firstOrNull { it.id == selectedId } }
    // The paper page (19 Dec 2026): a checklist row pushes its own route, so «تطلعها منين / إزاي / بكام» has a
    // screen of its own and the back arrow returns to the service the paper belongs to.
    val paperRoute = PaperGuide.parseRoute(route)
    val paperService = paperRoute?.let { parsed -> catalog.firstOrNull { it.id == parsed.first } }
    if (paperRoute != null && paperService != null) {
        PaperGuideScreen(paperService, paperRoute.second, paperRoute.third, catalog, nav)
        return
    }
    // «قائمة الأوراق»: the gathered checklist is a sub-route of this lane,
    // pushed from the directory and popped by the scaffold back arrow.
    if (route == "services-checklist") ServiceChecklistScreen(catalog, services, nav)
    else if (selected != null) ServiceDetail(selected, services, nav) else ServiceDirectory(catalog, services, nav)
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
    // The v3 map: 51 entities over 12 sections, loaded once from the asset the map ships as. An entity names
    // services; it never describes them, so nothing here can drift from the catalogue.
    val entityCtx = androidx.compose.ui.platform.LocalContext.current
    val entities = remember(entityCtx) { eg.rafeeq.app.services.ServicesEntities.load(entityCtx.applicationContext) }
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
    val matchedEntities = remember(entities, debouncedQuery) {
        if (debouncedQuery.isBlank()) emptyList() else entities.filter { it.matches(debouncedQuery) }
    }
    val entityIds = remember(matchedEntities) {
        matchedEntities.flatMap { entity ->
            entity.cardOptions.map { it.serviceId } + entity.procedures.flatMap { it.serviceIds } +
                entity.secondaryButtons.map { it.serviceId }
        }.toSet()
    }
    // An entity may span agencies. Show its linked service rows under an agency filter, not the whole entity card.
    val visibleEntities = if (selectedSource == null) matchedEntities else emptyList()
    val filtered = remember(catalog, debouncedQuery, selectedSource, entityIds) {
        val q = SearchIndex.norm(debouncedQuery)
        val aliasIds = SearchAliases.MAP.entries.filter { q.isNotBlank() && q.contains(SearchIndex.norm(it.key)) }
            .flatMap { it.value }.map { it.removePrefix("service:") }.toSet()
        catalog.filter { service ->
            (selectedSource == null || service.source == selectedSource) &&
                (q.isBlank() || SearchIndex.norm(service.name).contains(q) ||
                    SearchIndex.norm(service.source).contains(q) || service.id in aliasIds || service.id in entityIds)
        }
    }
    LaunchedEffect(Unit) { entered = true }
    // The directory's own title row is the shared ScreenScaffold header now
    // («خلّص ورقك», back, home logo); the subtitle, search and count stay,
    // and the list owns the scrolling (scroll = false).
    ScreenScaffold(TransitServicesChrome.tr("خلّص ورقك"), nav, scroll = false, bottomClearance = false) {
        // ONE LazyColumn owns the whole directory — search, buttons,
        // chips and the 101 services. The old shape (fixed rows above a
        // weighted LazyColumn inside the scaffold column) left the list
        // a short viewport cut mid-card that did not scroll at all in
        // the sweep (02-vault top and bottom byte-identical).
        // Bounded Box + fillMaxSize list (the trains shape that scrolls):
        // a weighted LazyColumn straight in the scaffold column left the
        // viewport short and the gesture dead in the sweep.
        // The scroll edge is a line, not a slice (main, 23 Dec): a card scrolled up used to have its title cut
        // mid-glyph at the header with nothing between them, which reads as a rendering fault. A hairline at the
        // viewport's top edge and one step of padding above the first card give the list a boundary, so a card
        // leaves the screen under a line instead of through the middle of its own text.
        val headerLine = eg.rafeeq.app.ui.theme.LocalRafeeq.current.dividerLine
        Box(Modifier.weight(1f).fillMaxWidth().drawBehind {
            // The same boundary at the bottom (main, 24 Dec, from b5-5): the top edge had its hairline, the bottom
            // had none, so the last card left the screen through the middle of its own text against the tab bar.
            // A card now leaves under a line at both ends instead of through its own glyphs.
            drawRect(headerLine, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
            drawRect(
                headerLine,
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()),
            )
        }) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = androidx.compose.foundation.lazy.rememberLazyListState(),
            userScrollEnabled = true,
            // The outer frame already excludes the tab bar. The LazyColumn scrolls its own
            // floating-pill reserve, so the lower viewport has no second empty bar.
            contentPadding = PaddingValues(
                top = RafeeqSpacing.xs,
                bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
        // One directory header label (not per-card), EN only, and only
        // when Arabic directory content will actually show under it.
        if (Strings.lang == "en" && (filtered.isNotEmpty() || visibleEntities.isNotEmpty() || (recent.isNotEmpty() && query.isBlank() && selectedSource == null) || showCategories)) item {
            ArabicSourceLabel("أسماء الخدمات والمكاتب والتصنيفات")
        }
        item {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
            placeholder = { Text(TransitServicesChrome.tr("دوّر على خدمة أو إجراء"), fontSize = RafeeqType.caption) },
            leadingIcon = { Icon(painterResource(R.drawable.rf_search), contentDescription = TransitServicesChrome.tr("بحث"), modifier = Modifier.size(20.dp)) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        }
        if (recent.isNotEmpty() && query.isBlank() && selectedSource == null) item {
          Column(verticalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
            SectionTitle(TransitServicesChrome.tr("خدماتي"))
            recent.forEach { service ->
              key(service.id) {
                // No reminder chip on the row any more (main, 22 Dec): a reminder now carries a date the person
                // picks, and a date cannot be picked from a row. It lives in the service page, one tap away.
                ServiceListCard(service) { nav.push("service:${service.id}") }
              }
            }
          }
        }
        // Both doors are inside a service page now (main, 22 Dec, from Ahmed's video): «قائمة الأوراق» and
        // «دليل مواقع المكاتب» sat on the face of the directory itself, above its own results, and neither is a way
        // INTO the directory - they are things a person reaches while reading one service.
        item {
        // A plain Row could not hold three chips: the third was measured against
        // what was left, so the row squeezed and clipped a chip mid-word instead
        // of scrolling (main, 2026-12-19, item 15: «شريحة الخدمة جنب الكل
        // بتتداخل تحت الكل»). A fixed 12dp gap and horizontal scroll means a
        // chip is only ever cut at the screen edge, never by its neighbour.
        // edge-gate: allow صف شرائح الفلترة — بيسكرول كامل بمسافة ١٢dp، فالشريحة بتتقصّ على حرف الشاشة بس
        // ومش بتدخل تحت اللي جنبها؛ البديل FlowRow بيكسر الصف على سطرين وياخد مساحة من القائمة.
        Row(
            // edge-gate: allow صف شرائح الفلترة — سكرول كامل بمسافة ١٢dp: الشريحة بتتقصّ على حرف الشاشة بس
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap),
        ) {
            RfChip(TransitServicesChrome.tr("الكل"), selected = query.isBlank() && selectedSource == null, onClick = { query = ""; selectedSource = null })
            RfChip(
                if (selectedSource == null) TransitServicesChrome.tr("التصنيفات")
                else TransitServicesChrome.tr("التصنيفات: {source}", mapOf("source" to TransitServicesChrome.tr(selectedSource!!))),
                selected = showCategories || selectedSource != null,
                onClick = { showCategories = !showCategories },
            )
            if (selectedSource != null) {
                RfChip(TransitServicesChrome.tr("إلغاء التصنيف"), selected = false, onClick = { selectedSource = null })
            }
        }
        }
        if (showCategories) item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap), verticalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                sources.forEach { source ->
                    RfChip(TransitServicesChrome.tr(source), selected = selectedSource == source, onClick = {
                        selectedSource = if (selectedSource == source) null else source
                    })
                }
            }
        }
        item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (query.isBlank() && selectedSource == null) TransitServicesChrome.tr("دليل الخدمات") else TransitServicesChrome.tr("نتائج البحث"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(RafeeqSpacing.sm))
            // The directory's own count left the face (muse, 23 Dec): «50 كيان» is an internal number, not something a
            // person needs. A search result still says how many rows matched, because that answers the search.
            if (!(query.isBlank() && selectedSource == null)) {
                Text(
                    TransitServicesChrome.tr("{count} خدمة", mapOf("count" to (filtered.size))),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.brandText, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        }
        if (filtered.isEmpty() && visibleEntities.isEmpty()) item {
            eg.rafeeq.app.ui.kit.EmptyState(
                title = TransitServicesChrome.tr("ملقيناش خدمة بالاسم ده"),
                hint = TransitServicesChrome.tr("جرّب كلمة تانية أو اسم الجهة."),
                action = {
                    RfButton(TransitServicesChrome.tr("امسح البحث والفلاتر"), onClick = {
                        query = ""; debouncedQuery = ""; selectedSource = null
                    })
                }, art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH
            )
        } else if (query.isBlank() && selectedSource == null) {
            // The directory is the map now (v3, 22 Dec): 12 sections of entity cards in the country's usage order.
            // The derived categories are gone from this branch - an entity belongs to one section, and a person
            // finds «الجوازات» by eye instead of filtering chip by chip.
            entitySections(entities, nav)
        } else {
            entityResults(visibleEntities, nav)
            items(filtered, key = { it.id }) { service ->
                // A lazy item is not a ColumnScope, and AnimatedVisibility here is the ColumnScope overload.
                Column {
                    AnimatedVisibility(
                                visible = entered,
                                // The six default-spec reveals (22 Dec): fadeIn()/slideInVertically() carry their own
                                // 300ms spec, so reduce motion never reached them. They pass through spec() now.
                                enter = fadeIn(animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE)) +
                                    slideInVertically(
                                        animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE),
                                        initialOffsetY = { 4 },
                                    ),
                                exit = fadeOut(animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE)),
                            ) {
                        ServiceListCard(service) { nav.push("service:${service.id}") }
                    }
                }
            }
        }
        }
        }
    }
}

/**
 * The words that make a variant's `online` field an audit remark rather than an instruction to the person. They are
 * the app's own vocabulary of «we could not verify this» in ServiceCaseFlows; a line carrying one of them is shown
 * under the submission line, in caption size, and never as the answer to «إزاي أقدّم».
 */
private val AUDIT_MARKERS = listOf(
    "لم نثبت", "لم نتحقق", "مش متحقق", "غير متحقق", "متحققش",
    // «اتفحص 7 ديسمبر 2026» and «كتالوج خدمات مصر الرقمية مافيهوش خدمة» are the same kind of sentence: a note
    // about what we checked, not an answer to «إزاي أقدّم». The passport row carries both and was rendered as
    // the submission answer, in body size, right above «الموقع الرسمي» (Gemini pass, 23 Dec).
    "اتفحص", "كتالوج خدمات مصر الرقمية",
)

/**
 * EN-only source label (Muse decision 2026-12-17): the researched service
 * content (names, cases, papers, steps, fees, notes) stays in its Arabic
 * source wording beside the English chrome, explicitly labelled per card
 * instead of silently leaking. Arabic mode emits nothing at all — no extra
 * text, and as a layout-less child of the card column, no extra spacing.
 * The Arabic key is dictionary-only and is never displayed in Arabic mode.
 */
@Composable
private fun ArabicSourceLabel(arabicKey: String) {
    if (Strings.lang != "en") return
    val p = LocalRafeeq.current
    Text(
        TransitServicesChrome.tr(arabicKey),
        fontSize = RafeeqType.caption,
        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        color = p.mutedText,
    )
}

@Composable
internal fun ServiceListCard(service: GovernmentService, reminder: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    // The directory row keeps its uncapped text
    // instead of FusionLineRow's 2-line ellipsis, which would cut long names.
    // No contentDescription: the merged panel already reads the name
    // inside it; a CD repeating it read the name twice.
    eg.rafeeq.app.ui.fusion.DirectoryEntry(onClick = onClick) {
        // Service names/offices are Arabic source content: the card reads
        // RTL in both languages, so text starts at the right and the
        // forward chevron points left at the end edge — never Arabic
        // left-aligned with a right-pointing chevron in the EN UI.
        Row(
            // The shared row provides 8dp vertical padding on either side.
            Modifier.fillMaxWidth().heightIn(min = FusionTokens.rowMinHeight - RafeeqSpacing.sm * 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                // No line cap: the 2-line ellipsis cut long names/descriptions
                // mid-word. The card grows instead — a lazy list item can.
                // A badge only where the table has read the page: green means it is done online, red means a visit
                // is required, and no badge means nobody has read it — never a guess dressed as a status.
                val onlineRow = eg.rafeeq.app.services.ServiceOnline.of(androidx.compose.ui.platform.LocalContext.current, service.id)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(service.name, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                    OnlineBadge(onlineRow?.status)
                }
                // Polish (2026-12-10): the source title lived here — sources live only in
                // «مصادر المعلومات» in «حسابي». The card keeps the place of submission instead.
                if (service.office.isNotBlank()) Text(service.office, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
            }
            Spacer(Modifier.width(12.dp))
            Icon(painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right), contentDescription = null, modifier = Modifier.size(24.dp), tint = p.brandText)
        }
        reminder?.invoke()
    }
}

/**
 * One of the two doors inside a service page («قائمة الأوراق» / «دليل مواقع
 * المكاتب», Ahmed 22 Dec: they stay, they are not deleted). A bare secondary
 * button said neither what was behind it nor that it opened anything, so the
 * box carries its icon, what it holds, and the forward chevron — the same
 * chevron direction rule as the directory rows: left in Arabic, right in
 * English, never fixed.
 */
@Composable
private fun ServiceDoorBox(iconRes: Int, title: String, description: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(RafeeqRadius.row),
        color = Color.Transparent,
        border = BorderStroke(1.dp, p.dividerLine),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(p.actionSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(20.dp), tint = p.brandText)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(description, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
            }
            Icon(
                painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right),
                contentDescription = null, modifier = Modifier.size(24.dp), tint = p.brandText,
            )
        }
    }
}

@Composable
@OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    // The dated reminder's DatePickerDialog is Material3 experimental API (fbd26020). Compiling without this opt-in
    // is a hard error, not a warning, which is why the first green run after that commit never happened.
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)
private fun ServiceDetail(service: GovernmentService, services: AppServices, nav: Nav) {
    val p = LocalRafeeq.current
    val context2 = androidx.compose.ui.platform.LocalContext.current
    val suggestionWiring = remember(services, context2) { eg.rafeeq.app.suggestions.SuggestionWiring.of(services, context2) }
    val content = eg.rafeeq.app.datapacks.AppContentStore.current()
    LaunchedEffect(service.id) { saveRecent(services, service.id) }
    // Item 19 (2026-12-09): case first, then type, then checklist. The docs/steps/fees stay hidden until
    // a case is picked; a case with a `goto` navigates to its target service instead.
    val flow = ServiceCaseFlows.flowFor(service.id)
    var caseId by rememberSaveable(service.id) { mutableStateOf(loadChecklistCases(services)[service.id]) }
    var typeIdx by rememberSaveable(service.id) { mutableStateOf(0) }
    val pickedCase = flow?.cases?.firstOrNull { it.id == caseId }
    val variant = pickedCase?.variantId?.let { ServiceCaseFlows.variantFor(service.id, it, content) }
    val casePicked = flow == null || pickedCase != null
    // The reviewed catalogue wins where it covers this case (main, 23 Dec). Its papers are the real ones - 3 to 5 a
    // person can prepare - and its conditions and request data are separate lists instead of one mixed `docs` list.
    // ServiceCaseFlows stays the fallback for a service the file does not cover, so nothing disappears.
    val reviewed = remember(service.id, caseId) {
        ServicePapers.casesFor(context2, service.id).firstOrNull { it.id == caseId }
    }
    val reviewedDocs = reviewed?.papers?.map { it.name }.orEmpty()
    val docs = when {
        reviewedDocs.isNotEmpty() -> reviewedDocs
        variant != null && variant.docs.isNotEmpty() -> variant.docs
        else -> service.documents
    }
    val steps = if (variant != null && variant.steps.isNotEmpty()) variant.steps else service.steps
    // Explicit case-level unknown fees must not inherit a generic tariff for a different operation.
    val feeRows = ServiceCaseFlows.feesFor(service.fees, variant)
    // A case that publishes no fee at all says who sets it instead of borrowing the service
    // tariff (the under-15 passport must not print the adult 705).
    val feeUnpublished = variant?.feeUnpublished == true
    // The detail's own back row is the shared ScreenScaffold header now
    // («تفاصيل الخدمة», back, home logo); the list owns the scrolling.
    ScreenScaffold(TransitServicesChrome.tr("تفاصيل الخدمة"), nav, scroll = false, bottomClearance = false) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(top = RafeeqSpacing.xs, bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding()), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            item {
                RfCard {
                    ArabicSourceLabel("اسم الخدمة وبيانات التقديم")
                    Text(service.name, fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    if (flow != null) {
                        Spacer(Modifier.height(RafeeqSpacing.sm))
                        SectionTitle(TransitServicesChrome.tr("اختار حالتك"))
                        if (service.id == "id-card") MutedText(TransitServicesChrome.tr(eg.rafeeq.app.services.ServiceEligibility.ID_NOTICE))
                    ArabicSourceLabel("تفاصيل الحالة")
                    // Two equal columns, filled down the right one first (main, 27 Dec): a FlowRow sized every chip
                    // to its own text, so four cases came out as three ragged lines, the last one half empty with the
                    // hint stranded under it. RTL column-major: 1 top-right, 2 under it, 3 top-left, 4 under it.
                    // A lone case keeps its own width instead of half a row, and an odd tail spans the whole row
                    // rather than sitting beside a placeholder cell. The template is shared, so every service page
                    // gets the grid.
                    if (flow.cases.isNotEmpty()) {
                        val caseRows: List<List<Int>> = if (flow.cases.size == 1) listOf(listOf(0)) else {
                            val half = (flow.cases.size + 1) / 2
                            (0 until half).map { row -> listOfNotNull(row, (row + half).takeIf { it < flow.cases.size }) }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                            caseRows.forEach { caseRow ->
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                    caseRow.forEach { index ->
                                        val c = flow.cases[index]
                                        RfChip(
                                            TransitServicesChrome.tr(c.variantId?.let { ServiceCaseFlows.variantFor(service.id, it, content) }?.takeIf { it.publishedName }?.name ?: c.label),
                                            selected = c.id == caseId,
                                            modifier = when {
                                                caseRows.size == 1 && caseRow.size == 1 -> Modifier
                                                caseRow.size == 1 -> Modifier.fillMaxWidth()
                                                else -> Modifier.weight(1f).fillMaxHeight()
                                            },
                                        ) {
                                            val v = c.variantId?.let { ServiceCaseFlows.variantFor(service.id, it, content) }
                                            if (v?.goto != null) nav.push("service:${v.goto}")
                                            else { caseId = c.id; typeIdx = 0; saveChecklistCase(services, service.id, c.id) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (pickedCase == null) {
                        Spacer(Modifier.height(RafeeqSpacing.sm))
                        Text(TransitServicesChrome.tr("اختار حالتك الأول."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
                    }
                    }
                    if (casePicked && pickedCase?.hideDocs != true) {
                    // قناة التقديم بادج واحد بدل ما تكون جوه سطر نص (Muse، ٢٤ ديسمبر): أونلاين / مكتب /
                    // «أونلاين + مكتب». البادج بيتحدد من الحقول اللي الكتالوج بيشيلها — online وoffice —
                    // ومش بيطلع لما الاتنين فاضيين. ٢٦ بارتفاع، pill، بنفس لون البادجات في التطبيق.
                    run {
                        val chOnline = when (variant?.channel) {
                            "office" -> false
                            "online" -> true
                            else -> (variant?.online?.takeIf { it.isNotBlank() } ?: service.online)
                                .takeIf { it.isNotBlank() && AUDIT_MARKERS.none { m -> it.contains(m) } } != null
                        }
                        val chOffice = when (variant?.channel) {
                            "office" -> true
                            "online" -> false
                            else -> (variant?.office?.takeIf { it.isNotBlank() } ?: service.office)
                                .takeIf { it.isNotBlank() && AUDIT_MARKERS.none { m -> it.contains(m) } } != null
                        }
                        val chLabel = when {
                            chOnline && chOffice -> TransitServicesChrome.tr("أونلاين + مكتب")
                            chOnline -> TransitServicesChrome.tr("أونلاين")
                            chOffice -> TransitServicesChrome.tr("مكتب")
                            else -> ""
                        }
                        if (chLabel.isNotEmpty()) {
                            Spacer(Modifier.height(RafeeqSpacing.xs))
                            // Green means it can be done from the phone, red means it needs a visit (main, 24 Dec):
                            // the pill existed but said the channel in the same brand ink either way, so «أونلاين»
                            // and «مكتب» looked identical at a glance. Both channels keeps the neutral brand ink -
                            // it is neither a promise nor a warning.
                            val chInk = when {
                                chOnline && !chOffice -> p.brandDeep
                                !chOnline && chOffice -> p.dangerFill
                                else -> p.brandText
                            }
                            Text(
                                chLabel,
                                fontSize = RafeeqType.caption,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                fontWeight = FontWeight.SemiBold,
                                color = chInk,
                                maxLines = 1,
                                modifier = Modifier
                                    .heightIn(min = 26.dp)
                                    .background(p.selectedFill, RoundedCornerShape(percent = 50))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(RafeeqSpacing.sm))
                    // The submission line, and only the submission line: several variants carry an audit remark in
                    // the same field («لم نثبت طلب تجديد إلكتروني مكتمل»), which is a note to us, not a sentence for
                    // the person. It is kept, and shown under the submission line in caption size, never as the
                    // answer to «إزاي أقدّم».
                    val onlineRaw = variant?.online?.takeIf { it.isNotBlank() } ?: service.online
                    val onlineIsAudit = AUDIT_MARKERS.any { onlineRaw.contains(it) }
                    Text(
                        if (onlineIsAudit) TransitServicesChrome.tr("راجع الجهة الرسمية لمعرفة طريقة التقديم.")
                        else onlineRaw.ifBlank { TransitServicesChrome.tr("راجع الجهة الرسمية لمعرفة طريقة التقديم.") },
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    )
                    if (onlineIsAudit) Text(onlineRaw, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                    variant?.duration?.let { Text(TransitServicesChrome.tr("المدة: {duration}", mapOf("duration" to it)), fontSize = RafeeqType.caption) }
                    variant?.contentSources?.forEach { eg.rafeeq.app.datapacks.ContentAttribution(it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                        if (service.phone.isNotBlank()) RfAction(TransitServicesChrome.tr("اتصل"), onClick = {
                            runCatching {
                                context2.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + service.phone.filter { it.isDigit() || it == '+' })))
                            }
                        }, modifier = Modifier.weight(1f))
                        val official = service.link.ifBlank { service.sourceUrl }
                        if (official.startsWith("http")) RfAction(TransitServicesChrome.tr("الموقع الرسمي"), onClick = { services.urlOpener.open(official) }, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    eg.rafeeq.app.ui.kit.RfButtonSecondary(
                        text = TransitServicesChrome.tr("مشاركة ملخص الخدمة"),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val summary = eg.rafeeq.app.services.ServiceShareSummary.format(
                                service = service,
                                docs = docs,
                                steps = steps,
                                fees = variant?.fees?.ifEmpty { service.fees } ?: service.fees,
                                variantLabel = variant?.name,
                            )
                            runCatching {
                                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, service.name)
                                    putExtra(android.content.Intent.EXTRA_TEXT, summary)
                                }
                                context2.startActivity(android.content.Intent.createChooser(intent, TransitServicesChrome.tr("مشاركة ملخص الخدمة")))
                            }
                        },
                    )
                    val officeText = variant?.office?.takeIf { it.isNotBlank() } ?: service.office
                    if (officeText.isNotBlank()) {
                        // The marker means «do not claim this», so it means it for both flags (main, 24 Dec). The
                        // online line already refused to answer with an audit remark; the office line answered with
                        // it anyway. No row trips this today, which is why the asymmetry would have sat here until
                        // the first service whose office we could not verify.
                        val officeIsAudit = AUDIT_MARKERS.any { officeText.contains(it) }
                        Spacer(Modifier.height(RafeeqSpacing.sm))
                        // The label is the claim («this is where you submit»), so a remark never sits under it: the
                        // note stands on its own, in the same caption size and muted colour the online remark uses.
                        if (!officeIsAudit) Text(TransitServicesChrome.tr("مكان التقديم"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
                        Text(officeText, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = if (officeIsAudit) p.mutedText else androidx.compose.ui.graphics.Color.Unspecified)
                    }
                    // The office part, drawn only where the app can answer (main, 19 Dec): traffic and insurance
                    // compute the nearest from an official coordinate, passports and tax offices show their list
                    // with a maps search by name, and a service whose offices the app does not hold shows nothing
                    // instead of a button that opens an empty directory.
                    ServiceOfficeSection(services, service.id, service.name)
                    // المصدر وتاريخ آخر مراجعة في فوتر صغير تحت الصفحة (Muse، ٢٤ ديسمبر)، من الحقول اللي
                    // الكتالوج بيشيلها فعلًا: sourceTitle/source وcheckedAt. مفيش تاريخ مخترع — لو الحقل
                    // فاضي السطر ما بيتكتبش خالص.
                    // The clause names a source, so it never prints a URL (main's reviewer, 24 Dec): `sourceTitle`
                    // is the human name, while `source` can be a bare link, and a link belongs behind something
                    // tappable, never inline in a sentence. A row with no title has no source clause at all instead
                    // of a link in prose - no row does that today, which is exactly why it would ship unnoticed and
                    // surface on the first new service someone adds.
                    val footerSource = service.sourceTitle.takeIf { it.isNotBlank() && !it.startsWith("http") }
                    val footerBits = listOfNotNull(
                        footerSource?.takeIf { it.isNotBlank() }?.let { TransitServicesChrome.tr("المصدر: {src}", mapOf("src" to it)) },
                        service.checkedAt.takeIf { it.isNotBlank() }?.let { TransitServicesChrome.tr("آخر مراجعة: {d}", mapOf("d" to it)) },
                    )
                    if (footerBits.isNotEmpty()) {
                        Spacer(Modifier.height(RafeeqSpacing.md))
                        Text(
                            // The separator binds to the word before it (Ahmed, 24 Dec, D5-11): with a plain space a
                            // wrap at 320 could start the second line with a bare «·» and an orphaned fragment, which
                            // reads like a broken list. A no-break space on both sides keeps the dot at the end of the
                            // line it belongs to, and the design's inline separator is unchanged.
                            footerBits.joinToString("\u00A0·\u00A0"),
                            fontSize = RafeeqType.caption,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            color = p.mutedText,
                        )
                    }
                    // The two doors the directory used to carry on its face, where they belong: inside the page of
                    // the service the person is actually reading. They stay (Ahmed, 22 Dec) — each one now says
                    // what is behind it, with its icon and chevron, instead of two bare half-width buttons.
                    // Both descriptions are strings already in TransitServicesChrome (the checklist's own
                    // line and the offices search hint): no new copy, and the i18n files are not touched.
                    ServiceJourneyAndCalcSection(
                        services = services,
                        service = service,
                        docs = docs,
                        steps = steps,
                        fees = variant?.fees?.ifEmpty { service.fees } ?: service.fees,
                    )
                    Spacer(Modifier.height(RafeeqSpacing.sm))
                    Column(verticalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                        ServiceDoorBox(
                            iconRes = R.drawable.rf_services_file_text,
                            title = TransitServicesChrome.tr("قائمة الأوراق"),
                            description = TransitServicesChrome.tr("كل الأوراق والخطوات والرسوم في مكان واحد — علّم على اللي جهّزته."),
                            onClick = { nav.push("services-checklist") },
                        )
                        ServiceDoorBox(
                            iconRes = R.drawable.rf_transport_map_pin,
                            title = TransitServicesChrome.tr("دليل مواقع المكاتب"),
                            description = TransitServicesChrome.tr("ابحث باسم المكتب أو المحافظة أو العنوان..."),
                            onClick = { nav.open("offices", eg.rafeeq.app.offices.OfficeCats.routeFor(service.id)) },
                        )
                    }
                    Spacer(Modifier.height(RafeeqSpacing.sm))
                    // One reminder, on a date the person chose (Ahmed, 22 Dec, from his video): «ذكّرني كل يوم 9
                    // الصبح» was the app deciding both that it repeats and when. Now the date is picked, the
                    // reminder is one alarm at 09:00 on that date, and it can be edited or cancelled from here.
                    var reminderAt by remember(service.id) { mutableStateOf(ServiceReminders.armedAt(services, service.id)) }
                    var pickDate by remember(service.id) { mutableStateOf(false) }
                    val reminderDate = reminderAt?.takeIf { it > 0L }?.let {
                        java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                            .format(java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy"))
                    }
                    if (reminderDate != null) {
                        Text(
                            TransitServicesChrome.tr("تذكير في {date}", mapOf("date" to reminderDate)),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            fontWeight = FontWeight.SemiBold, color = p.brandText,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                        if (reminderDate == null) {
                            RfAction(
                                TransitServicesChrome.tr("ذكّرني بتاريخ"),
                                onClick = { pickDate = true },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            RfAction(
                                TransitServicesChrome.tr("تعديل التذكير"),
                                onClick = { pickDate = true },
                                modifier = Modifier.weight(1f),
                                family = RfActionFamily.Secondary,
                            )
                            RfAction(
                                TransitServicesChrome.tr("إلغاء التذكير"),
                                onClick = { ServiceReminders.cancel(services, service.id); reminderAt = null },
                                modifier = Modifier.weight(1f),
                                family = RfActionFamily.Secondary,
                            )
                        }
                    }
                    if (pickDate) {
                        val picker = androidx.compose.material3.rememberDatePickerState()
                        androidx.compose.material3.DatePickerDialog(
                            onDismissRequest = { pickDate = false },
                            confirmButton = {
                                RfAction(TransitServicesChrome.tr("اختار"), family = RfActionFamily.Quiet, onClick = {
                                    picker.selectedDateMillis?.let { ms ->
                                        val day = java.time.Instant.ofEpochMilli(ms)
                                            .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                                        val at = day.atTime(9, 0)
                                            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                                        if (ServiceReminders.arm(services, service, at)) reminderAt = at
                                    }
                                    pickDate = false
                                })
                            },
                            dismissButton = {
                                RfAction(TransitServicesChrome.tr("إلغاء"), family = RfActionFamily.Quiet, onClick = { pickDate = false })
                            },
                        ) { eg.rafeeq.app.ui.kit.ArabicDatePicker(state = picker) }
                    }
                    }
                }
            }
            // A case with no papers of its own shows its notice and nothing else. The retired under-15 ID
            // option is no longer selectable; eligibility is an informational line above the chooser.
            // Instinct 2026-12-09, answer 3: hide «ضيف لمشاويري» while this notice-only state shows.
            // Native has no trips button on this screen at all (no trip basket is ported), so there is
            // nothing to hide here — if one is ever added, gate it on this same state.
            if (pickedCase != null && pickedCase.notice != null && pickedCase.hideDocs) item {
                RfCard {
                    ArabicSourceLabel("التنبيه — المصدر بالعربية")
                    Text(pickedCase.notice, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                }
            }
            if (casePicked && !(pickedCase != null && pickedCase.hideDocs)) {
                if (feeUnpublished) item {
                    SectionTitle(TransitServicesChrome.tr("الرسوم المنشورة"))
                    RfCard {
                        ArabicSourceLabel("التنبيه — المصدر بالعربية")
                        Text(
                            variant?.feeNote ?: TransitServicesChrome.tr("الرسم بيتحدد من الجهة، ومش منشور عندنا."),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        )
                    }
                } else if (feeRows.isNotEmpty()) item {
                    SectionTitle(TransitServicesChrome.tr("الرسوم المنشورة"))
                    RfCard {
                        ArabicSourceLabel("أنواع الرسوم وقيمها — المصدر بالعربية")
                        // The type step is the fee-options step: with several fee rows the user picks a type
                        // first and sees its price; with one row there is no type to pick.
                        if (feeRows.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                feeRows.forEachIndexed { i, fee ->
                                    RfChip(TransitServicesChrome.tr(fee.label), selected = i == typeIdx, onClick = { typeIdx = i })
                                }
                            }
                            Spacer(Modifier.height(RafeeqSpacing.sm))
                            FeeLine(feeRows[typeIdx.coerceIn(feeRows.indices)], service.feesReadAt ?: service.checkedAt, service.sourceDate, service.sourceTitle)
                        } else {
                            feeRows.forEach { fee -> FeeLine(fee, service.feesReadAt ?: service.checkedAt, service.sourceDate, service.sourceTitle) }
                        }
                        // Item 13 (2026-12-09): the fees stay, the source pointer moves to «مصادر المعلومات».
                        // Instinct 2026-12-09, answer 4: the DATES now show under each fee line above — the
                        // source date plus our reading date — while the source itself stays in «مصادر المعلومات».
                    }
                }
                // Papers only (muse, 23 Dec): some cases carry a reviewer's remark in the papers list («… راجع نوع
                // رخصتك», «صفحة السداد مكتوب فيها …»). A remark is not a paper a person can prepare, so it is not
                // drawn here; when nothing real is left the section does not appear at all.
                val papers = docs.filterNot { it.isRemarkNotPaper() }
                if (papers.isNotEmpty()) item {
                    // A checklist, not a numbered wall (web parity): tick each paper as it is ready,
                    // persisted per service+case so leaving and returning keeps the ticks.
                    var have by remember(service.id, caseId) { mutableStateOf(loadDocHave(services)) }
                    val doneCount = papers.count { have[docKey(service.id, caseId, it)] == true }
                    SectionTitle(TransitServicesChrome.tr("الأوراق المطلوبة"))
                    RfCard {
                        Text(
                            if (doneCount == papers.size) TransitServicesChrome.tr("أوراقك كلها متعلّم عليها. راجع الرسوم قبل الدفع، لأنها بتتغير.")
                            else TransitServicesChrome.tr("جهّزت {done} من {total}", mapOf("done" to (doneCount), "total" to (papers.size))),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText,
                        )
                        ArabicSourceLabel("قائمة الأوراق — المصدر بالعربية")
                        papers.forEachIndexed { index, doc ->
                            val key = docKey(service.id, caseId, doc)
                            val checked = have[key] == true
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // The tick keeps its own target; the paper's own text opens its page (19 Dec), the
                                // same two-answer row the web checklist draws.
                                Box(
                                    Modifier.size(FusionTokens.minTarget)
                                        .semantics { contentDescription = doc }
                                        .toggleable(value = checked, role = Role.Checkbox) {
                                            have = have + (key to !checked)
                                            saveDocHave(services, have)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    eg.rafeeq.app.ui.kit.RfCheckbox(checked = checked, onCheckedChange = null, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(RafeeqSpacing.xs))
                                Row(
                                    Modifier.weight(1f).heightIn(min = FusionTokens.checklistRow)
                                        .clickable(role = Role.Button) { nav.push(PaperGuide.route(service.id, caseId, index)) },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        doc, fontSize = RafeeqType.caption,
                                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                        textDecoration = if (checked) TextDecoration.LineThrough else null,
                                        color = if (checked) p.mutedText else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(RafeeqSpacing.xs))
                                    Icon(
                                        painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right),
                                        contentDescription = TransitServicesChrome.tr("فتح"),
                                        modifier = Modifier.size(16.dp), tint = p.mutedText,
                                    )
                                }
                            }
                        }
                    }
                    // Share the papers list itself as a clean card; the person's own
                    // ticks stay on the device and never travel with it.
                    Spacer(Modifier.height(RafeeqSpacing.sm))
                    ShareResultButton(TransitServicesChrome.tr("شارك الأوراق"), kind = "service") {
                        // The same office the screen shows (build review, 25 Dec): the card above prefers the
                        // picked case variant's office and falls back to the service's, while the share always sent
                        // the service's - so a shared card could name an office the person was not looking at.
                        ShareCards.servicePapers(
                            service.name,
                            docs,
                            variant?.office?.takeIf { it.isNotBlank() } ?: service.office,
                            english = Strings.lang == "en"
                        )
                    }
                } else item {
                    // No papers is two different facts (web docsNotice): reference = nothing to file;
                    // gap = papers exist on the official page, not extracted yet. Never silent.
                    SectionTitle(TransitServicesChrome.tr("الأوراق المطلوبة"))
                    RfCard {
                        if (service.noDocs == "reference" && service.noDocsLine.isNotBlank()) {
                            ArabicSourceLabel("التنبيه — المصدر بالعربية")
                        }
                        Text(
                            when (service.noDocs) {
                                "reference" -> service.noDocsLine.ifBlank { TransitServicesChrome.tr("الخدمة دي مرجع: مفيش ورق بيتقدم فيها، والأرقام المنشورة هي المعلومة.") }
                                "gap" -> TransitServicesChrome.tr("الصفحة الرسمية بتذكر مستندات للخدمة دي، ولسه ما نقلناهاش هنا؛ راجع الصفحة الرسمية قبل ما تروح.")
                                else -> TransitServicesChrome.tr("الأوراق المطلوبة مش منشورة في الصفحة الرسمية اللي قريناها؛ راجع الجهة قبل ما تروح.")
                            },
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        )
                    }
                }
                // Conditions are not papers (main/Ahmed, 23 Dec: «الورقة ≠ الشرط»). The catalogue used to carry
                // «خطاب من التأمينات لو بتشتغل في القطاع الخاص» and «عقد موثق لو بتغيّر محل الإقامة» inside the
                // papers list, so a person was asked to prepare something nobody can prepare. They live in their own
                // section now, drawn as sentences with a marker of what kind of condition they are - never as a tick
                // box, because a condition is not a task you complete.
                val conditionList = reviewed?.conditions?.takeIf { it.isNotEmpty() } ?: service.conditions
                if (conditionList.isNotEmpty()) item {
                    SectionTitle(TransitServicesChrome.tr("شروط لازم تعرفها"))
                    RfCard {
                        ArabicSourceLabel("الشروط — المصدر بالعربية")
                        conditionList.forEach { c ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                                Box(
                                    Modifier.size(6.dp).padding(top = 6.dp)
                                        .background(p.brandText, RoundedCornerShape(50)),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    c.text, fontSize = RafeeqType.caption,
                                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                // The values the request needs, not documents (main, 23 Dec: «الرقم القومي لجميع أطراف التوكيل» is a
                // field you fill, not a paper you bring). Kept out of the papers list so a checklist row is always
                // something a person can hold.
                val requestData = reviewed?.dataFields.orEmpty()
                if (requestData.isNotEmpty()) item {
                    SectionTitle(TransitServicesChrome.tr("بيانات الطلب"))
                    RfCard {
                        requestData.forEach { field ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                                Text(
                                    "•", color = p.mutedText,
                                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    field.name + if (field.what.isNotBlank() && field.what != field.name) " — " + field.what else "",
                                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                if (steps.isNotEmpty()) item {
                    SectionTitle(TransitServicesChrome.tr("تعمل إيه؟"))
                    RfCard {
                        ArabicSourceLabel("خطوات التنفيذ — المصدر بالعربية")
                        steps.forEachIndexed { index, step ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                                Box(
                                    Modifier
                                        // ٢٤dp كانت أرضية صلبة والقلم بيكبر مع مقياس الخط، فالرقم كان بيتقطع عند 200%. الأرضية
                                        // فضلت ٢٤ (نفس شكل الشبكة) والعلبة بقت تكبر مع الكلمة بدل ما تقصها.
                                        .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                                        .background(p.brand.copy(alpha = .12f), RoundedCornerShape(RafeeqRadius.small))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(ArabicDigits.of(index + 1), color = p.brandText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(step, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (casePicked && (variant?.note?.isNotBlank() == true || service.note.isNotBlank())) item {
                SectionTitle(TransitServicesChrome.tr("ملاحظات"))
                Spacer(Modifier.height(8.dp))
                RfCard {
                    ArabicSourceLabel("الملاحظات — المصدر بالعربية")
                    // Bullets, not a paragraph (main, 19 Dec): a note is a list of things to know, and a wall of
                    // text in a caption size is the one shape nobody reads. One sentence per line, marked.
                    if (variant?.note?.isNotBlank() == true) NoteBullets(variant.note)
                    if (service.note.isNotBlank()) {
                        if (variant?.note?.isNotBlank() == true) Spacer(Modifier.height(RafeeqSpacing.sm))
                        NoteBullets(service.note)
                    }
                }
            }
            // Contextual report, same moderation queue; do not read 50 account
            // suggestions on every detail opened. History lives in Support.
            item(key = "service-suggestion:${service.id}:${caseId.orEmpty()}") {
                eg.rafeeq.app.suggestions.ui.SuggestionQueueCard(
                    sender = suggestionWiring.sender,
                    source = null,
                    unavailableLine = eg.rafeeq.app.i18n.ProductsSearchAssistantChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_UNAVAILABLE),
                    initialType = "error",
                    target = eg.rafeeq.app.suggestions.SuggestionQueue.Target(
                        kind = "service", id = service.id,
                        label = (service.name + (pickedCase?.label?.let { " · $it" } ?: "")).take(120),
                    ),
                )
            }
        }
    }
}

/**
 * «قائمة الأوراق» (Ahmed via Instinct relay, 2026-12-19): every government
 * service's papers, steps and fees gathered in one checklist inside
 * «خلّص ورقك», instead of opening each service on its own. Search and the
 * directory's own categories (the service `source`) sit on top; each service
 * is a collapsed card with its «جهّزت X من Y» counter and progress, expanding
 * to the papers checklist, the numbered steps and the published fees.
 *
 * The ticks are the SAME store and keys as the per-service detail checklist
 * ([DOC_HAVE_KEY] + [docKey]: serviceId|caseId|doc.hashCode()), so ticking a
 * paper here shows ticked on the service page and the other way round.
 * A service with a case flow keeps its cases apart: no counter and no papers
 * until a case is picked inside the card (the base lists mix the cases),
 * and the picked case is remembered ([CHECKLIST_CASE_KEY]) so the counter
 * means something on return; the detail page opens on that same case.
 * A service with no document list says so honestly and still shows its
 * steps and fees — papers are never invented to fill the card.
 */
@Composable
private fun ServiceChecklistScreen(catalog: List<GovernmentService>, services: AppServices, nav: Nav) {
    val p = LocalRafeeq.current
    var query by rememberSaveable { mutableStateOf("") }
    var selectedSource by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var have by remember { mutableStateOf(loadDocHave(services)) }
    var caseSelections by remember { mutableStateOf(loadChecklistCases(services)) }
    val sources = remember(catalog) { catalog.map { it.source }.filter { it.isNotBlank() }.distinct().sorted() }
    // Same debounced search as the directory: name, category, or an alias.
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
    ScreenScaffold(TransitServicesChrome.tr("قائمة الأوراق"), nav, scroll = false, bottomClearance = false) {
        // Bounded Box + fillMaxSize list, the directory shape that scrolls;
        // the scaffold already pads 16dp on both sides (full width, no side
        // lane), and the list carries the 96dp bottom clearance itself.
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = androidx.compose.foundation.lazy.rememberLazyListState(),
            userScrollEnabled = true,
            contentPadding = PaddingValues(bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
        if (Strings.lang == "en" && filtered.isNotEmpty()) item {
            ArabicSourceLabel("أسماء الخدمات والمكاتب والتصنيفات")
        }
        item {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
            placeholder = { Text(TransitServicesChrome.tr("دوّر على خدمة أو إجراء"), fontSize = RafeeqType.caption) },
            leadingIcon = { Icon(painterResource(R.drawable.rf_search), contentDescription = TransitServicesChrome.tr("بحث"), modifier = Modifier.size(20.dp)) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
        }
        item {
        // Category chips in one scrollable row; the end-edge fade is the cue
        // that more chips sit past the cut — never a chip sliced with no sign.
        Box(Modifier.fillMaxWidth()) {
            LazyRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap),
                // The end padding is exactly the fade's width, so at rest no
                // chip ever sits under the opaque edge of the fade.
                contentPadding = PaddingValues(end = 24.dp),
            ) {
                item {
                    RfChip(TransitServicesChrome.tr("الكل"), selected = selectedSource == null, onClick = { selectedSource = null })
                }
                items(sources, key = { it }) { source ->
                    RfChip(TransitServicesChrome.tr(source), selected = selectedSource == source, onClick = {
                        selectedSource = if (selectedSource == source) null else source
                    })
                }
            }
            val fadeTo = MaterialTheme.colorScheme.background
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            Box(
                Modifier.align(Alignment.CenterEnd).width(24.dp).height(FusionTokens.minTarget)
                    .background(
                        Brush.horizontalGradient(
                            if (rtl) listOf(fadeTo, Color.Transparent) else listOf(Color.Transparent, fadeTo)
                        )
                    )
            )
        }
        }
        item {
        // One title (removal list v3, item 5): the scaffold already says «قائمة الأوراق», and a second heading
        // under the chips said it again. Only the count stays, and the content starts one row higher.
        Text(
            TransitServicesChrome.tr("{count} خدمة", mapOf("count" to (filtered.size))),
            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = p.brandText, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        }
        if (filtered.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(TransitServicesChrome.tr("ملقيناش خدمة بالاسم ده"), fontWeight = FontWeight.Bold)
                Text(TransitServicesChrome.tr("جرّب كلمة تانية أو اسم الجهة."), fontSize = RafeeqType.caption)
            }
        } else {
            items(filtered, key = { it.id }) { service ->
                ChecklistCard(
                    service = service,
                    services = services,
                    nav = nav,
                    have = have,
                    caseId = caseSelections[service.id],
                    expanded = expandedId == service.id,
                    onExpandToggle = { expandedId = if (expandedId == service.id) null else service.id },
                    onToggleDoc = { key, checked ->
                        have = have + (key to checked)
                        saveDocHave(services, have)
                    },
                    onSelectCase = { picked ->
                        caseSelections = saveChecklistCase(services, service.id, picked)
                    },
                )
            }
        }
        }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ChecklistCard(
    service: GovernmentService,
    services: AppServices,
    nav: Nav,
    have: Map<String, Boolean>,
    caseId: String?,
    expanded: Boolean,
    onExpandToggle: () -> Unit,
    onToggleDoc: (String, Boolean) -> Unit,
    onSelectCase: (String) -> Unit,
) {
    val content = eg.rafeeq.app.datapacks.AppContentStore.current()
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    // The detail page's own resolution, reused exactly: a picked case's
    // variant lists win, empty variant lists inherit the service record's.
    val flow = ServiceCaseFlows.flowFor(service.id)
    val pickedCase = flow?.cases?.firstOrNull { it.id == caseId }
    val variant = pickedCase?.variantId?.let { ServiceCaseFlows.variantFor(service.id, it, content) }
    val caseReady = flow == null || pickedCase != null
    val noticeOnly = pickedCase != null && pickedCase.notice != null && pickedCase.hideDocs
    // The context is read outside the remember block: a composable call inside a remember calculation is a
    // compile error (compile-check 51401206832, line 970), and the reader only needs it to open the asset.
    val reviewCtx = androidx.compose.ui.platform.LocalContext.current
    val reviewed = remember(service.id, caseId, reviewCtx) {
        ServicePapers.casesFor(reviewCtx, service.id).firstOrNull { it.id == caseId }
    }
    val docs = if (caseReady && !noticeOnly) {
        val reviewedDocs = reviewed?.papers?.map { it.name }.orEmpty()
        when {
            reviewedDocs.isNotEmpty() -> reviewedDocs
            variant != null && variant.docs.isNotEmpty() -> variant.docs
            else -> service.documents
        }
    } else emptyList()
    val steps = if (caseReady && !noticeOnly) {
        if (variant != null && variant.steps.isNotEmpty()) variant.steps else service.steps
    } else emptyList()
    val doneCount = docs.count { have[docKey(service.id, caseId, it)] == true }
    val counter = when {
        flow != null && pickedCase == null -> TransitServicesChrome.tr("اختار حالتك الأول عشان تظهر أوراقك")
        noticeOnly -> TransitServicesChrome.tr("مفيش أوراق للحالة دي")
        docs.isNotEmpty() -> TransitServicesChrome.tr("جهّزت {done} من {total}", mapOf("done" to (doneCount), "total" to (docs.size)))
        service.noDocs == "reference" -> TransitServicesChrome.tr("خدمة مرجعية — مفيش ورق بيتقدم فيها")
        else -> TransitServicesChrome.tr("لسه مفيش قائمة أوراق منشورة للخدمة دي")
    }
    RfCard {
        // Collapsed header: one merged 48dp+ target; the chevron sits in its
        // own 48dp box and turns down/up with the state (the existing
        // chevron drawable rotated, no new asset guessed).
        Row(
            Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget)
                .semantics(mergeDescendants = true) {
                    stateDescription = TransitServicesChrome.tr(if (expanded) "مفتوحة" else "مطوية")
                }
                .clickable(role = Role.Button) { onExpandToggle() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                // Service name/category are Arabic source data: they read RTL
                // in both languages, like the directory card; the counter and
                // progress below are chrome and follow the interface.
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(service.name, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                        if (service.source.isNotBlank()) Text(
                            TransitServicesChrome.tr(service.source),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText,
                        )
                    }
                }
                // Open with two papers or more, the gauge below says this in large; the header does not say it twice.
                val gaugeShown = expanded && docs.size >= 2
                if (!gaugeShown) Text(counter, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText)
                if (docs.isNotEmpty() && !gaugeShown) {
                    Box(
                        Modifier.fillMaxWidth().height(6.dp)
                            .background(if (dark) p.nightLine else p.line, RoundedCornerShape(RafeeqRadius.small))
                    ) {
                        Box(
                            Modifier.fillMaxWidth(doneCount.toFloat() / docs.size).height(6.dp)
                                .align(Alignment.CenterStart)
                                .background(p.brand, RoundedCornerShape(RafeeqRadius.small))
                        )
                    }
                }
            }
            Spacer(Modifier.width(RafeeqSpacing.sm))
            Box(Modifier.size(FusionTokens.minTarget), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp).rotate(if (expanded) 90f else -90f),
                    tint = p.brandText,
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            // A reveal with no spec at all: the default 300ms and no reduce-motion path (22 Dec).
            enter = fadeIn(animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE)) +
                slideInVertically(
                    animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE),
                    initialOffsetY = { 8 },
                ),
            exit = fadeOut(animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
                // «الأفق» (30 Dec): the papers as a half-circle - one dot per paper, filled as it is ready.
                if (docs.size >= 2) {
                    val left = docs.size - doneCount
                    eg.rafeeq.app.ui.kit.HorizonGauge(
                        fraction = doneCount.toFloat() / docs.size, steps = docs.size.coerceAtMost(12), doneSteps = doneCount.coerceAtMost(12),
                        height = 120.dp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                        description = counter,
                    ) {
                        Text(TransitServicesChrome.tr("جهّزت {done} من {total}", mapOf("done" to doneCount, "total" to docs.size)),
                            fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.Bold,
                            color = eg.rafeeq.app.ui.kit.Hz.ink)
                        Text(if (left == 0) TransitServicesChrome.tr("ورقك كامل، تقدر تروح") else TransitServicesChrome.tr("فاضل {n} وتروح", mapOf("n" to left)),
                            fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), color = eg.rafeeq.app.ui.kit.Hz.muted)
                    }
                }
                if (flow != null) {
                    Text(TransitServicesChrome.tr("اختار حالتك"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
                    if (service.id == "id-card") MutedText(TransitServicesChrome.tr(eg.rafeeq.app.services.ServiceEligibility.ID_NOTICE))
                    ArabicSourceLabel("تفاصيل الحالة")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        flow.cases.forEach { c ->
                            RfChip(TransitServicesChrome.tr(c.variantId?.let { ServiceCaseFlows.variantFor(service.id, it, content) }?.takeIf { it.publishedName }?.name ?: c.label), selected = c.id == caseId, onClick = {
                                val v = c.variantId?.let { ServiceCaseFlows.variantFor(service.id, it, content) }
                                if (v?.goto != null) nav.push("service:${v.goto}")
                                else onSelectCase(c.id)
                            })
                        }
                    }
                }
                variant?.contentSources?.forEach { eg.rafeeq.app.datapacks.ContentAttribution(it) }
                if (noticeOnly) {
                    ArabicSourceLabel("التنبيه — المصدر بالعربية")
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                    ) {
                        // noticeOnly already proved notice != null; the safe call
                        // keeps that proof without a smart-cast the compiler
                        // cannot make on a delegated/computed value.
                        pickedCase?.notice?.let { notice ->
                            Text(notice, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                        }
                    }
                } else if (!caseReady) {
                    Text(TransitServicesChrome.tr("اختار حالتك الأول."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                } else {
                    Text(TransitServicesChrome.tr("الأوراق المطلوبة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
                    if (docs.isNotEmpty()) {
                        ArabicSourceLabel("قائمة الأوراق — المصدر بالعربية")
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                        ) {
                            Column {
                                docs.forEachIndexed { index, doc ->
                                    val key = docKey(service.id, caseId, doc)
                                    val checked = have[key] == true
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        // Same row as the service page: the tick on its own, the paper opens its page.
                                        Box(
                                            Modifier.size(FusionTokens.minTarget)
                                                .semantics { contentDescription = doc }
                                                .toggleable(value = checked, role = Role.Checkbox) { onToggleDoc(key, !checked) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            eg.rafeeq.app.ui.kit.RfCheckbox(checked = checked, onCheckedChange = null, modifier = Modifier.size(24.dp))
                                        }
                                        Spacer(Modifier.width(RafeeqSpacing.xs))
                                        Row(
                                            Modifier.weight(1f).heightIn(min = FusionTokens.checklistRow)
                                                .clickable(role = Role.Button) { nav.push(PaperGuide.route(service.id, caseId, index)) },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                doc, fontSize = RafeeqType.caption,
                                                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                                textDecoration = if (checked) TextDecoration.LineThrough else null,
                                                color = if (checked) p.mutedText else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(RafeeqSpacing.xs))
                                            Icon(
                                                painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right),
                                                contentDescription = TransitServicesChrome.tr("فتح"),
                                                modifier = Modifier.size(16.dp), tint = p.mutedText,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (doneCount == docs.size) Text(
                            TransitServicesChrome.tr("أوراقك كلها متعلّم عليها. راجع الرسوم قبل الدفع، لأنها بتتغير."),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.brandText, fontWeight = FontWeight.Bold,
                        )
                    } else {
                        // No papers is two different facts, exactly as the
                        // detail page tells them; never a silent blank.
                        if (service.noDocs == "reference" && service.noDocsLine.isNotBlank()) {
                            ArabicSourceLabel("التنبيه — المصدر بالعربية")
                        }
                        Text(
                            when (service.noDocs) {
                                "reference" -> service.noDocsLine.ifBlank { TransitServicesChrome.tr("الخدمة دي مرجع: مفيش ورق بيتقدم فيها، والأرقام المنشورة هي المعلومة.") }
                                "gap" -> TransitServicesChrome.tr("الصفحة الرسمية بتذكر مستندات للخدمة دي، ولسه ما نقلناهاش هنا؛ راجع الصفحة الرسمية قبل ما تروح.")
                                else -> TransitServicesChrome.tr("الأوراق المطلوبة مش منشورة في الصفحة الرسمية اللي قريناها؛ راجع الجهة قبل ما تروح.")
                            },
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        )
                    }
                    Text(TransitServicesChrome.tr("تعمل إيه؟"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
                    if (steps.isNotEmpty()) {
                        ArabicSourceLabel("خطوات التنفيذ — المصدر بالعربية")
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                        ) {
                            Column {
                                steps.forEachIndexed { index, step ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                                        Box(
                                            Modifier
                                                // ٢٤dp كانت أرضية صلبة والقلم بيكبر مع مقياس الخط، فالرقم كان بيتقطع عند 200%. الأرضية
                                                // فضلت ٢٤ (نفس شكل الشبكة) والعلبة بقت تكبر مع الكلمة بدل ما تقصها.
                                                .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                                                .background(p.brand.copy(alpha = .12f), RoundedCornerShape(RafeeqRadius.small))
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(ArabicDigits.of(index + 1), color = p.brandText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(step, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        Text(TransitServicesChrome.tr("مفيش خطوات منشورة للخدمة دي لسه."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                    }
                    Text(TransitServicesChrome.tr("الرسوم المنشورة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
                    // The detail page's fee resolution, applied here too (review, 22 Dec): this card printed the
                    // service tariff whatever case was picked, so «جواز أقل من ١٥ سنة» showed the adult 705 and
                    // «بدل فاقد» the issue fee it does not pay. A case with its own rows wins; a case that publishes
                    // no fee says who sets it instead of borrowing a number.
                    val feeRows = ServiceCaseFlows.feesFor(service.fees, variant)
                    if (variant?.feeUnpublished == true) {
                        Text(
                            variant.feeNote ?: TransitServicesChrome.tr("الرسم بيتحدد من الجهة، ومش منشور عندنا."),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            color = p.mutedText,
                        )
                    } else if (feeRows.isNotEmpty()) {
                        ArabicSourceLabel("أنواع الرسوم وقيمها — المصدر بالعربية")
                        // Every published fee row, gathered: this screen is the
                        // whole picture, so no type picker hides a price here.
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                        ) {
                            Column {
                                feeRows.forEach { fee ->
                                    FeeLine(fee, service.feesReadAt ?: service.checkedAt, service.sourceDate, service.sourceTitle)
                                }
                            }
                        }
                    } else {
                        Text(TransitServicesChrome.tr("مفيش رسوم منشورة للخدمة دي لسه."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                    }
                    if (variant?.note?.isNotBlank() == true || service.note.isNotBlank()) {
                        Text(TransitServicesChrome.tr("ملاحظات"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
                        ArabicSourceLabel("الملاحظات — المصدر بالعربية")
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                                // Notes read as points, not as one paragraph (review, 19 Dec): a service note is
                                // several separate facts — a condition, a fee caveat, a route — and a wall of running
                                // text hides all of them. NoteBullets already drew that; this page was the one place
                                // still printing the paragraph.
                                variant?.note?.takeIf { it.isNotBlank() }?.let { NoteBullets(it) }
                                if (service.note.isNotBlank()) NoteBullets(service.note)
                            }
                        }
                    }
                }
                // The official page and the full service page stay one tap
                // away; source names/dates keep living in «مصادر المعلومات»
                // (Ahmed, 2026-12-14), never as filler beside the fees.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                    RfAction(TransitServicesChrome.tr("افتح تفاصيل الخدمة"), onClick = { nav.push("service:${service.id}") }, modifier = Modifier.weight(1f), family = RfActionFamily.Secondary)
                    val official = service.link.ifBlank { service.sourceUrl }
                    if (official.startsWith("http")) RfAction(TransitServicesChrome.tr("الموقع الرسمي"), onClick = { services.urlOpener.open(official) }, modifier = Modifier.weight(1f))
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
            fee.price?.let { price -> Text(price, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        when (fee.state) {
            "undated" -> Text(TransitServicesChrome.tr("صفحة بلا تاريخ"), fontSize = RafeeqType.caption, color = p.goldText)
            // Item 13 (2026-12-09): the fee state stays, the source name does not.
            // The data's own sentence for these rows is «الرسم الحالي والإجمالي غير متحققين؛ راجع اللوحة المعلنة»:
            // the authority does publish the figure, we have not confirmed it. Saying «مش منشورة» would be a claim
            // we cannot prove, so the tag says what is true (Ahmed, 19 Dec).
            "unconfirmed" -> Text(TransitServicesChrome.tr("مش متحقق"), fontSize = RafeeqType.caption, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
            "not_published" -> Text(TransitServicesChrome.tr("مش منشورة"), fontSize = RafeeqType.caption, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
            "missing" -> Text(TransitServicesChrome.tr("مفيش قيمة منشورة"), fontSize = RafeeqType.caption, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText)
        }
        // Ahmed 2026-12-14: no source/date filler beside fees — sources live only in
        // «حسابي» > «مصادر المعلومات». The fee and its state tag above stay.
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
    }
}

private const val DOC_HAVE_KEY = "rfq_svc_have"
internal fun docKey(serviceId: String, caseId: String?, doc: String) = "$serviceId|${caseId ?: ""}|${doc.hashCode()}"
private fun loadDocHave(services: AppServices): Map<String, Boolean> = runCatching {
    val o = JSONObject(services.store.get(DOC_HAVE_KEY) ?: "{}")
    o.keys().asSequence().associateWith { o.optBoolean(it) }
}.getOrDefault(emptyMap())
private fun saveDocHave(services: AppServices, have: Map<String, Boolean>) {
    val o = JSONObject()
    have.forEach { (k, v) -> if (v) o.put(k, true) }
    services.store.set(DOC_HAVE_KEY, o.toString())
}

// The case a person picked for a flow service, shared by «قائمة الأوراق»
// and the detail page so neither asks again what the other already knows.
// Only the case id is stored; the ticks themselves stay in DOC_HAVE_KEY.
private const val CHECKLIST_CASE_KEY = "rfq_svc_checklist_case"
private fun loadChecklistCases(services: AppServices): Map<String, String> = runCatching {
    val o = JSONObject(services.store.get(CHECKLIST_CASE_KEY) ?: "{}")
    o.keys().asSequence().associateWith { o.optString(it) }.filter { (serviceId, caseId) ->
        caseId.isNotBlank() && !eg.rafeeq.app.services.ServiceEligibility.isRetiredCase(serviceId, caseId)
    }
}.getOrDefault(emptyMap())
private fun saveChecklistCase(services: AppServices, serviceId: String, caseId: String): Map<String, String> {
    val next = loadChecklistCases(services) + (serviceId to caseId)
    val o = JSONObject()
    next.forEach { (k, v) -> o.put(k, v) }
    services.store.set(CHECKLIST_CASE_KEY, o.toString())
    return next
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

/**
 * The online / visit badge (Ahmed, 19 Dec). Green: the service is done online. Red: it needs a visit. Nothing at all
 * when the table has no row or its row says unknown — an unread service is not an «أوفلاين» service.
 */
@Composable
internal fun OnlineBadge(status: eg.rafeeq.app.services.ServiceOnline.Status?) {
    val p = LocalRafeeq.current
    val dark = eg.rafeeq.app.ui.theme.LocalIsDark.current
    // The tint is the TEXT colour on a 14% wash of itself, so it has to clear 4.5:1 against that wash, not against the
    // page: amber #F4B942 measured 1.64:1 and green #1E8E5A 3.49:1 (review, 19 Dec). Amber-700 and a deeper green
    // clear it on the light wash; the dark theme keeps the light tones it already read with.
    val (label, tint) = when (status) {
        eg.rafeeq.app.services.ServiceOnline.Status.ONLINE ->
            TransitServicesChrome.tr("أونلاين") to if (dark) androidx.compose.ui.graphics.Color(0xFF6EDCAA) else androidx.compose.ui.graphics.Color(0xFF146B44)
        // Sun, not green and not red: the request starts online and ends at a counter, and either single colour
        // would be a half-truth.
        eg.rafeeq.app.services.ServiceOnline.Status.ONLINE_THEN_VISIT ->
            TransitServicesChrome.tr("أونلاين ثم زيارة") to if (dark) androidx.compose.ui.graphics.Color(0xFFFCD34D) else androidx.compose.ui.graphics.Color(0xFFB45309)
        eg.rafeeq.app.services.ServiceOnline.Status.VISIT -> TransitServicesChrome.tr("زيارة") to p.danger
        else -> return
    }
    Text(
        label,
        fontSize = RafeeqType.caption,
        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        fontWeight = FontWeight.Bold,
        color = tint,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/**
 * A note as its sentences, one per line with a mark (main, 19 Dec): the notes are lists of conditions, and a single
 * paragraph of them reads as a wall. The text is never rewritten — only split where the source already ended a
 * sentence — so nothing is added and nothing is lost.
 */
@Composable
internal fun NoteBullets(text: String) {
    val p = LocalRafeeq.current
    // «؛» و«·» فواصل بين بنود، مش جوه بند (main، ٢٤ ديسمبر): الوصف كان بيتعرض فقرة واحدة فيها القنوات
    // والمدة و«٧٢ ساعة» كلها، فمحدش بيقراها. كل بند على سطر — مفيش كلمة اتزادت أو اتشالت أو اتغيرت.
    // «.» و«،» بيتقسموا بس لو بعدهم مسافة، لأنهم ممكن يجوا جوه جملة واحدة.
    val parts = text.split(Regex("(?<=[؛·])\\s*|(?<=[.،])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (part in parts) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("•", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.brandText)
            Text(part, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.weight(1f))
        }
    }
}

/**
 * A reviewer's remark, not a paper (muse, 23 Dec). The published pages sometimes answer with a sentence about what
 * the page does not say; that sentence is evidence for us, never a document the person prepares.
 */
private fun String.isRemarkNotPaper(): Boolean {
    val t = trim()
    return t.contains("راجع") || t.contains("مكتوب فيها") || t.contains("بحسب قائمة الصفحة") ||
        t.contains("لا يوجد مستندات") || t.contains("حسب النص المنشور") || t.contains("مش منشورة")
}
