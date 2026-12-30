@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package eg.rafeeq.app.offices.ui

import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.SchoolsChrome
import eg.rafeeq.app.i18n.TransitServicesChrome
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.offices.NoOfficesLocation
import eg.rafeeq.app.offices.NoOfficesSource
import eg.rafeeq.app.offices.Office
import eg.rafeeq.app.offices.OfficesLocation
import eg.rafeeq.app.offices.OfficesLogic
import eg.rafeeq.app.offices.OfficesSource
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.util.HamzaFix
import kotlinx.coroutines.launch
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText

/**
 * دليل المكاتب, ported from legacy `components/OfficesDirectory.jsx` (plain list, no map pins)
 * and `components/Places.jsx` (nearest + maps link), against the bundled `data/offices.json`.
 * Strings live in OfficesCopy; data and search live in OfficesReader. The nearest lookup is gone with its card
 * (main, 24 Dec): «الأقرب» needs an accurate location, a confirmed pin and a real calculation, and the app has no
 * confirmed pin - without one the list is ordered by governorate and name, which is what it already does.
 *
 * Sources rule (Ahmed): source titles and URLs live ONLY in the Profile «مصادر المعلومات» tab.
 * This screen shows only the source badge (official / more than one source / unofficial), never a source link.
 * The bundled row already carries its full record, so opening a card needs no second load.
 */
