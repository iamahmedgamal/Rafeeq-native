@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.schools.NoSchoolsSource
import eg.rafeeq.app.schools.SchoolsCache
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.SchoolsLogic.School
import eg.rafeeq.app.schools.SchoolsSource
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.util.HamzaFix
import kotlinx.coroutines.launch
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * دليل المدارس, built to docs/benchmark-spec.md (lane F). Strings live in SchoolsCopy, state in
 * SchoolsUi; this file is layout only. Every state the spec lists is produced by SchoolsUi.phase,
 * the card/append/nearest phases, or the wizard, and each one renders here.
 */
@Composable
fun SchoolsScreen(
    services: AppServices,
    nav: Nav,
    source: SchoolsSource = NoSchoolsSource,
    location: SchoolsLocation = NoSchoolsLocation
) {
    val cached = remember { SchoolsCache.decode(services.store.get(SchoolsLogic.CACHE_KEY)) }
    var ui by remember {
        mutableStateOf(
            if (cached.items.isNotEmpty()) SchoolsUi().fromCache(cached.items, cached.syncedAt) else SchoolsUi()
        )
    }
    var section by remember { mutableStateOf(Section.DIR) }
    val scope = rememberCoroutineScope()

    val loader = remember { SchoolsLoader(source, services.store) { schoolsStamp(services) } }

    // Loader calls suspend; their result is merged into the CURRENT ui, never
    // assigned over it — a filter typed, a wizard doc ticked or another card
    // opened while loading must not be reverted by the stale snapshot.
    fun refresh() { val base = ui; scope.launch { val r = loader.refresh(base)
        ui = ui.copy(source = r.source, rows = r.rows, cached = r.cached, syncedAt = r.syncedAt,
            append = r.append, sourceHasMore = r.sourceHasMore, offline = r.offline) } }
    fun appendPage() { val base = ui; scope.launch { val r = loader.appendPage(base)
        ui = ui.copy(rows = r.rows, append = r.append, syncedAt = r.syncedAt,
            sourceHasMore = r.sourceHasMore, offline = r.offline,
            visible = if (ui.filters == base.filters) r.visible else ui.visible) } }
    fun openCardById(id: String) {
        // BUSY first (state 13 was unreachable: the loader result was the
        // first ui change), and a slower earlier card never overwrites a
        // newer pick or a close.
        ui = ui.cardBusy(id); val base = ui
        scope.launch { val r = loader.openCard(base, id)
            if (ui.cardId == id) ui = ui.copy(card = r.card, cardId = r.cardId, cardRow = r.cardRow) }
    }

    fun openCard(row: School) { openCardById(row.id) }

    /** The card's own retry: the same id again, nothing else on the screen moves. */
    fun retryCard() { ui.cardId?.let { id -> openCardById(id) } }

    /** The offline retry: re-read the device cache and never call the source. */
    fun retryCache() { ui = loader.retryFromCache(ui) }

    LaunchedEffect(Unit) { if (loader.needsInitialRefresh(ui.rows.isEmpty())) refresh() }

    SchoolsScaffold(
        ui = ui,
        nav = nav,
        section = section,
        onSection = { section = it },
        onRefresh = { refresh() },
        onAppend = { appendPage() },
        onFilters = { ui = ui.withFilters(it) },
        onNextPage = { appendPage() },
        onOpenCard = { openCard(it) },
        onCloseCard = { ui = ui.cardClosed() },
        onRetryCard = { retryCard() },
        onRetryCache = { retryCache() },
        // Item 21 (2026-12-09): a direct maps link at the school's real coordinates — never a name search.
        // Schools without coordinates get no button at all.
        onOpenMaps = { row ->
            if (row.lat != null && row.lng != null) services.urlOpener.open(
                "https://www.google.com/maps/dir/?api=1&destination=${row.lat},${row.lng}"
            )
        },
        onNearest = {
            ui = ui.nearestBusy()
            scope.launch {
                val coords = location.coords()
                ui = if (coords == null) {
                    ui.nearestDenied()
                } else {
                    val best = nearestSchool(ui.rows, coords)
                    if (best == null) ui.nearestEmpty() else ui.nearestResult(best.first, best.second)
                }
            }
        },
        onToggleDoc = { flowId, index, label -> ui = ui.copy(wizard = ui.wizard.toggle(flowId, index, label)) },
        onFlow = { id -> ui = ui.copy(wizard = ui.wizard.copy(flowId = id)) }
    )
}

private fun schoolsStamp(services: AppServices): String =
    services.clock().toString().take(10)

