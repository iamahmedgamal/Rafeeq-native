package eg.rafeeq.app.transit.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.DateFormat
import eg.rafeeq.app.transit.bus.BusBoardState
import eg.rafeeq.app.transit.bus.BusOperatorDescriptor
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusOperatorKind
import eg.rafeeq.app.transit.bus.BusSeatMap
import eg.rafeeq.app.transit.bus.BusSeatMapResult
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.BusTripOrigin
import eg.rafeeq.app.transit.bus.BusViewModel
import eg.rafeeq.app.transit.bus.UnifiedBusPlace
import eg.rafeeq.app.transit.bus.availability
import eg.rafeeq.app.transit.bus.filterBusTripsByDepartAfter
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.calmCardAccent
import eg.rafeeq.app.ui.theme.actionSoftText
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.warningTime
import eg.rafeeq.trains.BusAvailability
import eg.rafeeq.trains.CAIRO_ZONE
import eg.rafeeq.trains.formatMinutesOfDay
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/**
 * Live intercity-bus board («سوبر جيت»), mounted at the top of the
 * intercity tab (see IntercityTab). SuperJet-finish batch
 * (2026-12-11, Ahmed's transport review): same pattern as trains —
 * designed Nile/teal band with the brass dotted route travelling
 * inside it (internal motion only), searchable from/to fields, swap,
 * date calendar AND departure-time filter, company filter starting
 * at «الكل» with results grouped and labelled by company, Maps
 * handoff per place/trip. Tokens only (RafeeqType/RafeeqSpacing/
 * palette roles), Roles.kt extensions imported explicitly.
 *
 * SOURCES RULE (Ahmed, 2026-12-09): no source name, URL or "last
 * read" line on this screen — provenance lives in Profile >
 * «مصادر المعلومات» ([eg.rafeeq.app.transit.bus.BusSources]). The
 * only dates on this screen are the price-date lines under SNAPSHOT
 * price cards (Instinct answer 4). "احجز رسميًا" buttons are actions,
 * not citations.
 *
 * Truth rules, unchanged: 0 seats = sold out, missing = uncertain,
 * SuperJet availability never carries an invented count, a company
 * with no matching place says exactly that, booking stays a
 * deep-link to the company's own site.
 *
 * What this screen deliberately does NOT do:
 * - No seat map for High Jet / SuperJet / BlueBus: none exists on
 *   the public surface. Only GoBus trips get a "خريطة المقاعد" button.
 * - No live map, no vehicle location: none exists for any operator.
 * - No auto-refresh, no timer: the board loads when the user asks.
 */

private fun fmtEgp(v: Double): String {
    val f = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.ENGLISH))
    return f.format(v)
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/**
 * Google Maps directions to a bus place/station. Verified coordinates
 * (the operator's own published station record) go as the destination
 * pin; anything else goes as a name search — Maps resolves it, we
 * claim no pin. Same handoff shape as trains/metro.
 */
private fun openPlaceDirections(
    context: Context,
    name: String,
    latitude: Double?,
    longitude: Double?,
) {
    val destination = if (latitude != null && longitude != null) {
        "$latitude,$longitude"
    } else {
        Uri.encode("محطة أتوبيس $name")
    }
    openUrl(context, "https://www.google.com/maps/dir/?api=1&destination=$destination")
}


/** Drawn swap glyph (two vertical arrows) — same glyph as trains, no text-as-icon. */
@Composable
private fun BusSwapGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        val head = 4.dp.toPx()
        drawLine(color, Offset(w * 0.68f, h * 0.82f), Offset(w * 0.68f, h * 0.18f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f - head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f + head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.18f), Offset(w * 0.32f, h * 0.82f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f - head, h * 0.86f - head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f + head, h * 0.86f - head), stroke, StrokeCap.Round)
    }
}

@Composable
private fun BusMuted(text: String) {
    val p = LocalRafeeq.current
    Text(
        text,
        fontSize = RafeeqType.caption,
        color = p.mutedText,
        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
    )
}

@Composable
private fun BusAmber(text: String) {
    val p = LocalRafeeq.current
    Text(
        text,
        fontSize = RafeeqType.caption,
        fontWeight = FontWeight.Bold,
        color = p.warningTime,
        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
    )
}