@Composable
fun OfficesScreen(
    services: AppServices,
    nav: Nav,
    source: OfficesSource = NoOfficesSource,
    location: OfficesLocation = NoOfficesLocation,
    /** Category preselected from a service page's «أقرب مكتب» (OfficeCats); null = whole directory. */
    initialCat: String? = null
) {
    var rows by remember { mutableStateOf<List<Office>>(emptyList()) }
    var phase by remember { mutableStateOf(Phase.LOADING) }
    var query by remember { mutableStateOf("") }
    var cat by remember(initialCat) { mutableStateOf(initialCat ?: OfficesLogic.ALL) }
    var group by remember { mutableStateOf(OfficesLogic.ALL) }
    var visible by remember { mutableStateOf(OfficesLogic.PAGE_SIZE) }
    var card by remember { mutableStateOf<Office?>(null) }
    var nearestResult by remember { mutableStateOf<Pair<Office, Double>?>(null) }
    var nearestBusy by remember { mutableStateOf(false) }
    var nearestMessage by remember { mutableStateOf<String?>(null) }
    var filtersRevision by remember { mutableStateOf(0) }
    /** Which filter sheet is open: "cat", "gov", or null. */
    var sheet by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        phase = Phase.LOADING
        scope.launch {
            source.loadDirectory().fold(
                onSuccess = { loaded ->
                    rows = loaded
                    phase = if (loaded.none { !it.hidden }) Phase.EMPTY else Phase.READY
                },
                onFailure = { phase = Phase.FAILED }
            )
        }
    }

    LaunchedEffect(Unit) { if (rows.isEmpty()) refresh() }

    // Any filter change resets paging to the first page.
    fun resetFilters(newCat: String = cat, newGroup: String = group, newQuery: String = query) {
        cat = newCat; group = newGroup; query = newQuery
        visible = OfficesLogic.PAGE_SIZE
        filtersRevision++
        nearestResult = null
        nearestMessage = null
        card = null
    }

    val filtered = remember(rows, cat, group, query) { OfficesLogic.filter(rows, cat, group, query) }
    val shown = remember(filtered, visible) { OfficesLogic.page(filtered, visible) }
    val catOptions = remember(rows, group, query) { OfficesLogic.catOptions(rows, group, query) }
    val groupOptions = remember(rows, cat, query) { OfficesLogic.groupOptions(rows, cat, query) }

    fun openMaps(row: Office) {
        if (!row.hasVerifiedCoordinates) return
        val url = row.mapsUrl() ?: return
        services.urlOpener.open(url)
    }

    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink

    ScreenScaffold(OfficesCopy.TITLE, nav) {
        // Source/verification counts and dates live in «حسابي» > «مصادر المعلومات»
        // only (Ahmed). The real warning — confirm the address before going —
        // stays on each office card below.
        when (phase) {
            Phase.LOADING -> LoadingState(OfficesCopy.LOADING)
            Phase.FAILED -> ErrorState(OfficesCopy.SOURCE_FAILED, { refresh() }, OfficesCopy.RETRY, OfficesCopy.SOURCE_FAILED_HINT)
            Phase.EMPTY -> EmptyState(TransitServicesChrome.tr("مفيش مكاتب مسجلة دلوقتي."), art = eg.rafeeq.app.ui.kit.EmptyArt.PLACE)
            Phase.READY -> {
                // Search, then ONE filter row, then results (muse, 24 Dec). The budget before the first result is
                // 140dp - 16 above the field, the 48 field, 12, the 48 filter row, 16 - and everything that used to
                // stand between the person and their answer is inside the two sheets: a nearest card with its own
                // buttons, a wrapping wall of category chips, and a scrolling row of governorate chips.
                //
                // The nearest card is gone rather than moved. Muse's rule is «الأقرب» only with an accurate location,
                // a confirmed pin and a real calculation, and without one the list is ordered by governorate and name;
                // the app has no confirmed pin, so the card was offering a claim it could not keep - and its buttons
                // were the ones sitting under the floating R.
                OutlinedTextField(
                    value = query,
                    onValueChange = { resetFilters(newQuery = it) },
                    label = { Text(OfficesCopy.SEARCH_LABEL, fontSize = RafeeqType.caption) },
                    placeholder = { Text(OfficesCopy.SEARCH_HINT, fontSize = RafeeqType.caption) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = eg.rafeeq.app.ui.kit.rfFieldColors())

                Spacer(Modifier.height(RafeeqSpacing.md))
                // One row, two controls, both 48 (muse, 24 Dec). Each opens the full list in a sheet: the category
                // list and the ~107 governorates were a wrapping wall and a scrolling row that ate the screen before
                // a single result.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
                    val catText = if (cat == OfficesLogic.ALL) TransitServicesChrome.tr(OfficesCopy.CAT_ALL)
                        else OfficesLogic.catLabel(cat)
                    val govText = if (group == OfficesLogic.ALL) TransitServicesChrome.tr(OfficesCopy.GROUP_ALL) else group
                    RfAction(
                        text = catText,
                        onClick = { sheet = "cat" },
                        modifier = Modifier.weight(1f),
                        family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                        iconRes = R.drawable.rf_services_landmark,
                    )
                    RfAction(
                        text = govText,
                        onClick = { sheet = "gov" },
                        modifier = Modifier.weight(1f),
                        family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                        iconRes = R.drawable.rf_transport_map_pin,
                    )
                }
                Spacer(Modifier.height(RafeeqSpacing.lg))

                // The bundled directory has verified coordinates. Offer a scoped, opt-in nearest search only
                // for the current filtered set; no location request is made on screen entry.
                if (filtered.any { it.hasVerifiedCoordinates }) {
                    RfButtonSecondary(
                        text = if (nearestBusy) OfficesCopy.NEAREST_BUSY else OfficesCopy.NEAREST,
                        enabled = !nearestBusy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            nearestBusy = true
                            nearestResult = null
                            nearestMessage = null
                            val revision = filtersRevision
                            val candidates = filtered
                            scope.launch {
                                try {
                                    val fix = location.coords()
                                    if (revision == filtersRevision) {
                                        nearestResult = fix?.let { OfficesLogic.nearest(candidates, it) }
                                        nearestMessage = when {
                                            fix == null -> TransitServicesChrome.tr("محتاج موقع حديث ودقيق عشان نحدد الأقرب. القايمة لسه متاحة.")
                                            nearestResult == null -> OfficesCopy.NEAREST_EMPTY
                                            else -> null
                                        }
                                    }
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    if (revision == filtersRevision) nearestMessage = OfficesCopy.NEAREST_DENIED
                                } finally {
                                    nearestBusy = false
                                }
                            }
                        },
                    )
                    nearestMessage?.let { MutedText(it) }
                    nearestResult?.let { (office, km) ->
                        RfCard {
                            Text(OfficesCopy.nearestResult(office.name, OfficesLogic.formatKm(km)), fontWeight = FontWeight.Bold)
                            MutedText(TransitServicesChrome.tr("أقرب مكتب بإحداثيات موثّقة في نتايج البحث. المسافة خط مستقيم تقريبية، مش وقت وصول."))
                            if (office.address.isNotBlank()) MutedText(office.address)
                            RfButton(OfficesCopy.OPEN_MAPS, onClick = { openMaps(office) })
                        }
                    }
                } else if (filtered.isNotEmpty()) {
                    MutedText(TransitServicesChrome.tr("مفيش إحداثيات موثّقة في نتايج البحث، فمش هنحدد الأقرب."))
                }

                MutedText(OfficesCopy.countOf(shown.size, filtered.size))
                if (filtered.isEmpty()) EmptyState(OfficesCopy.NO_RESULTS, art = eg.rafeeq.app.ui.kit.EmptyArt.PLACE)

                shown.forEach { row ->
                    OfficeRow(row = row, onCard = { card = row }, ink = ink)
                    // The card opens under the row that was tapped. After the whole
                    // page of sixty it opened off-screen and the tap looked dead.
                    if (card?.id == row.id) {
                        card?.let { open ->
                            // Muse (23 Dec): the card opens instead of appearing — expand + fade on her curve at
                            // 260ms. The state starts closed so the first frame is the animation's first frame,
                            // and reduce motion turns the pair into a snap.
                            androidx.compose.animation.AnimatedVisibility(
                                visibleState = remember {
                                    androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true }
                                },
                                enter = androidx.compose.animation.expandVertically(
                                    animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.springSpec(),
                                ) + androidx.compose.animation.fadeIn(
                                    animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.springSpec(),
                                ),
                            ) {
                                CardBlock(row = open, onClose = { card = null }, onOpenMaps = { openMaps(it) }, onOpenService = { id -> card = null; nav.push("service:" + id) }, ink = ink)
                            }
                        }
                    }
                }

                when {
                    OfficesLogic.hasMore(filtered, visible) -> {
                        RfButton(OfficesCopy.nearestRemaining(OfficesLogic.remaining(filtered, visible)), { visible = OfficesLogic.nextVisibleCount(visible) })
                    }
                    filtered.isNotEmpty() -> MutedText(OfficesCopy.PAGING_END)
                }
            }
        }

        MutedText(OfficesCopy.FOOTNOTE)
        Spacer(Modifier.height(102.dp))

        // The two filter sheets (muse, 24 Dec). «الكل» is first in each, and the current value is marked, so the
        // sheet says where the person already is before it offers anywhere else.
        val sheetOptions: List<Pair<String, String>>? = when (sheet) {
            "cat" -> (if (cat in catOptions) catOptions else catOptions + cat).map { option ->
                option to TransitServicesChrome.tr(if (option == OfficesLogic.ALL) OfficesCopy.CAT_ALL else OfficesLogic.catLabel(option))
            }
            "gov" -> (if (group in groupOptions) groupOptions else groupOptions + group).map { option ->
                option to TransitServicesChrome.tr(if (option == OfficesLogic.ALL) OfficesCopy.GROUP_ALL else option)
            }
            else -> null
        }
        if (sheetOptions != null) {
            androidx.compose.material3.ModalBottomSheet(onDismissRequest = { sheet = null }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg)) {
                    Text(
                        if (sheet == "cat") TransitServicesChrome.tr("تصنيف") else TransitServicesChrome.tr("محافظة"),
                        fontSize = RafeeqType.title, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = RafeeqSpacing.sm),
                    )
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        items(sheetOptions.size) { i ->
                            val (option, label) = sheetOptions[i]
                            val chosen = if (sheet == "cat") cat == option else group == option
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .clickable {
                                        if (sheet == "cat") resetFilters(newCat = option, newGroup = OfficesLogic.ALL)
                                        else resetFilters(newGroup = option)
                                        sheet = null
                                    }
                                    .padding(vertical = RafeeqSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    label,
                                    fontSize = RafeeqType.body,
                                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                                    color = if (chosen) p.brandText else ink,
                                    modifier = Modifier.weight(1f),
                                )
                                if (chosen) Text("✓", fontSize = RafeeqType.body, color = p.brandText)
                            }
                        }
                    }
                    Spacer(Modifier.height(RafeeqSpacing.md))
                }
            }
        }
    }
}