/** Layout entry point. Public so the state gallery can render one state at a time. */
@Composable
fun SchoolsScaffold(
    ui: SchoolsUi,
    nav: Nav,
    section: Section,
    onSection: (Section) -> Unit,
    onRefresh: () -> Unit,
    onAppend: () -> Unit,
    onFilters: (Filters) -> Unit,
    onNextPage: () -> Unit,
    onOpenCard: (School) -> Unit,
    onCloseCard: () -> Unit,
    onRetryCard: () -> Unit,
    onRetryCache: () -> Unit,
    onNearest: () -> Unit,
    onOpenMaps: (School) -> Unit = {},
    onToggleDoc: (String, Int, String) -> Unit,
    onFlow: (String) -> Unit
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val soft = if (dark) p.paper.copy(alpha = 0.7f) else p.ink.copy(alpha = 0.6f)

    ScreenScaffold(SchoolsCopy.HEADING, nav) {
        SectionSwitch(ui = ui, section = section, onSection = onSection)
        when (section) {
            Section.WIZARD -> WizardBlock(ui, onFlow, onToggleDoc, ink, soft, nav)
            Section.PORTALS -> PortalsBlock(ink)
            Section.DIR -> DirectoryBlock(
                ui, onRefresh, onAppend, onFilters, onNextPage, onOpenCard, onCloseCard, onRetryCard, onRetryCache, onNearest, onOpenMaps, ink, soft
            )
        }
        // The admission-dates footnote belongs to the wizard and the portals, not under the directory list.
        if (section != Section.DIR) MutedText(SchoolsCopy.FOOTNOTE)
        // Bottom clearance so the last school row / paging button can
        // scroll clear of the Ask FAB (which does not move — Ahmed,
        // 2026-12-14): FAB offset + size + gap, minus the tab-bar height
        // the scaffold already applied. ScreenScaffold adds the same
        // clearance under this column; this spacer is the list's own.
        // The FAB band is reserved once in AppHost (Ahmed, 22 Dec), so this list adds no second reserve.
        Spacer(Modifier.height(0.dp))
    }
}

@Composable
private fun SectionSwitch(ui: SchoolsUi, section: Section, onSection: (Section) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        MutedText(SchoolsCopy.WIZARD_SECTIONS)
        androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
            RfChip(SchoolsCopy.heading(ui.headingCount), section == Section.DIR, { onSection(Section.DIR) })
            RfChip(SchoolsCopy.WIZARD_STEPS, section == Section.WIZARD, { onSection(Section.WIZARD) })
            RfChip(SchoolsCopy.WIZARD_PORTALS, section == Section.PORTALS, { onSection(Section.PORTALS) })
        }
    }
}

