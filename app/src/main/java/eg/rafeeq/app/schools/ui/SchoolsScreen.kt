package eg.rafeeq.app.schools.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
import kotlinx.coroutines.launch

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

    fun refresh() {
        ui = ui.copy(source = SourcePhase.LOADING, offline = !source.online())
        scope.launch {
            val result = source.loadDirectory()
            ui = result.fold(
                onSuccess = { rows ->
                    val stamp = schoolsStamp(services)
                    if (rows.isNotEmpty()) {
                        services.store.set(SchoolsLogic.CACHE_KEY, SchoolsCache.encode(SchoolsLogic.payload(rows, stamp)))
                    }
                    ui.loaded(rows, stamp)
                },
                onFailure = { ui.failed() }
            )
        }
    }

    fun appendPage() {
        ui = ui.copy(append = AppendPhase.LOADING)
        scope.launch {
            val result = source.loadDirectory()
            ui = result.fold(
                onSuccess = { rows -> ui.appended(rows, schoolsStamp(services)) },
                onFailure = { ui.appendFailed() }
            )
        }
    }

    fun openCard(row: School) {
        ui = ui.cardBusy(row.id)
        scope.launch {
            val result = source.loadSchool(row.id)
            ui = result.fold(onSuccess = { ui.cardLoaded(it) }, onFailure = { ui.cardFailed() })
        }
    }

    LaunchedEffect(Unit) { if (ui.rows.isEmpty()) refresh() }

    SchoolsScaffold(
        ui = ui,
        nav = nav,
        section = section,
        onSection = { section = it },
        onRefresh = { refresh() },
        onAppend = { appendPage() },
        onFilters = { ui = ui.withFilters(it) },
        onNextPage = { ui = ui.nextPage() },
        onOpenCard = { openCard(it) },
        onCloseCard = { ui = ui.cardClosed() },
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
    onNearest: () -> Unit,
    onToggleDoc: (String, Int, String) -> Unit,
    onFlow: (String) -> Unit
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val soft = if (dark) Color.White.copy(alpha = 0.7f) else p.ink.copy(alpha = 0.6f)

    ScreenScaffold(SchoolsCopy.TITLE, nav) {
        SectionSwitch(ui = ui, section = section, onSection = onSection)
        when (section) {
            Section.WIZARD -> WizardBlock(ui, onFlow, onToggleDoc, ink, soft)
            Section.PORTALS -> PortalsBlock(ink)
            Section.DIR -> DirectoryBlock(ui, onRefresh, onAppend, onFilters, onNextPage, onOpenCard, onCloseCard, onNearest, ink, soft)
        }
        MutedText(SchoolsCopy.FOOTNOTE)
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun SectionSwitch(ui: SchoolsUi, section: Section, onSection: (Section) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        MutedText(SchoolsCopy.WIZARD_SECTIONS)
        // Wrapped, not scrolled. Scrolled at 320dp the strip cut the directory tab to a half word with nothing
        // saying there was more to the left. Three tabs on two lines is the honest trade: every tab whole and every
        // tab reachable without discovering a scroll.
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RfChip(SchoolsCopy.WIZARD_STEPS, section == Section.WIZARD, { onSection(Section.WIZARD) })
            RfChip(SchoolsCopy.WIZARD_PORTALS, section == Section.PORTALS, { onSection(Section.PORTALS) })
            RfChip(SchoolsCopy.heading(ui.headingCount), section == Section.DIR, { onSection(Section.DIR) })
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
    onNearest: () -> Unit,
    ink: Color,
    soft: Color
) {
    val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {

        // Sync status line (state 1, 6, 11, 12).
        when (ui.phase) {
            DirectoryPhase.LOADING -> LoadingState(SchoolsCopy.LOADING)
            DirectoryPhase.SOURCE_FAILED -> ErrorState(SchoolsCopy.SOURCE_FAILED, onRefresh, SchoolsCopy.RETRY)
            DirectoryPhase.OFFLINE_NO_CACHE -> {
                EmptyState(SchoolsCopy.SOURCE_FAILED, SchoolsCopy.SOURCE_FAILED_HINT)
                RfButton(SchoolsCopy.RETRY, onRefresh)
            }
            DirectoryPhase.SOURCE_EMPTY -> EmptyState(SchoolsCopy.SOURCE_READY)
            else -> {
                if (ui.cached && ui.syncedAt != null) MutedText(SchoolsCopy.syncStamp(ui.syncedAt))
                else MutedText(SchoolsCopy.SOURCE_READY)
            }
        }

        // Nearest-school control: states 17-19.
        NearestBlock(ui, onNearest, ink, soft)

        OutlinedTextField(
            value = ui.filters.query,
            onValueChange = { onFilters(ui.filters.copy(query = it)) },
            label = { Text(SchoolsCopy.SEARCH_LABEL, fontSize = 11.sp) },
            placeholder = { Text(SchoolsCopy.SEARCH_HINT, fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // distinct(): SchoolsLogic.REGIONS already carries its own الكل, and ChipRow adds the all chip itself, so the
        // row was showing two الكل side by side with nothing to tell them apart.
        ChipRow(SchoolsCopy.RESET, ui.filters.region, (listOf(SchoolsLogic.ALL) + SchoolsCopy.REGIONS).distinct()) {
            onFilters(ui.filters.copy(region = it))
        }
        ChipRow(SchoolsCopy.STAGE_ALL, ui.filters.stage, (listOf(SchoolsLogic.ALL) + SchoolsCopy.STAGES).distinct()) {
            onFilters(ui.filters.copy(stage = it))
        }
        ChipRow(SchoolsCopy.TYPE_ALL, ui.filters.type, (listOf(SchoolsLogic.ALL) + SchoolsCopy.TYPES).distinct()) {
            onFilters(ui.filters.copy(type = it))
        }

        // State 4.
        if (ui.phase == DirectoryPhase.NO_RESULTS) EmptyState(SchoolsCopy.NO_RESULTS)

        ui.shown.forEach { row ->
            SchoolRow(
                row = row,
                marked = ui.nearestId == row.id,
                km = if (ui.nearestId == row.id) ui.nearestKm else null,
                onCard = { onOpenCard(row) },
                ink = ink,
                soft = soft
            )
        }

        // Card: states 13, 14, 15.
        if (ui.card != CardPhase.CLOSED) CardBlock(ui, onCloseCard, ink, soft)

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
        Spacer(Modifier.height(2.dp))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(allLabel: String, selected: String, options: List<String>, onPick: (String) -> Unit) {
    // Wraps rather than scrolls. Scrolled, the row overflowed the frame at 320dp and cut the last chip mid-word -
    // كل الأحياء read as كل ال - with no affordance saying there was more. These chips are few and all matter at
    // once, so a second line is the honest layout.
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { option ->
            val label = if (option == SchoolsLogic.ALL) allLabel else option
            RfChip(label, selected == option, { onPick(option) })
        }
    }
}

@Composable
private fun SchoolRow(row: School, marked: Boolean, km: Double?, onCard: () -> Unit, ink: Color, soft: Color) {
    val p = LocalRafeeq.current
    RfCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(row.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink)
                val subtitle = SchoolsCopy.subtitle(row.type, row.area)
                if (subtitle.isNotBlank()) MutedText(subtitle)
            }
            if (marked && km != null) {
                Text("${formatKm(km)} كم", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.brand)
            }
        }
        RfButton(SchoolsCopy.CARD_BUTTON, onCard)
    }
}

@Composable
private fun CardBlock(ui: SchoolsUi, onClose: () -> Unit, ink: Color, soft: Color) {
    RfCard(Modifier.fillMaxWidth()) {
        when (ui.card) {
            CardPhase.BUSY -> LoadingState()
            CardPhase.FAILED -> ErrorState(SchoolsCopy.CARD_FAILED, onClose, SchoolsCopy.RETRY)
            CardPhase.LOADED -> {
                val row = ui.cardRow
                if (row != null) {
                    Text(row.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink)
                    val subtitle = SchoolsCopy.subtitle(row.type, row.area)
                    if (subtitle.isNotBlank()) MutedText(subtitle)
                    SectionTitle(SchoolsCopy.CARD_SECTION)
                    if (row.address.isNotBlank()) MutedText(SchoolsCopy.cardAddress(row.address))
                    if (row.fees.isNotBlank()) MutedText(SchoolsCopy.cardFees(row.fees))
                    if (row.phone.isNotBlank()) MutedText(SchoolsCopy.cardPhone(row.phone))
                }
                RfButton(SchoolsCopy.RESET, onClose)
            }
            CardPhase.CLOSED -> Unit
        }
    }
}

@Composable
private fun NearestBlock(ui: SchoolsUi, onNearest: () -> Unit, ink: Color, soft: Color) {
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
                    Text(SchoolsCopy.nearestResult(row.name, formatKm(ui.nearestKm)), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
                    val subtitle = SchoolsCopy.subtitle(row.type, row.area)
                    if (subtitle.isNotBlank()) MutedText(subtitle)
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun WizardBlock(ui: SchoolsUi, onFlow: (String) -> Unit, onToggleDoc: (String, Int, String) -> Unit, ink: Color, soft: Color) {
    val p = LocalRafeeq.current
    val flow = ui.wizard.flow
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RfCard(Modifier.fillMaxWidth()) {
            SectionTitle(SchoolsCopy.FLOW_HEADING)
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SchoolsFlows.all.forEach { f -> RfChip(f.label, f.id == flow.id, { onFlow(f.id) }) }
            }
        }
        RfCard(Modifier.fillMaxWidth()) {
            Text(flow.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink)
            MutedText(flow.age)
            SectionTitle(SchoolsCopy.STEPS_HEADING)
            flow.steps.forEach { step -> MutedText("• $step") }
            SectionTitle(SchoolsCopy.DOCS_HEADING)
            flow.docs.forEachIndexed { index, doc ->
                val checked = ui.wizard.isChecked(flow.id, index, doc.label)
                Row(
                    Modifier.fillMaxWidth().clickable { onToggleDoc(flow.id, index, doc.label) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (checked) "☑" else "☐", fontSize = 15.sp, color = if (checked) p.brand else soft)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        doc.label,
                        fontSize = 12.sp,
                        color = if (checked) soft else ink,
                        textDecoration = if (checked) TextDecoration.LineThrough else null
                    )
                }
            }
        }
    }
}

@Composable
private fun PortalsBlock(ink: Color) {
    val p = LocalRafeeq.current
    RfCard(Modifier.fillMaxWidth()) {
        SchoolsFlows.portals.forEach { portal ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(portal.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                Text(portal.url, fontSize = 10.sp, color = p.brand)
            }
        }
    }
}