private enum class Phase { LOADING, READY, FAILED, EMPTY }

@Composable
private fun OfficeRow(row: Office, onCard: () -> Unit, ink: Color) {
    val p = LocalRafeeq.current
    RfCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(HamzaFix.fixHamza(row.name) ?: row.name, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val subtitle = OfficesCopy.subtitle(row.cat, row.group, row.area)
                if (subtitle.isNotBlank()) MutedText(subtitle)
                if (row.address.isNotBlank()) MutedText(row.address)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                // Source badge (Ahmed): official, more than one source, or a single
                // unofficial source («غير رسمي», muted amber). A row with no source
                // at all carries no badge; «أكتر من مصدر» is never claimed for it.
                val badge = when {
                    row.official -> OfficesCopy.OFFICIAL_BADGE
                    row.sourceCount() > 1 -> OfficesCopy.MULTI_SOURCE_BADGE
                    row.sourceCount() == 1 -> OfficesCopy.UNOFFICIAL_BADGE
                    else -> null
                }
                if (badge != null) Text(
                    badge,
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
                    // Text roles, not fills: `brand` is a fill colour and measures 2.74:1 on the dark card,
                    // and ink at 60% alpha blends to 3.59:1 on white and never flips with the theme. brandText
                    // is brand in light and mint on night (11.18:1); mutedText is the gated secondary tone.
                    color = when {
                        row.official -> p.brandText
                        row.sourceCount() > 1 -> p.mutedText
                        else -> p.goldText
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        RfButton(OfficesCopy.CARD_BUTTON, onCard)
    }
}

@Composable
private fun CardBlock(row: Office, onClose: () -> Unit, onOpenMaps: (Office) -> Unit, onOpenService: (String) -> Unit, ink: Color) {
    RfCard(Modifier.fillMaxWidth()) {
        Text(HamzaFix.fixHamza(row.name) ?: row.name, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = ink)
        val subtitle = OfficesCopy.subtitle(row.cat, row.group, row.area)
        if (subtitle.isNotBlank()) MutedText(subtitle)
        SectionTitle(OfficesCopy.CARD_SECTION)
        if (row.address.isNotBlank()) MutedText(OfficesCopy.cardAddress(row.address))
        if (row.hours.isNotBlank()) MutedText(OfficesCopy.cardHours(row.hours))
        if (row.phone.isNotBlank()) MutedText(OfficesCopy.cardPhone(row.phone))
        if (row.note.isNotBlank()) MutedText(OfficesCopy.cardNote(row.note))
        // What this office's category can actually do for you, from the service catalogue: the fee the source
        // published, the channel the service is done in, and the way into the service's own page. The directory used
        // to name the office and stop there, which answers «where» and not «what do I bring and what does it cost».
        OfficeServicesBlock(cat = row.cat, ink = ink, onOpenService = onOpenService)
        // Coordinates: a direct maps link at the real coordinates when the row has them, and the
        // verification line with it — verified rows say so with the date, unverified rows say
        // so plainly. Never a name search, never a pin presented as verified.
        // Rows without coordinates get the no-map line and no button at all.
        if (row.hasCoordinates) {
            MutedText(
                if (row.hasVerifiedCoordinates) OfficesCopy.verifiedCoordsLine(row.coordinateVerifiedAt)
                else OfficesCopy.UNVERIFIED_COORDS_LINE
            )
            if (row.hasVerifiedCoordinates) RfButton(OfficesCopy.OPEN_MAPS, { onOpenMaps(row) })
        } else {
            MutedText(OfficesCopy.NO_COORDS_LINE)
        }
        RfButton(OfficesCopy.CLOSE, onClose)
    }
}


/**
 * The services a directory category covers, with the one fact that decides whether a person gets up and goes: what
 * it costs and whether it can be started online.
 *
 * Every line is the catalogue's own, and the rules are the service page's rules, applied to a summary: a fee is
 * printed only when its price is a published figure ([ServiceFacts.feeLine] skips «غير مؤكد» and empty rows), the
 * channel badge is [OnlineBadge] — which draws nothing for UNKNOWN, because a neutral badge is still a claim — and a
 * category the catalogue does not cover says so instead of borrowing a neighbouring category's tariff.
 */
@Composable
private fun OfficeServicesBlock(cat: String, ink: Color, onOpenService: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val services = remember(cat) { eg.rafeeq.app.offices.OfficeServices.forCat(context, cat) }
    if (cat.isBlank()) return
    SectionTitle(TransitServicesChrome.tr("الخدمات والرسوم"))
    if (services.isEmpty()) {
        MutedText(TransitServicesChrome.tr("الرسوم مش منشورة للتصنيف ده لسه."))
        return
    }
    services.forEach { service ->
        val status = remember(service.id) { eg.rafeeq.app.services.ServiceOnline.of(context, service.id)?.status }
        val fee = remember(service.id) { eg.rafeeq.app.services.ServiceFacts.feeLine(service.fees) }
        val more = remember(service.id) { eg.rafeeq.app.services.ServiceFacts.moreFees(service.fees) }
        val papers = remember(service.id) { eg.rafeeq.app.services.ServiceFacts.papersCount(service) }
        Column(
            Modifier.fillMaxWidth().clickable { onOpenService(service.id) }.padding(vertical = RafeeqSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    HamzaFix.fixHamza(service.name) ?: service.name,
                    fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f),
                )
                eg.rafeeq.app.services.ui.OnlineBadge(status)
            }
            if (fee != null) {
                MutedText(fee)
                if (more > 0) MutedText(TransitServicesChrome.tr("و{count} أنواع تانية", mapOf("count" to more)))
            } else {
                MutedText(TransitServicesChrome.tr("الرسوم مش منشورة للخدمة دي لسه."))
            }
            if (papers > 0) MutedText(TransitServicesChrome.tr("{count} ورقة", mapOf("count" to papers)))
        }
    }
}