@Composable
private fun DirectoryBlock(
    ui: SchoolsUi,
    onRefresh: () -> Unit,
    onAppend: () -> Unit,
    onFilters: (Filters) -> Unit,
    onNextPage: () -> Unit,
    onOpenCard: (School) -> Unit,
    onCloseCard: () -> Unit,
    onRetryCard: () -> Unit,
    onRetryCache: () -> Unit,
    onNearest: () -> Unit,
    onOpenMaps: (School) -> Unit = {},
    ink: Color,
    soft: Color
) {
    val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // Sync status line (state 1, 6, 11, 12).
        when (ui.phase) {
            DirectoryPhase.LOADING -> LoadingState(SchoolsCopy.LOADING)
            // Offline, retry re-reads the cache and never reaches for the network.
            DirectoryPhase.SOURCE_FAILED -> ErrorState(SchoolsCopy.SOURCE_FAILED, if (ui.offline) onRetryCache else onRefresh, SchoolsCopy.RETRY)
            DirectoryPhase.OFFLINE_NO_CACHE -> {
                EmptyState(SchoolsCopy.SOURCE_FAILED, SchoolsCopy.SOURCE_FAILED_HINT, art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH)
                RfButton(SchoolsCopy.RETRY, onRetryCache)
            }
            DirectoryPhase.SOURCE_EMPTY -> EmptyState(TransitServicesChrome.tr("مفيش مدارس مسجلة دلوقتي."), art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH)
            else -> {
                if (ui.cached && ui.syncedAt != null) MutedText(SchoolsCopy.syncStamp(ui.syncedAt))
                else MutedText(SchoolsCopy.SOURCE_READY)
            }
        }

        // Nearest-school control: states 17-19.
        NearestBlock(ui, onNearest, onOpenMaps, ink, soft)

        OutlinedTextField(
            value = ui.filters.query,
            onValueChange = { onFilters(ui.filters.copy(query = it)) },
            label = { Text(SchoolsCopy.SEARCH_LABEL, fontSize = RafeeqType.caption) },
            placeholder = { Text(SchoolsCopy.SEARCH_HINT, fontSize = RafeeqType.caption) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(), colors = eg.rafeeq.app.ui.kit.rfFieldColors())

        // The old fixed school-type list omitted actual types (e.g. Egyptian Japanese) and
        // its full set of wrapped chips hid results below the first screen. Keep all source keys,
        // show only a compact summary, and let the user choose any reported type in a scrollable picker.
        var filtersOpen by rememberSaveable { mutableStateOf(false) }
        val filterCount = listOf(ui.filters.region, ui.filters.area, ui.filters.stage, ui.filters.type).count { it != SchoolsLogic.ALL }
        RfChip(TransitServicesChrome.tr("الفلاتر ({count})", mapOf("count" to filterCount)), filtersOpen) {
            filtersOpen = !filtersOpen
        }
        if (filterCount > 0) {
            MutedText(listOfNotNull(
                ui.filters.region.takeIf { it != SchoolsLogic.ALL }?.let { SchoolsCopy.regionLabel(it) },
                ui.filters.area.takeIf { it != SchoolsLogic.ALL }?.let { TransitServicesChrome.tr(it) },
                ui.filters.stage.takeIf { it != SchoolsLogic.ALL }?.let { TransitServicesChrome.tr(it) },
                ui.filters.type.takeIf { it != SchoolsLogic.ALL }?.let { SchoolsCopy.typeLabel(it) }
            ).joinToString(" · "))
            RfChip(TransitServicesChrome.tr("امسح الفلاتر"), false) {
                onFilters(Filters(query = ui.filters.query))
            }
        }
        if (filtersOpen) {
            val regions = (listOf(SchoolsLogic.ALL) + SchoolsCopy.REGIONS).distinct()
                .map { it to if (it == SchoolsLogic.ALL) SchoolsCopy.RESET else SchoolsCopy.regionLabel(it) }
            SchoolFilterPicker(TransitServicesChrome.tr("المحافظة أو المنطقة"), ui.filters.region, regions) {
                onFilters(ui.filters.copy(region = it))
            }
            if (ui.areaOptions.size > 1) {
                SchoolFilterPicker(TransitServicesChrome.tr("المنطقة أو الحي"), ui.filters.area,
                    ui.areaOptions.map { it to if (it == SchoolsLogic.ALL) SchoolsCopy.RESET else TransitServicesChrome.tr(it) }) {
                    onFilters(ui.filters.copy(area = it))
                }
            }
            val stages = (listOf(SchoolsLogic.ALL) + SchoolsCopy.STAGES).distinct()
                .map { it to if (it == SchoolsLogic.ALL) SchoolsCopy.STAGE_ALL else TransitServicesChrome.tr(it) }
            SchoolFilterPicker(TransitServicesChrome.tr("المرحلة الدراسية"), ui.filters.stage, stages) {
                onFilters(ui.filters.copy(stage = it))
            }
            val types = SchoolsLogic.typeOptions(ui.rows, ui.filters.region, ui.filters.area, ui.filters.stage, ui.filters.type)
                .map { it to if (it == SchoolsLogic.ALL) SchoolsCopy.TYPE_ALL else SchoolsCopy.typeLabel(it) }
            SchoolFilterPicker(TransitServicesChrome.tr("نوع المدرسة"), ui.filters.type, types) {
                onFilters(ui.filters.copy(type = it))
            }
            RfButton(TransitServicesChrome.tr("اعرض النتائج"), { filtersOpen = false })
        }
        // State 4. With an area picked, name it so the empty list explains itself.
        if (ui.phase == DirectoryPhase.NO_RESULTS) {
            EmptyState(
                if (ui.filters.area != SchoolsLogic.ALL) SchoolsCopy.noResultsInArea(ui.filters.area)
                else SchoolsCopy.NO_RESULTS, art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH
            )
        }

        ui.shown.forEach { row ->
            SchoolRow(
                row = row,
                marked = ui.nearestId == row.id,
                km = if (ui.nearestId == row.id) ui.nearestKm else null,
                onCard = { onOpenCard(row) },
                ink = ink,
                soft = soft
            )
            // Card (states 13, 14, 15) opens under the row that was tapped, not after the whole page of rows.
            if (ui.card != CardPhase.CLOSED && ui.cardId == row.id) CardBlock(ui, onCloseCard, onRetryCard, onOpenMaps, ink, soft)
        }
        // A card whose row a filter change took off screen still shows, after the list.
        if (ui.card != CardPhase.CLOSED && ui.shown.none { it.id == ui.cardId }) CardBlock(ui, onCloseCard, onRetryCard, onOpenMaps, ink, soft)

        // Paging: states 7, 8, 9, 10.
        when {
            ui.append == AppendPhase.LOADING -> MutedText(SchoolsCopy.APPENDING)
            ui.append == AppendPhase.FAILED -> {
                MutedText(SchoolsCopy.APPEND_FAILED)
                RfButton(SchoolsCopy.RETRY_APPEND, onAppend)
            }
            ui.hasMore -> {
                MutedText(SchoolsCopy.PAGING_MORE + " " + SchoolsCopy.count(ui.remaining))
                RfButton(SchoolsCopy.nearestRemaining(ui.remaining), onNextPage)
            }
            ui.rows.isNotEmpty() -> MutedText(SchoolsCopy.PAGING_END)
        }
    }
}