@Composable
private fun BusPill(text: String) {
    val p = LocalRafeeq.current
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(p.actionSoft)
            .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
    ) {
        // [calmCardAccent], not [brand]: the pill sits on the wash, and brand on the dark wash is 2.01:1.
        Text(text, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.calmCardAccent, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BusBoardScreen(vm: BusViewModel) {
    val p = LocalRafeeq.current
    val context = LocalContext.current
    val operatorFilter by vm.operatorFilter.collectAsState()
    val placesState by vm.places.collectAsState()
    val from by vm.from.collectAsState()
    val to by vm.to.collectAsState()
    val date by vm.date.collectAsState()
    val board by vm.board.collectAsState()
    // Departure-time filter (minutes-of-day, wall clock); -1 = any time.
    var departAfter by rememberSaveable { mutableStateOf(-1) }
    val afterMinutes = departAfter.takeIf { it >= 0 }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                // Solid Nile band, same as the other transit sections.
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(p.nile)
                        // Was vertical = md: the band plus the section grid
                        // and the company row left no room for the fields
                        // (Mewiz, 2026-12-15).
                        .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
                ) {
                    // One line, not two (Mewiz, 2026-12-15: the date row and
                    // «اعرض الرحلات» must clear the fold). The second line only
                    // repeated what the card below it already says.
                    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                        Text(
                            "سوبر جيت والشركات",
                            color = p.paper,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = RafeeqType.title,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        )
                    }
                }
                // Company filter, folded to one line (Muse, 2026-12-15): the open chip row pushed «من»,
                // «إلى» and «اعرض الرحلات» below the fold, so the screen had to be scrolled before it could
                // be used. The current choice stays visible on one line; the full row opens on tap and folds
                // again after a pick. «الكل» is still the default and still first in the opened row.
                // Opened, the companies are the work line's ONE-ROW strip (Mewiz, 2026-12-15): a horizontal
                // LazyRow keeps every company one swipe away instead of wrapping the card to three rows.
                var companiesOpen by rememberSaveable { mutableStateOf(false) }
                val selectedCompanyAr = operatorFilter
                    ?.let { id -> vm.operators.firstOrNull { it.id == id }?.nameAr }
                    ?: "كل الشركات"
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RfChip(
                        text = selectedCompanyAr,
                        selected = true,
                        onClick = { companiesOpen = !companiesOpen },
                    )
                    TextButton(
                        onClick = { companiesOpen = !companiesOpen },
                        modifier = Modifier.height(40.dp),
                    ) {
                        Text(
                            if (companiesOpen) "طيّ" else "تغيير الشركة",
                            fontWeight = FontWeight.Bold,
                            fontSize = RafeeqType.body,
                        )
                    }
                }
                if (companiesOpen) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        item {
                            RfChip(
                                text = "الكل",
                                selected = operatorFilter == null,
                                onClick = { vm.selectOperatorFilter(null); companiesOpen = false },
                            )
                        }
                        items(vm.operators, key = { it.id }) { op ->
                            RfChip(
                                text = op.nameAr,
                                selected = operatorFilter == op.id,
                                onClick = { vm.selectOperatorFilter(op.id); companiesOpen = false },
                            )
                        }
                    }
                }

                val filterDescriptor = operatorFilter?.let { id ->
                    vm.operators.firstOrNull { it.id == id }
                }
                if (filterDescriptor?.kind == BusOperatorKind.HANDOFF) {
                    // The handoff card renders below the search card.
                } else {
                    when (val ps = placesState) {
                        BusViewModel.PlacesState.Idle, BusViewModel.PlacesState.Loading ->
                            BusMuted("جارٍ تحميل المحطات…")
                        is BusViewModel.PlacesState.Failed -> {
                            BusMuted(ps.reasonAr)
                            RfButtonSecondary(
                                text = "جرّب تاني",
                                onClick = { vm.loadPlaces() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        is BusViewModel.PlacesState.Ready -> {
                            if (ps.failedOperatorIds.isNotEmpty()) {
                                // The list that is on screen is NOT the whole list, and the person must be able
                                // to do something about it here, not by leaving the screen: name the company that
                                // failed and offer the same retry the empty state offers.
                                BusAmber(
                                    "قائمة محطات " +
                                        ps.failedOperatorIds.joinToString(" و") { vm.operatorNameAr(it) } +
                                        " ما اتحمّلتش دلوقتي، فمش داخلة في البحث ده.",
                                )
                                TextButton(onClick = { vm.loadPlaces() }) {
                                    Text(
                                        "جرّب تاني",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = RafeeqType.caption,
                                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                    )
                                }
                            }
                            // The two station fields and their directions
                            // buttons are one tight group (Mewiz, 2026-12-15):
                            // «بدّل المحطتين» now lives inside the «من» field
                            // instead of owning a 48dp row of its own, and the
                            // gap between the fields dropped from md to xs, so
                            // the date row and «اعرض الرحلات» clear the tab bar.
                            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                            BusPlacePickerRow(
                                label = "من",
                                place = from,
                                options = vm.placeOptions(ps.places, departure = true),
                                vm = vm,
                                onPick = { vm.selectFrom(it) },
                                trailing = {
                                    Box(
                                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                            .clickable { vm.swapPlaces() }
                                            .semantics { contentDescription = "بدّل المحطتين" },
                                        contentAlignment = Alignment.Center,
                                    ) { BusSwapGlyph(color = p.brand) }
                                },
                            )
                            from?.let { f ->
                                RfButtonSecondary(
                                    text = "اتجاه محطة القيام (${f.displayName}) على الخريطة",
                                    onClick = {
                                        val coords = f.coordinates()
                                        openPlaceDirections(context, f.displayName, coords?.first, coords?.second)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            BusPlacePickerRow(
                                label = "إلى",
                                place = to,
                                options = vm.placeOptions(ps.places, departure = false),
                                vm = vm,
                                onPick = { vm.selectTo(it) },
                            )
                            to?.let { t ->
                                RfButtonSecondary(
                                    text = "اتجاه محطة النزول (${t.displayName}) على الخريطة",
                                    onClick = {
                                        val coords = t.coordinates()
                                        openPlaceDirections(context, t.displayName, coords?.first, coords?.second)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            }  // end of the station-fields group
                            // Date calendar + departure-time filter, same
                            // pattern as trains. Past dates are never offered.
                                // Both on one line at caption size (Mewiz,
                                // 2026-12-15): as two 48dp rows they cost the
                                // button its place on the first screen.
                                Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { showDatePicker = true }, modifier = Modifier.height(36.dp)) {
                                        Text(
                                            "يوم السفر: $date${if (date == LocalDate.now(CAIRO_ZONE)) " (النهارده)" else ""}",
                                            fontWeight = FontWeight.Bold, fontSize = RafeeqType.caption,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    TextButton(onClick = { showTimePicker = true }, modifier = Modifier.height(36.dp)) {
                                        Text(
                                            if (afterMinutes != null) "القيام بعد ${formatMinutesOfDay(afterMinutes)}" else "القيام: أي وقت",
                                            fontWeight = FontWeight.Bold, fontSize = RafeeqType.caption,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            RfButton(
                                text = "اعرض الرحلات",
                                onClick = { vm.loadBoard() },
                                enabled = vm.canSearch(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (!vm.canSearch()) BusMuted("اختار نقطة القيام والوصول (لازم يكونوا مختلفين).")
                        }
                    }
                }
            }
        }

        when (val b = board) {
            BusViewModel.BoardUiState.Idle -> Unit
            BusViewModel.BoardUiState.Loading -> RfCard { BusMuted("جارٍ قراءة الرحلات من مواقع الشركات…") }
            is BusViewModel.BoardUiState.Handoff -> HandoffBusCard(b.descriptor, b.reasonAr)
            is BusViewModel.BoardUiState.Results -> {
                if (afterMinutes != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        RfChip(
                            text = "القيام بعد ${formatMinutesOfDay(afterMinutes)}",
                            selected = true,
                            onClick = { departAfter = -1 },
                        )
                    }
                }
                b.groups.forEach { group ->
                    BusOperatorGroupSection(group, afterMinutes, vm)
                }
                // Live-seats boards per operator, under the trip results.
                // Each engine fails alone; section hides itself without
                // a concrete from/to (never «الكل»).
                val fromPlace = from
                val toPlace = to
                if (fromPlace != null && toPlace != null) {
                    val goBus = remember(fromPlace.displayName, toPlace.displayName) {
                        BusLiveWiring.goBusEngine({ fromPlace.displayName }, { toPlace.displayName })
                    }
                    if (operatorFilter == null || operatorFilter == BusOperatorIds.GOBUS) LiveSeatsBoardSection("المقاعد الحية — جو باص", goBus, BusOperatorIds.GOBUS, fromPlace.displayName, toPlace.displayName, date, bookingUrl = "https://go-bus.com", loadingAr = "بندوّر على رحلات في محطات الشركة جوه المدينة…")
                    val highJet = remember(fromPlace.displayName, toPlace.displayName) {
                        BusLiveWiring.highJetEngine({ fromPlace.displayName }, { toPlace.displayName })
                    }
                    if (operatorFilter == null || operatorFilter == BusOperatorIds.HIGHJET) LiveSeatsBoardSection("المقاعد الحية — هاي جيت", highJet, BusOperatorIds.HIGHJET, fromPlace.displayName, toPlace.displayName, date, bookingUrl = "https://new.highjet-eg.com")
                    // سوبر جيت: المشغّل الحيّ التالت. نداءاته لكل زوج محطات، فالبطاقة بتجمّع الرحلة الواحدة
                    // اللي بتظهر من أكتر من محطة صعود تحت معاد واحد ومحطات الصعود كقائمة.
                    val superJet = remember(fromPlace.displayName, toPlace.displayName) {
                        BusLiveWiring.superJetEngine({ fromPlace.displayName }, { toPlace.displayName })
                    }
                    if (operatorFilter == null || operatorFilter == BusOperatorIds.SUPERJET) LiveSeatsBoardSection("المقاعد الحية — سوبر جيت", superJet, BusOperatorIds.SUPERJET, fromPlace.displayName, toPlace.displayName, date, bookingUrl = "https://superjet-eg.com")
                    val whiteBus = remember(fromPlace.displayName, toPlace.displayName) {
                        BusLiveWiring.whiteBusEngine({ fromPlace.displayName }, { toPlace.displayName })
                    }
                    if (operatorFilter == null || operatorFilter == BusOperatorIds.WHITEBUS) LiveSeatsBoardSection("المقاعد الحية — وايت باص", whiteBus, BusOperatorIds.WHITEBUS, fromPlace.displayName, toPlace.displayName, date, bookingUrl = "https://whitebusegypt.com")
                }
                // Handoff companies are part of «الكل»: their honest
                // cards sit under the live results, never hidden.
                if (operatorFilter == null) {
                    vm.operators
                        .filter { it.kind == BusOperatorKind.HANDOFF }
                        .forEach { descriptor ->
                            HandoffBusCard(descriptor, descriptor.handoffReasonAr ?: "")
                        }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(CAIRO_ZONE).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(CAIRO_ZONE).toLocalDate()
                    return !d.isBefore(LocalDate.now(CAIRO_ZONE))
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        vm.setDate(Instant.ofEpochMilli(ms).atZone(CAIRO_ZONE).toLocalDate())
                    }
                    showDatePicker = false
                }) { Text("اختار", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء", fontWeight = FontWeight.Bold) }
            },
        ) { DatePicker(state = pickerState) }
    }
    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = (afterMinutes ?: (8 * 60)) / 60,
            initialMinute = (afterMinutes ?: (8 * 60)) % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("القيام بعد", fontWeight = FontWeight.ExtraBold, fontSize = RafeeqType.title) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    departAfter = timeState.hour * 60 + timeState.minute
                    showTimePicker = false
                }) { Text("اختار", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        departAfter = -1
                        showTimePicker = false
                    }) { Text("أي وقت", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { showTimePicker = false }) {
                        Text("إلغاء", fontWeight = FontWeight.Bold)
                    }
                }
            },
        )
    }
}

/**
 * Searchable place field over the merged operator lists: normalised
 * contains on the Arabic and English names, exact match first (trains
 * pattern). Each entry is labelled with the companies serving it, so
 * coverage is stated, never implied.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BusPlacePickerRow(
    label: String,
    place: UnifiedBusPlace?,
    options: List<UnifiedBusPlace>,
    vm: BusViewModel,
    onPick: (UnifiedBusPlace) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, options) {
        if (query.isBlank()) options
        else {
            val normalized = normaliseBusPlaceName(query)
            val exact = options.filter { it.key == normalized }
            val contains = options.filter { option ->
                option.key.contains(normalized) ||
                    (option.nameEn?.lowercase()?.contains(query.trim().lowercase()) == true)
            }
            (exact + contains).distinctBy { it.key }
        }
    }
    val shown = matches.take(8)
    // The field is inside the screen's scrolling column, so an opened list is laid out BELOW the field and, for
    // «إلى» (which sits ~216px lower than «من»), entirely under the fold: the log showed options=66, shown=8 and
    // the screen showed nothing at all. Asking the scroll container to bring the picker into view when it opens
    // is the smallest fix that leaves the board's shape alone.
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(expanded) { if (expanded) runCatching { bringIntoView.bringIntoView() } }
    // One line per render of each field: the «إلى» list came up empty while «من» had two rows, and neither the
    // hierarchy nor the pixels showed a single row — so the count has to come from the code, not from guessing.
    android.util.Log.d(
        "RafeeqBus",
        "picker label=$label options=${options.size} matches=${matches.size} shown=${shown.size} " +
            "expanded=$expanded query='$query'",
    )
    Column(Modifier.bringIntoViewRequester(bringIntoView)) {
        Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                .background(p.actionSoft)
                .clickable { expanded = !expanded }.padding(horizontal = RafeeqSpacing.sm),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    place?.displayName ?: "اختار محطة",
                    // The field sits on [actionSoft], which follows the theme: light mint on the light palettes,
                    // #1E4149 on the dark ones. [actionSoftText] is the ink for whichever one is in play — dark
                    // nile on light, paper on dark — so «القاهرة» reads on both (10.2:1 on the dark wash).
                    color = p.actionSoftText,
                    fontWeight = FontWeight.Bold, fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
        }
        if (expanded) {
            Column(Modifier.padding(top = RafeeqSpacing.xs)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("اكتب اسم المحطة أو المدينة...", fontSize = RafeeqType.body) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // The rows live in a capped, self-scrolling list. They used to grow the page instead, so on a
                // 390dp screen the «إلى» field — which sits ~216px lower than «من» — opened with its first row
                // exactly at the fold: a search box, no stations, and nothing to tap (runner, 2026-12-16). The
                // cap keeps the field, its rows and the date row on one screen at any font size.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 224.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                shown.forEach { candidate ->
                    // A company's own station is a detail of its city, not a rival row: indented, with the
                    // city named on its caption line. Cities keep the full-width, unindented row.
                    val station = !candidate.isCity
                    Column(
                        Modifier.fillMaxWidth()
                            .then(if (station) Modifier.padding(start = RafeeqSpacing.lg) else Modifier)
                            .clickable { onPick(candidate); expanded = false; query = "" }
                            .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.sm),
                    ) {
                        Text(
                            candidate.displayName +
                                (candidate.nameEn?.takeIf { it != candidate.displayName }
                                    ?.let { " ($it)" } ?: ""),
                            fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        BusMuted(
                            (candidate.regionName?.let { "محطة في $it · " } ?: "") +
                                candidate.operatorIds()
                                    .joinToString(" · ") { vm.operatorNameAr(it) },
                        )
                    }
                }
                }
                if (matches.isEmpty()) {
                    BusMuted("مفيش محطة بالاسم ده في قوائم الشركات.")
                } else if (matches.size > shown.size) {
                    BusMuted("${matches.size - shown.size} محطة كمان — كمّل الكتابة عشان تضيّق النتيجة.")
                }
            }
        }
    }
}

/** One company's grouped answer: header, then its trips or its honest note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusOperatorGroupSection(
    group: BusViewModel.OperatorGroup,
    afterMinutes: Int?,
    vm: BusViewModel,
) {
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        Text(
            group.nameAr,
            fontWeight = FontWeight.ExtraBold,
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
        )
        when {
            group.noMatch -> RfCard {
                BusMuted(
                    "${group.nameAr} مفيهاش محطة بالاسم ده في قائمتها، فما اتسألتش عن الخط ده — " +
                        "ده مش معناه إنها مش بتخدمه من محطة تانية.",
                )
            }
            else -> when (val state = group.state) {
                null, BusBoardState.Idle, BusBoardState.Loading -> Unit
                is BusBoardState.Live -> {
                    val shown = filterBusTripsByDepartAfter(state.trips, afterMinutes)
                    when {
                        state.trips.isEmpty() -> RfCard {
                            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                BusMuted("مفيش رحلات للخط ده في اليوم ده حسب الشركة — ده مش معناه إن الخط موقوف.")
                                RfButtonSecondary(
                                    text = "احجز من موقع الشركة ↗",
                                    onClick = { uri.openUri(state.bookUrl) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        shown.isEmpty() -> RfCard {
                            BusMuted(
                                "مفيش قيام بعد ${formatMinutesOfDay(afterMinutes ?: 0)} عند ${group.nameAr} في اليوم ده — " +
                                    "جرّب وقت بدري أو شيل الفلتر.",
                            )
                        }
                        else -> {
                            BusMuted("الرحلات دي مقروءة دلوقتي من موقع الشركة — المقاعد ممكن تتغير.")
                            // How many trips the model actually holds for this company: the board showed one
                            // card while GoBus's answer for one station pair alone carried four.
                            android.util.Log.d(
                                "RafeeqBus",
                                "group ${group.operatorId} trips=${state.trips.size} shown=${shown.size} " +
                                    "first=${state.trips.firstOrNull()?.departAt} last=${state.trips.lastOrNull()?.departAt}",
                            )
                            // Every trip the company answered with, in its own bounded scroller. The page's own
                            // scroll never moved on the runner (five swipes, identical bounds), so with 11 GoBus
                            // trips — the 23:00 among them — only the first card was reachable. A capped list that
                            // scrolls itself keeps the board's shape and makes all 11 reachable.
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 520.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                            ) {
                                shown.forEach { trip -> LiveBusTripCard(trip, state.bookUrl, group.nameAr, vm) }
                            }
                        }
                    }
                }
                is BusBoardState.Snapshot -> {
                    RfCard {
                        BusAmber(
                            "الموقع ما ردّش، فدي عينة محفوظة مش رحلات حية: أسعار يوم " +
                                DateFormat.dmy(state.travelDate) +
                                ". التوافر غير مؤكد، والمواعيد مش مذكورة في العينة.",
                        )
                    }
                    filterBusTripsByDepartAfter(state.trips, afterMinutes).forEach { trip ->
                        LiveBusTripCard(trip, state.bookUrl, group.nameAr, vm)
                    }
                }
                is BusBoardState.Handoff -> HandoffBusCard(state.descriptor, state.reasonAr)
                is BusBoardState.Unavailable -> RfCard {
                    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        BusMuted(state.reasonAr)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                            RfButtonSecondary(text = "جرّب تاني", onClick = { vm.loadBoard() })
                            if (state.bookUrl.isNotEmpty()) {
                                RfButtonSecondary(
                                    text = "احجز من موقع الشركة ↗",
                                    onClick = { uri.openUri(state.bookUrl) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HandoffBusCard(descriptor: BusOperatorDescriptor, reasonAr: String) {
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            Text(
                descriptor.nameAr,
                fontWeight = FontWeight.ExtraBold,
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            )
            BusMuted(reasonAr)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                val booking = descriptor.bookingUrl ?: descriptor.siteUrl
                if (!booking.isNullOrEmpty()) {
                    RfButton(text = "افتح موقع الحجز ↗", onClick = { uri.openUri(booking) })
                }
                descriptor.dialNumber?.let { number ->
                    RfButtonSecondary(
                        text = "اتصل بـ $number",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
                            }
                        },
                    )
                }
            }
        }
    }
}

/** One trip: times biggest, brass route inside the card, company badge, truth-ruled seats. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveBusTripCard(trip: BusTrip, bookUrl: String, companyNameAr: String, vm: BusViewModel) {
    val p = LocalRafeeq.current
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val seatMaps by vm.seatMaps.collectAsState()
    val seatBusy by vm.seatMapBusy.collectAsState()
    var seatsOpen by rememberSaveable(trip.id) { mutableStateOf(false) }
    val isSnapshot = trip.originKind == BusTripOrigin.SNAPSHOT
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            // FlowRow: two 28sp times + «اليوم التالي» + the company pill
            // cannot all breathe on one 393dp line — the pill wraps under
            // the times instead of squeezing them.
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
            ) {
                if (trip.departAt != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                    ) {
                        Text(
                            trip.departHhMm() ?: "",
                            fontSize = RafeeqType.display, fontWeight = FontWeight.ExtraBold,
                        )
                        Text("←", fontSize = RafeeqType.heading, color = p.mutedText)
                        Text(
                            trip.arriveHhMm() ?: "؟",
                            fontSize = RafeeqType.display, fontWeight = FontWeight.ExtraBold,
                        )
                        if (trip.arrivesNextDay()) BusMuted("(اليوم التالي)")
                    }
                } else {
                    Text(
                        "الموعد غير مذكور في العينة",
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.ExtraBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(p.goldSurface)
                        .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
                ) {
                    Text(
                        companyNameAr,
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.goldText,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                "${trip.fromName} ← ${trip.toName}",
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            )
            trip.fromAddress?.let { BusMuted("محطة القيام: $it") }
            trip.toAddress?.let { BusMuted("محطة النزول: $it") }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
            ) {
                trip.className?.let { BusPill(it) }
                trip.durationMin?.let { BusMuted("المدة: $it دقيقة") }
            }
            when {
                isSnapshot && trip.priceNoteAr != null -> BusAmber(trip.priceNoteAr)
                trip.fareEgp != null -> Text(
                    "السعر: ${fmtEgp(trip.fareEgp)} ج.م",
                    fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.ExtraBold,
                )
                else -> BusMuted("السعر غير مذكور")
            }
            when (val availability = trip.availability()) {
                is BusAvailability.Available -> {
                    val count = availability.seatsRemaining
                    BusPill(if (count != null) "متاح · $count مقعد" else "متاح")
                }
                BusAvailability.SoldOut -> BusAmber("نفدت — الرحلة دي اتباعت")
                is BusAvailability.Uncertain -> BusAmber("التوافر غير مؤكد")
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                if (trip.bookable && !isSnapshot) {
                    RfButton(text = "احجز رسميًا ↗", onClick = { uri.openUri(bookUrl) })
                } else if (isSnapshot) {
                    RfButtonSecondary(text = "موقع الشركة ↗", onClick = { uri.openUri(bookUrl) })
                }
                if (trip.operator == BusOperatorIds.GOBUS && trip.tripDataId != null) {
                    RfButtonSecondary(
                        text = if (seatsOpen) "اخفي خريطة المقاعد" else "خريطة المقاعد",
                        onClick = {
                            seatsOpen = !seatsOpen
                            if (seatsOpen) vm.loadSeatMap(trip)
                        },
                    )
                }
                if (trip.fromName.isNotBlank() && trip.fromName != "؟") {
                    RfButtonSecondary(
                        text = "اتجاه محطة القيام",
                        onClick = {
                            openPlaceDirections(context, trip.fromName, trip.fromLatitude, trip.fromLongitude)
                        },
                    )
                }
                if (trip.toName.isNotBlank() && trip.toName != "؟") {
                    RfButtonSecondary(
                        text = "اتجاه محطة النزول",
                        onClick = {
                            openPlaceDirections(context, trip.toName, trip.toLatitude, trip.toLongitude)
                        },
                    )
                }
            }
            if (seatsOpen) {
                when {
                    seatBusy.contains(trip.id) -> BusMuted("جارٍ قراءة خريطة المقاعد…")
                    else -> when (val map = seatMaps[trip.id]) {
                        null -> BusMuted("اضغط تاني لو الخريطة ما ظهرتش.")
                        is BusSeatMapResult.Failed -> {
                            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                BusMuted("خريطة المقاعد ما اتقرتش — جرّب تاني.")
                                RfButtonSecondary(
                                    text = "جرّب تاني",
                                    onClick = { vm.loadSeatMap(trip) },
                                )
                            }
                        }
                        is BusSeatMapResult.Ok -> BusSeatMapView(map.map)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusSeatMapView(map: BusSeatMap) {
    val p = LocalRafeeq.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        BusMuted(
            "فاضي: ${map.free} من ${map.total} مقعد" +
                (if (map.unknown > 0) " · ${map.unknown} غير مؤكد" else ""),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
        ) {
            map.seats
                .sortedWith(compareBy({ it.row ?: Int.MAX_VALUE }, { it.col ?: Int.MAX_VALUE }, { it.no }))
                .forEach { seat ->
                    val (bg, fg) = when (seat.taken) {
                        false -> p.actionSoft to p.actionSoftText
                        true -> p.actionSoft.copy(alpha = 0.4f) to p.mutedText
                        null -> p.goldSurface to p.goldText
                    }
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(bg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            seat.no.toString(),
                            fontSize = RafeeqType.caption,
                            fontWeight = if (seat.taken == false) FontWeight.Bold else FontWeight.Normal,
                            color = fg,
                        )
                    }
                }
        }
        BusMuted("المقاعد دي لحظة القراءة بس — ممكن تتغير. الأخضر فاضي، والرمادي محجوز، والذهبي غير مؤكد.")
    }
}