@Composable
private fun NearestMetroLine(row: Office) {
    val lat = row.lat; val lng = row.lng
    if (lat == null || lng == null) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val nearest = remember(row.id, lat, lng) {
        runCatching {
            eg.rafeeq.app.transit.TransitRepo.load(context).metroStations.mapNotNull { st ->
                val slat = (st["lat"] as? Number)?.toDouble(); val slng = (st["lng"] as? Number)?.toDouble()
                val name = st["name"] as? String
                if (slat == null || slng == null || name.isNullOrBlank()) null
                else Triple(name, (st["lines"] as? List<*>)?.joinToString("، ") { when(it.toString()){"line1"->TransitServicesChrome.tr("الخط الأول");"line2"->TransitServicesChrome.tr("الخط الثاني");"line3"->TransitServicesChrome.tr("الخط الثالث");"line4"->TransitServicesChrome.tr("الخط الرابع");else->it.toString()} } ?: "", OfficesLogic.haversineKm(lat, lng, slat, slng))
            }.minByOrNull { it.third }
        }.getOrNull()
    }
    // A "nearest metro" hundreds of kilometres away (an office in Aswan, the
    // Cairo network) is not guidance; past a plausible trip it stays unsaid.
    if (nearest != null && nearest.third <= 15.0) MutedText(TransitServicesChrome.tr("أقرب محطة مترو: {station}", mapOf("station" to nearest.first)) + (if (nearest.second.isNotBlank()) " · ${nearest.second}" else "") + " · " + TransitServicesChrome.tr("{km} كم", mapOf("km" to OfficesLogic.formatKm(nearest.third))))
}

/** Unverified coordinates warn before directions; verified official pins open directly. */
@Composable
private fun UnverifiedOfficeRoute(row: Office, onOpenMaps: (Office) -> Unit) {
    var warn by remember(row.id) { mutableStateOf(false) }
    if (!warn) {
        RfButton(OfficesCopy.OPEN_MAPS, { warn = true })
    } else {
        MutedText(TransitServicesChrome.tr("النقطة دي غير موثّقة وممكن تكون في مكان تاني. راجع العنوان قبل ما تتحرك."))
        RfButton(SchoolsChrome.tr("فهمت، افتح الاتجاهات"), { onOpenMaps(row) })
        RfButtonSecondary(TransitServicesChrome.tr("إلغاء"), { warn = false })
    }
}