/** Searchable scrollable dialog, never an off-screen chip. Keys stay separate from display copy. */
@Composable
private fun SchoolFilterPicker(title: String, selected: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var needle by rememberSaveable { mutableStateOf("") }
    val current = options.firstOrNull { it.first == selected }?.second ?: TransitServicesChrome.tr(selected)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = RafeeqType.caption, color = LocalRafeeq.current.brandText)
        RfChip(current, selected != SchoolsLogic.ALL, modifier = Modifier.heightIn(min = 48.dp)) { needle = ""; open = true }
    }
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (options.size > 8) OutlinedTextField(value = needle, onValueChange = { needle = it },
                    label = { Text(TransitServicesChrome.tr("ابحث في الخيارات")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                val visible = options.filter { needle.isBlank() || it.second.contains(needle, ignoreCase = true) }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(visible, key = { it.first }) { (key, label) ->
                        TextButton(onClick = { onPick(key); open = false },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { this.selected = key == selected }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(label, modifier = Modifier.weight(1f), fontWeight = if (key == selected) FontWeight.Bold else FontWeight.Normal)
                                if (key == selected) Text("✓")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { eg.rafeeq.app.ui.kit.RfAction(SchoolsCopy.CLOSE, onClick = { open = false }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true) })
}

@Composable
private fun ChipRow(selected: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label) -> RfChip(TransitServicesChrome.tr(label), selected == key, { onPick(key) }) }
    }
}

@Composable
private fun ChipRow(allLabel: String, selected: String, options: List<String>, onPick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val label = if (option == SchoolsLogic.ALL) allLabel else option
            RfChip(if (option == SchoolsLogic.ALL) label else TransitServicesChrome.tr(option), selected == option, { onPick(option) })
        }
    }
}

/**
 * Area chips: one horizontally scrolling row (like the transit chips), «الكل» first, single
 * selection. Each chip's touch target is a full 48dp tall; the visible pill sits centred in it.
 * Area names are proper names: they pass through tr() so known ones translate and the rest stay
 * as the directory spells them.
 */
@Composable
private fun AreaChipRow(selected: String, options: List<String>, onPick: (String) -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), // edge-gate: allow the area chips are a strip of district names; wrapping them makes the picker a wall at 320dp, and the half-visible chip is the scroll cue
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { option ->
            val isSelected = selected == option
            val label = if (option == SchoolsLogic.ALL) SchoolsCopy.RESET else TransitServicesChrome.tr(option)
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(max = 240.dp)
                    .semantics { this.selected = isSelected }
                    .clickable(role = Role.RadioButton) { onPick(option) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (isSelected) p.selectedFill else Color.Transparent)
                        .border(
                            BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) p.selectedBorder else if (dark) p.nightLine else p.line
                            ),
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        label,
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        softWrap = true,
                        overflow = TextOverflow.Clip,
                        color = if (isSelected) p.selectedText else if (dark) p.paper else p.nile
                    )
                }
            }
        }
    }
}

@Composable
private fun SchoolRow(row: School, marked: Boolean, km: Double?, onCard: () -> Unit, ink: Color, soft: Color) {
    val p = LocalRafeeq.current
    RfCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                // Full name, wraps as many lines as it needs — the 2-line
                // ellipsis cut names at the screen edge (video 2026-12-14).
                Text(HamzaFix.fixHamza(row.name) ?: row.name, Modifier.fillMaxWidth(), fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = ink)
                val subtitle = SchoolsCopy.subtitle(row.type, row.area)
                if (subtitle.isNotBlank()) MutedText(subtitle)
            }
            if (marked && km != null) {
                Spacer(Modifier.width(8.dp))
                Text(TransitServicesChrome.tr("{km} كم", mapOf("km" to formatKm(km))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // Quiet outlined button at the start edge, not a full-width green
        // block repeated on every card (video 2026-12-14).
        RfButtonSecondary(
            SchoolsCopy.CARD_BUTTON, onCard,
            modifier = Modifier.align(Alignment.Start).heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun CardBlock(ui: SchoolsUi, onClose: () -> Unit, onRetry: () -> Unit, onOpenMaps: (School) -> Unit = {}, ink: Color, soft: Color) {
    RfCard(Modifier.fillMaxWidth()) {
        when (ui.card) {
            // State 13 shows which row is loading, not just a spinner on a nameless card.
            CardPhase.BUSY -> {
                val name = ui.rows.firstOrNull { it.id == ui.cardId }?.name
                name?.let { Text(HamzaFix.fixHamza(it) ?: it, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, color = ink) }
                LoadingState()
            }
            CardPhase.FAILED -> ErrorState(SchoolsCopy.CARD_FAILED, onRetry, SchoolsCopy.RETRY)
            CardPhase.LOADED -> {
                val row = ui.cardRow
                if (row != null) {
                    Text(HamzaFix.fixHamza(row.name) ?: row.name, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = ink)
                    val subtitle = SchoolsCopy.subtitle(row.type, row.area)
                    if (subtitle.isNotBlank()) MutedText(subtitle)
                    SectionTitle(SchoolsCopy.CARD_SECTION)
                    if (row.address.isNotBlank()) MutedText(SchoolsCopy.cardAddress(row.address))
                    if (row.fees.isNotBlank()) MutedText(SchoolsCopy.cardFees(row.fees))
                    if (row.phone.isNotBlank()) MutedText(SchoolsCopy.cardPhone(row.phone))
                    // Item 21 (2026-12-09): a direct maps link at the real coordinates. The coordinates are
                    // unverified, so the note says to confirm the address first; without coordinates there
                    // is no button at all.
                    if (row.lat != null && row.lng != null) {
                        UnverifiedSchoolRoute(row, onOpenMaps)
                    }
                }
                RfButton(SchoolsCopy.CLOSE, onClose)
            }
            CardPhase.CLOSED -> Unit
        }
    }
}

@Composable
private fun NearestBlock(ui: SchoolsUi, onNearest: () -> Unit, onOpenMaps: (School) -> Unit = {}, ink: Color, soft: Color) {
    RfCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RfButton(
                if (ui.nearest == NearestPhase.BUSY) SchoolsCopy.NEAREST_BUSY else SchoolsCopy.NEAREST,
                onNearest,
                enabled = ui.nearest != NearestPhase.BUSY
            )
        }
        when (ui.nearest) {
            NearestPhase.RESULT -> {
                val row = ui.rows.firstOrNull { it.id == ui.nearestId }
                if (row != null) {
                    Text(SchoolsCopy.nearestResult(HamzaFix.fixHamza(row.name) ?: row.name, formatKm(ui.nearestKm)), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink)
                    val subtitle = SchoolsCopy.subtitle(row.type, row.area)
                    if (subtitle.isNotBlank()) MutedText(subtitle)
                    // Item 21 (2026-12-09): the nearest school opens its maps link directly.
                    // Same precision honesty as the card: the coordinates are unverified.
                    if (row.lat != null && row.lng != null) {
                        UnverifiedSchoolRoute(row, onOpenMaps)
                    }
                }
            }
            NearestPhase.DENIED, NearestPhase.EMPTY -> MutedText(ui.nearestMessage ?: SchoolsCopy.NEAREST_DENIED)
            NearestPhase.IDLE -> MutedText(SchoolsCopy.NEAREST_HINT)
            else -> Unit
        }
    }
}

private fun formatKm(km: Double?): String {
    if (km == null) return ""
    val scaled = Math.round(km * 10.0)
    return "${scaled / 10}.${Math.abs(scaled % 10)}"
}

@Composable
private fun WizardBlock(ui: SchoolsUi, onFlow: (String) -> Unit, onToggleDoc: (String, Int, String) -> Unit, ink: Color, soft: Color, nav: Nav) {
    val content = eg.rafeeq.app.datapacks.AppContentStore.current()
    val flow = ui.wizard.flow?.let { eg.rafeeq.app.datapacks.AppContentReaders.schoolFlow(it, content) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard(Modifier.fillMaxWidth()) {
            SectionTitle(SchoolsCopy.FLOW_HEADING)
            androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
                SchoolsFlows.all.forEach { f -> RfChip(TransitServicesChrome.tr(f.label), f.id == flow?.id, { onFlow(f.id) }) }
            }
            // Item 19 (2026-12-09): no case picked yet — the steps and papers stay hidden behind the hint.
            if (flow == null) MutedText(TransitServicesChrome.tr("اختار حالتك من فوق الأول، وبعدها تظهر الخطوات والأوراق المطلوبة لحالتك."))
        }
        if (flow != null) RfCard(Modifier.fillMaxWidth()) {
            Text(TransitServicesChrome.tr(flow.label), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, color = ink)
            MutedText(TransitServicesChrome.tr(flow.age))
            flow.contentSource?.let { eg.rafeeq.app.datapacks.ContentAttribution(it) }
            SectionTitle(SchoolsCopy.STEPS_HEADING)
            flow.steps.forEach { step -> MutedText("• " + TransitServicesChrome.tr(step)) }
            SectionTitle(SchoolsCopy.DOCS_HEADING)
            flow.docs.forEachIndexed { index, doc ->
                if (doc.classification == "guidance") {
                    MutedText(TransitServicesChrome.tr(doc.label))
                    doc.contentSource?.let { eg.rafeeq.app.datapacks.ContentAttribution(it) }
                    return@forEachIndexed
                }
                val checked = ui.wizard.isChecked(flow.id, index, doc.label)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(value = checked, role = Role.Checkbox) { onToggleDoc(flow.id, index, doc.label) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RfCheckbox(checked = checked, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        TransitServicesChrome.tr(doc.label),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        modifier = Modifier.weight(1f),
                        color = if (checked) soft else ink,
                        textDecoration = if (checked) TextDecoration.LineThrough else null
                    )
                }
                doc.contentSource?.let { eg.rafeeq.app.datapacks.ContentAttribution(it) }
                if (doc.contentSource != null) doc.serviceId?.let { id ->
                    RfButton(TransitServicesChrome.tr("افتح تفاصيل الخدمة"), onClick = { nav.push("service:$id") })
                }
            }
        }
    }
}

@Composable
private fun PortalsBlock(ink: Color) {
    val p = LocalRafeeq.current
    val uri = LocalUriHandler.current
    val content = eg.rafeeq.app.datapacks.AppContentStore.current()
    val portals = remember(content) { eg.rafeeq.app.datapacks.AppContentReaders.schoolPortals(SchoolsFlows.portals, content) }
    RfCard(Modifier.fillMaxWidth()) {
        // Polish (2026-12-10): the portal URLs were dead text — shown, never tappable. Each
        // row opens its portal now; the raw URL is gone, the name plus «افتح» is the row.
        portals.forEach { portal ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { runCatching { uri.openUri(portal.url) } }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(TransitServicesChrome.tr(HamzaFix.fixHamza(portal.name) ?: portal.name), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp))
                Text(TransitServicesChrome.tr("افتح ↗"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            portal.contentSource?.let { eg.rafeeq.app.datapacks.ContentAttribution(it) }
        }
    }
}

/**
 * Precision honesty (2026-12-17): bundled school coordinates are unverified, so the route
 * is never one tap — the warning shows first and the user confirms, same rule as the web
 * Places sheet for unofficial pins. No coordinates = no button at all (callers gate).
 */
@Composable
private fun UnverifiedSchoolRoute(row: School, onOpenMaps: (School) -> Unit) {
    var warn by remember(row.id) { mutableStateOf(false) }
    MutedText(TransitServicesChrome.tr("موقع تقريبي غير موثّق — أكّد العنوان قبل ما تروح."))
    if (!warn) {
        RfButton(TransitServicesChrome.tr("ابدأ المسار"), { warn = true })
    } else {
        MutedText(TransitServicesChrome.tr("النقطة دي مش من مصدر منشور للمدرسة، وممكن تكون في مكان تاني. راجع العنوان قبل ما تتحرك."))
        RfButton(TransitServicesChrome.tr("فهمت، افتح الاتجاهات"), { onOpenMaps(row) })
        RfButtonSecondary(TransitServicesChrome.tr("إلغاء"), { warn = false })
    }
}
