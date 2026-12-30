package eg.rafeeq.app.transit.ui

import androidx.compose.ui.draw.rotate
import eg.rafeeq.app.transit.bus.BusClassNames
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.transit.DateFormat
import eg.rafeeq.app.transit.bus.BusDepartureIndex
import eg.rafeeq.app.transit.bus.BusBoardState
import eg.rafeeq.app.transit.bus.BusOperatorDescriptor
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusOperatorKind
import eg.rafeeq.app.transit.bus.BusSeatMap
import eg.rafeeq.app.transit.bus.BusSeatMapResult
import eg.rafeeq.app.transit.bus.honestSeatCount
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.BusTripOrigin
import eg.rafeeq.app.transit.bus.BusViewModel
import eg.rafeeq.app.transit.bus.UnifiedBusPlace
import eg.rafeeq.app.transit.bus.GovernoratePickData
import eg.rafeeq.app.transit.bus.availability
import eg.rafeeq.app.transit.bus.busPlaceLabel
import eg.rafeeq.app.transit.bus.buildGovernorateIndex
import eg.rafeeq.app.transit.bus.filterBusTripsByDepartAfter
import eg.rafeeq.app.transit.bus.busTripConfirmedAvailable
import eg.rafeeq.app.transit.bus.searchBusPickerPlaces
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.calmCardAccent
import eg.rafeeq.app.ui.theme.actionSoftText
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.warningTime
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.trains.BusAvailability
import eg.rafeeq.trains.CAIRO_ZONE
import eg.rafeeq.app.transit.DepartAfterText
import eg.rafeeq.trains.formatMinutesOfDay
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import androidx.compose.foundation.layout.widthIn
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.transit.bus.busDepartureHours
import eg.rafeeq.app.transit.bus.busDepartMinutesOfDay
import eg.rafeeq.app.transit.bus.busTimelessCount
import eg.rafeeq.app.ui.theme.RafeeqRadius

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

internal fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/**
 * Google Maps directions to a bus place/station. Verified coordinates
 * (the operator's own published station record) go as the destination
 * pin; anything else goes as a name search — Maps resolves it, we
 * claim no pin. Same handoff shape as trains/metro.
 */
internal fun openPlaceDirections(
    context: Context,
    name: String,
    latitude: Double?,
    longitude: Double?,
) {
    val destination = if (latitude != null && longitude != null) {
        "$latitude,$longitude"
    } else {
        Uri.encode(TransitServicesChrome.tr("محطة أتوبيس {name}", mapOf("name" to name)))
    }
    openUrl(context, "https://www.google.com/maps/dir/?api=1&destination=$destination")
}


/** Drawn swap glyph (two vertical arrows) — same glyph as trains, no text-as-icon. */

@Composable
private fun BusMuted(text: String, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    Text(
        text,
        modifier = modifier,
        fontSize = RafeeqType.caption,
        fontWeight = FontWeight.Bold,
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
    var availableOnly by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    // The band names the company the board is showing, not a phrase. «سوبر جيت والشركات» meant nothing to
    // Ahmed (his video, 25 Dec: «يعني ايه سوبر جيت والشركات؟»); with no filter the honest name is «كل الشركات»,
    // which is exactly what the list below is.
    val selectedCompanyAr = operatorFilter
        ?.let { id -> vm.operators.firstOrNull { it.id == id }?.nameAr }
        ?: TransitServicesChrome.tr("كل الشركات")

    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                // Solid Nile band, same as the other transit sections.
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control))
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
                            selectedCompanyAr,
                            color = p.paper,
                            fontWeight = FontWeight.Bold,
                            fontSize = RafeeqType.title,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        )
                    }
                }
                // Company filter, folded to one line (Muse, 2026-12-15): the open chip row pushed «من»,
                // «إلى» and «اعرض الرحلات» below the fold, so the screen had to be scrolled before it could
                // be used. The current choice stays visible on one line; the full row opens on tap and folds
                // again after a pick. «الكل» is still the default and still first in the opened row.
                // Opened, the companies wrap so every option is visible without a hidden horizontal gesture.
                var companiesOpen by rememberSaveable { mutableStateOf(false) }
                // ONE selector element (screenshot review 2026-12-17): a
                // selected chip plus a «تغيير الشركة» text button were two
                // controls for one filter, and neither said which opens the
                // list. Now one 48dp field naming the filter and its value,
                // with a chevron; the company row opens under it.
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                        .background(p.actionSoft)
                        .border(1.dp, p.dividerLine, RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                        .clickable { companiesOpen = !companiesOpen }
                        .padding(horizontal = RafeeqSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        TransitServicesChrome.tr("الشركة: {company}", mapOf("company" to selectedCompanyAr)),
                        color = p.actionSoftText, fontWeight = FontWeight.Bold,
                        fontSize = RafeeqType.body,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // One icon that turns instead of two that swap (21 Dec).
                    val companiesTurn by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (companiesOpen) 180f else 0f,
                        animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.FAST),
                        label = "bus-companies-turn",
                    )
                    Icon(
                        painterResource(R.drawable.rf_chevron_down),
                        contentDescription = null, tint = p.brandText,
                        modifier = Modifier.size(16.dp).rotate(companiesTurn),
                    )
                }
                if (companiesOpen) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                    ) {
                        RfChip(
                            text = TransitServicesChrome.tr("الكل"),
                            selected = operatorFilter == null,
                            onClick = { vm.selectOperatorFilter(null); companiesOpen = false },
                        )
                        vm.operators.forEach { op ->
                            RfChip(
                                text = TransitServicesChrome.tr(op.nameAr),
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
                            BusMuted(TransitServicesChrome.tr("بنجهّز المحطات…"))
                        is BusViewModel.PlacesState.Failed -> {
                            BusMuted(ps.reasonAr)
                            RfButtonSecondary(
                                text = TransitServicesChrome.tr("جرّب تاني"),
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
                                    TransitServicesChrome.tr("قائمة محطات ") +
                                        ps.failedOperatorIds.joinToString(TransitServicesChrome.tr(" و")) { vm.operatorNameAr(it) } +
                                        TransitServicesChrome.tr(" ما اتحمّلتش دلوقتي، فمش داخلة في البحث ده."),
                                )
                                RfTextAction(TransitServicesChrome.tr("جرّب تاني"), { vm.loadPlaces() })
                            }
                            // The two station fields and their directions
                            // buttons are one tight group (Mewiz, 2026-12-15):
                            // «بدّل المحطتين» now lives inside the «من» field
                            // instead of owning a 48dp row of its own, and the
                            // gap between the fields dropped from md to xs, so
                            // the date row and «اعرض الرحلات» clear the tab bar.
                            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                            BusPlacePickerRow(
                                label = TransitServicesChrome.tr("من"),
                                place = from,
                                options = vm.pickerOptions(ps.places),
                                vm = vm,
                                onPick = { vm.selectFrom(it) },
                                onDirections = from?.let { f -> { val coords = f.coordinates(); openPlaceDirections(context, f.displayName, coords?.first, coords?.second) } },
                            )
                            // The one swap button (Muse, 2026-12-19: «وحّد زر الأتوبيس»): it was left on its own
                            // glyph on purpose while the other modes were unified; it draws the shared button now,
                            // between the fields where it has always been.
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                TransitSwapButton(TransitServicesChrome.tr("بدّل المحطتين")) { vm.swapPlaces() }
                            }
                            BusPlacePickerRow(
                                label = TransitServicesChrome.tr("إلى"),
                                place = to,
                                options = vm.pickerOptions(ps.places),
                                vm = vm,
                                onPick = { vm.selectTo(it) },
                                onDirections = to?.let { t -> { val coords = t.coordinates(); openPlaceDirections(context, t.displayName, coords?.first, coords?.second) } },
                            )
                            }  // end of the station-fields group
                            // Date calendar + departure-time filter, same
                            // pattern as trains. Past dates are never offered.
                                // Both on one line at caption size (Mewiz,
                                // 2026-12-15): as two 48dp rows they cost the
                                // button its place on the first screen.
                                // Date/time are bordered 40dp chips with a
                                // chevron (screenshot review 2026-12-17):
                                // as bare teal text they read as fixed
                                // information, not as choices.
                                // Both chips carry weight(1f) (main, 23 Dec, run 837): at 1.4 against 1 they drew 557px and
                                // 397px - a 160px difference between two choices of the same rank, one glued to each
                                // margin. Equal weights give them the same width at any screen, the same rule the station
                                // fields and the trains row follow.
                                Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
                                            .background(p.actionSoft)
                                            .border(1.dp, p.dividerLine, RoundedCornerShape(RafeeqRadius.control))
                                            .clickable { showDatePicker = true }
                                            .padding(horizontal = RafeeqSpacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            TransitServicesChrome.tr("يوم السفر: {date}", mapOf("date" to eg.rafeeq.app.transit.DateFormat.travelDay(date, LocalDate.now(CAIRO_ZONE)))),
                                            color = p.actionSoftText,
                                            fontWeight = FontWeight.Bold, fontSize = RafeeqType.caption,
                                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                            // A cut date says nothing (review, 29 Dec 2026): at a phone width «يوم السفر:
                                            // الخميس 1 يناير» lost the day it was naming. Two lines, and the ellipsis is
                                            // only the last resort past that.
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(painterResource(R.drawable.rf_chevron_down), contentDescription = null, tint = p.brandText, modifier = Modifier.size(16.dp))
                                    }
                                    Row(
                                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
                                            .background(p.actionSoft)
                                            .border(1.dp, p.dividerLine, RoundedCornerShape(RafeeqRadius.control))
                                            .clickable { showTimePicker = true }
                                            .padding(horizontal = RafeeqSpacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            DepartAfterText.label(afterMinutes) { formatMinutesOfDay(it) },
                                            color = p.actionSoftText,
                                            fontWeight = FontWeight.Bold, fontSize = RafeeqType.caption,
                                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                            // Same as the travel-day chip beside it (review, 29 Dec 2026): «بعد ١٢:٣٠ م»
                                            // was cut to «بعد ١٢:٣٠ …», a time with no meridiem.
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(painterResource(R.drawable.rf_chevron_down), contentDescription = null, tint = p.brandText, modifier = Modifier.size(16.dp))
                                    }
                                }
                            // The disabled reason sits ABOVE the button, in
                            // the open: under it the floating R covered its
                            // first words (screenshot 43-superjet).
                            if (!vm.canSearch()) BusMuted(TransitServicesChrome.tr("اختار نقطة القيام والوصول (لازم يكونوا مختلفين)."))
                            // The one action, distinct from the fields:
                            // enabled = solid brand with white text;
                            // disabled = darker than the actionSoft fields
                            // with a border and muted-but-readable text, so
                            // field and button never share one flat colour.
                            val canSearch = vm.canSearch()
                            Box(
                                Modifier.fillMaxWidth().height(FusionTokens.actionHeight).clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                                    .background(if (canSearch) p.brand else if (LocalIsDark.current) p.night2 else p.paper)
                                    // Dimmer while disabled (Gemini's 48-shot review, item 12): the paper fill and a
                                    // full-strength hairline read as a live button in the light theme, so the edge and
                                    // the label both step back. Nothing moves and nothing changes size - the button is
                                    // still where it will be when it turns on.
                                    .then(if (canSearch) Modifier else Modifier.border(1.dp, p.dividerLine.copy(alpha = .55f), RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card)))
                                    .clickable(enabled = canSearch) { vm.loadBoard() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    TransitServicesChrome.tr("اعرض الرحلات"),
                                    color = if (canSearch) Color.White else p.mutedText.copy(alpha = .65f),
                                    fontWeight = FontWeight.Bold, fontSize = RafeeqType.body,
                                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        when (val b = board) {
            BusViewModel.BoardUiState.Idle -> Unit
            BusViewModel.BoardUiState.Loading -> RfCard { BusMuted(TransitServicesChrome.tr("جارٍ قراءة الرحلات من مواقع الشركات…")) }
            is BusViewModel.BoardUiState.Handoff -> HandoffBusCard(b.descriptor, b.reasonAr)
            is BusViewModel.BoardUiState.Results -> {
                if (afterMinutes != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        RfChip(
                            text = TransitServicesChrome.tr("القيام بعد {time}", mapOf("time" to (formatMinutesOfDay(afterMinutes)))),
                            selected = true,
                            onClick = { departAfter = -1 },
                        )
                    }
                }
                RfChip(TransitServicesChrome.tr("المتاح بس"), selected = availableOnly) { availableOnly = !availableOnly }
                b.groups.forEach { group ->
                    BusOperatorGroupSection(group, afterMinutes, vm, availableOnly)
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
                    if ((operatorFilter == null || operatorFilter == BusOperatorIds.GOBUS) && b.groups.none { it.operatorId == BusOperatorIds.GOBUS && it.state is BusBoardState.Live }) LiveSeatsBoardSection(TransitServicesChrome.tr("المقاعد الحية — جو باص"), goBus, BusOperatorIds.GOBUS, fromPlace.displayName, toPlace.displayName, date, bookingUrl = "https://go-bus.com", loadingAr = TransitServicesChrome.tr("بندوّر على رحلات في محطات الشركة جوه المدينة…"), availableOnly = availableOnly)
                    val highJet = remember(fromPlace.displayName, toPlace.displayName) {
                        BusLiveWiring.highJetEngine({ fromPlace.displayName }, { toPlace.displayName })
                    }
                    if ((operatorFilter == null || operatorFilter == BusOperatorIds.HIGHJET) && b.groups.none { it.operatorId == BusOperatorIds.HIGHJET && it.state is BusBoardState.Live }) LiveSeatsBoardSection(TransitServicesChrome.tr("المقاعد الحية — هاي جيت"), highJet, BusOperatorIds.HIGHJET, fromPlace.displayName, toPlace.displayName, date, bookingUrl = "https://new.highjet-eg.com", availableOnly = availableOnly)
                    // SuperJet's primary board now uses the verified station API, so do not query it twice.
                    val whiteBus = remember(fromPlace.displayName, toPlace.displayName) {
                        BusLiveWiring.whiteBusEngine({ fromPlace.displayName }, { toPlace.displayName })
                    }
                    if (operatorFilter == null || operatorFilter == BusOperatorIds.WHITEBUS) LiveSeatsBoardSection(TransitServicesChrome.tr("المقاعد الحية — وايت باص"), whiteBus, BusOperatorIds.WHITEBUS, fromPlace.displayName, toPlace.displayName, date, bookingUrl = "https://whitebusegypt.com", availableOnly = availableOnly)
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
            initialSelectedDateMillis = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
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
                RfTextAction(TransitServicesChrome.tr("اختار"), {
                    pickerState.selectedDateMillis?.let { ms ->
                        vm.setDate(Instant.ofEpochMilli(ms).atZone(CAIRO_ZONE).toLocalDate())
                    }
                    showDatePicker = false
                })
            },
            dismissButton = {
                RfTextAction(TransitServicesChrome.tr("إلغاء"), { showDatePicker = false })
            },
        ) { eg.rafeeq.app.ui.kit.ArabicDatePicker(state = pickerState) }
    }
    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = (afterMinutes ?: (8 * 60)) / 60,
            initialMinute = (afterMinutes ?: (8 * 60)) % 60,
            is24Hour = true,
        )
        // A picker is not a confirmation, so it is the app's picker panel, not a ConfirmModal and not Material's
        // AlertDialog (main, 22 Dec).
        eg.rafeeq.app.ui.kit.RfPickerDialog(
            open = showTimePicker,
            title = TransitServicesChrome.tr("القيام بعد"),
            onDismiss = { showTimePicker = false },
            content = { TimePicker(state = timeState) },
            actions = {
                RfTextAction(TransitServicesChrome.tr("اختار"), {
                    departAfter = timeState.hour * 60 + timeState.minute
                    showTimePicker = false
                })
                RfTextAction(TransitServicesChrome.tr("أي وقت"), {
                    departAfter = -1
                    showTimePicker = false
                })
                RfTextAction(TransitServicesChrome.tr("إلغاء"), { showTimePicker = false })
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
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun BusPlacePickerRow(
    label: String,
    place: UnifiedBusPlace?,
    options: List<UnifiedBusPlace>,
    vm: BusViewModel,
    onPick: (UnifiedBusPlace) -> Unit,
    onDirections: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // «محافظة ← مدينة» (Ahmed, 19 Dec): the governorate is a filter above the same list, not a second screen.
    // The two tables are data with a source per row (see GovernoratePickData); a place no source places in a
    // governorate stays in the list under «أماكن مش مربوطة» — it is never dropped, because a place that vanishes
    // is a trip the rider cannot find.
    val context = LocalContext.current
    val governorateTables = remember(context) { GovernoratePickData.load(context) }
    val governorateIndex = remember(options, governorateTables) {
        buildGovernorateIndex(options, governorateTables.cityTable, governorateTables.highJetStops)
    }
    var governorate by rememberSaveable { mutableStateOf<String?>(null) }
    val matches = remember(query, options, governorateIndex, governorate) {
        searchBusPickerPlaces(options, governorateIndex, query, governorate)
    }
    val shown = matches
    // «اعرض الكل أو قايمة كاملة بمجموعات محافظة» (Ahmed, 25 Dec, on build 488): the list was capped to a 224dp
    // window with its own scroll inside the screen's scroll, so a Super Jet city showed the first few rows and the
    // rest sat behind a scroll nobody could see. The whole list is drawn now, grouped by governorate, and the page
    // itself scrolls.
    val keyToGovernorate = remember(governorateIndex) {
        buildMap<String, String> {
            governorateIndex.governorates.forEach { group ->
                group.cities.forEach { city -> city.placeKeys.forEach { key -> put(key, group.governorate) } }
            }
        }
    }
    val groupedShown = remember(shown, governorate, keyToGovernorate) {
        if (governorate != null) listOf(governorate to shown)
        else shown.groupBy { keyToGovernorate[it.key] }.toList()
            .sortedWith(compareBy({ it.first == null }, { it.first ?: "" }))
    }
    // The field is inside the screen's scrolling column, so an opened list is laid out BELOW the field and, for
    // «إلى» (which sits ~216px lower than «من»), entirely under the fold: the log showed options=66, shown=8 and
    // the screen showed nothing at all. Asking the scroll container to bring the picker into view when it opens
    // is the smallest fix that leaves the board's shape alone.
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(expanded) { if (expanded) runCatching { bringIntoView.bringIntoView() } }
    Column(Modifier.bringIntoViewRequester(bringIntoView)) {
        // One row shape with the label inside it, as the metro and LRT pickers draw it (main, 19 Dec): the label
        // above the field made the SuperJet card a second shape for the same choice.
        // The map action used to sit INSIDE this field's own clickable area — a button inside a button, so a tap
        // meant to open the map could open the station list instead (Muse, 2026-12-19: «زر خريطة … داخل زر»).
        // It is a sibling 48dp target beside the field now: same line, no extra row, no nesting.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
                .background(p.actionSoft)
                .clickable { expanded = !expanded }.padding(horizontal = RafeeqSpacing.sm),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText, maxLines = 1)
                Spacer(Modifier.size(8.dp))
                Text(
                    place?.let { pl ->
                        busPlaceLabel(pl.displayName, pl.nameEn, Strings.lang)
                    } ?: TransitServicesChrome.tr("اختار محطة"),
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
                // Selection chevron: the field opens a picker, and now it
                // says so (screenshot review 2026-12-17).
                Icon(
                    painterResource(if (expanded) R.drawable.rf_chevron_up else R.drawable.rf_chevron_down),
                    contentDescription = null, tint = p.brandText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (onDirections != null) {
            // Same line as the field (the 16 Dec review kept it off its own row), but its own 48dp target with
            // its own edge, so it reads and behaves as a button beside the field, never as part of it.
            Box(
                Modifier.padding(start = RafeeqSpacing.xs).heightIn(min = 48.dp).widthIn(min = 48.dp)
                    .clip(RoundedCornerShape(RafeeqRadius.control)).background(p.actionSoft)
                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { onDirections() }
                    .padding(horizontal = RafeeqSpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    TransitServicesChrome.tr("الخريطة"),
                    color = p.brandText, fontWeight = FontWeight.Bold,
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    maxLines = 1,
                )
            }
        }
        }
        if (expanded) {
            Column(Modifier.padding(top = RafeeqSpacing.xs)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(TransitServicesChrome.tr("اكتب اسم المحطة أو المدينة..."), fontSize = RafeeqType.body) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                // Every governorate the operator lists reach, then «كل المحافظات» to clear the filter. It wraps
                // instead of scrolling sideways: a strip that runs off the frame cuts a governorate in half at
                // 320dp (main, 19 Dec — the allowance it carried for one build is gone with it).
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                ) {
                    RfChip(TransitServicesChrome.tr("كل المحافظات"), selected = governorate == null) { governorate = null }
                    governorateIndex.governorates.forEach { group ->
                        RfChip(group.governorate, selected = governorate == group.governorate) { governorate = group.governorate }
                    }
                }
                // Every matching place is drawn, grouped by governorate, and the page scrolls (Ahmed, 25 Dec, on
                // build 488): the list used to sit in a 224dp window with its own scroll, so a company with 66
                // places showed the first few and the rest sat behind a scroll nobody could see.
                // The card ends under the field when the list has nothing to draw yet, leaving the scaffold's
                // background as a bare strip between the field and the keyboard (Ahmed's frame at 3.8s, 25 Dec:
                // ~110px of nothing). The results area keeps a floor of its own height, so the card reaches
                // toward the keyboard whether or not there are rows in it.
                Column(Modifier.fillMaxWidth().heightIn(min = 220.dp)) {
                groupedShown.forEach { (governorateName, groupPlaces) ->
                    // One header per governorate, so a long list reads as places grouped the way the picker asks
                    // for them; places no source links to a governorate keep their own honest header.
                    BusMuted(
                        governorateName ?: TransitServicesChrome.tr("أماكن مش مربوطة بمحافظة — بتظهر هنا عشان تلاقيها، مش مخفية."),
                        modifier = Modifier.padding(top = RafeeqSpacing.sm, bottom = RafeeqSpacing.xs),
                    )
                    groupPlaces.forEach { candidate ->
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
                            // Arabic mode never appends the operator's
                            // English name («الإسكندرية (Alexandria EG)»
                            // read as a second place); English mode shows
                            // it without the country-code suffix.
                            busPlaceLabel(candidate.displayName, candidate.nameEn, Strings.lang),
                            fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        BusMuted(
                            (candidate.regionName?.let { TransitServicesChrome.tr("محطة في {city} · ", mapOf("city" to (it))) } ?: "") +
                                candidate.operatorIds()
                                    .joinToString(" · ") { vm.operatorNameAr(it) },
                        )
                    }
                    }
                }
                }
                if (matches.isEmpty()) {
                    eg.rafeeq.app.ui.kit.EmptyState(
                        TransitServicesChrome.tr("مفيش محطة بالاسم ده في قوائم الشركات."),
                        TransitServicesChrome.tr("جرّب اسم مدينة أو جزء من الاسم."), art = eg.rafeeq.app.ui.kit.EmptyArt.ROUTE
                    )
                } else {
                    Unit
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
    availableOnly: Boolean,
) {
    val uri = LocalUriHandler.current
    // Fusion gap between the company title and its trip tickets.
    Column(verticalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
        Text(
            TransitServicesChrome.tr(group.nameAr),
            fontWeight = FontWeight.Bold,
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
        )
        when {
            group.noMatch -> RfCard {
                BusMuted(
                    TransitServicesChrome.tr("{company} مفيهاش محطة بالاسم ده في قائمتها، فما اتسألتش عن الخط ده — ", mapOf("company" to (group.nameAr))) +
                        TransitServicesChrome.tr("ده مش معناه إنها مش بتخدمه من محطة تانية."),
                )
            }
            else -> when (val state = group.state) {
                null, BusBoardState.Idle, BusBoardState.Loading -> Unit
                is BusBoardState.Live -> {
                    // A route can carry 25 trips (Ahmed's 2026-12-20 data). Three rules, and no new shape for the
                    // two-trip route: the board says how many there are, the departure order is the list's order
                    // (sortBusTrips upstream), and one row of hour chips reaches any of them without scrolling
                    // past every card. A short route draws no chips at all.
                    var filterNow by remember(state.readAt) { mutableStateOf(Instant.now()) }
                    LaunchedEffect(state.readAt) {
                        val wait = java.time.Duration.between(Instant.now(), state.readAt.plusSeconds(120)).toMillis()
                        if (wait > 0) kotlinx.coroutines.delay(wait)
                        filterNow = Instant.now()
                    }
                    val available = if (availableOnly) state.trips.filter { busTripConfirmedAvailable(it, state.readAt, filterNow) } else state.trips
                    val byTime = filterBusTripsByDepartAfter(available, afterMinutes)
                    if (state.partial) BusAmber(TransitServicesChrome.tr("مش كل المحطات اتسألت — يمكن فيه رحلات ناقصة."))
                    val hours = busDepartureHours(byTime)
                    var requestedHour by rememberSaveable(group.operatorId) { mutableStateOf<Int?>(null) }
                    val hour = BusDepartureIndex.visibleHour(requestedHour, hours)
                    LaunchedEffect(requestedHour, hour) {
                        if (requestedHour != hour) requestedHour = hour
                    }
                    val shown = hour?.let { h -> byTime.filter { busDepartMinutesOfDay(it.departAt)?.div(60) == h } } ?: byTime
                    when {
                        state.trips.isEmpty() -> RfCard {
                            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                // The kit's empty state carries the sentence; the company link stays the action
                                // under it, because that is the only way forward from an empty board.
                                eg.rafeeq.app.ui.kit.EmptyState(
                                    TransitServicesChrome.tr("الشركة مش ناشرة رحلة على الخط ده."), art = eg.rafeeq.app.ui.kit.EmptyArt.ROUTE
                                )
                                RfButtonSecondary(
                                    text = TransitServicesChrome.tr("احجز أونلاين ↗"),
                                    onClick = { runCatching { uri.openUri(state.bookUrl) } },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        shown.isEmpty() -> RfCard {
                            // Two different empties (21 Dec): with no filter the old line still said "no
                            // departure after 00:00 — try an earlier time or clear the filter", which named
                            // a filter that was not set.
                            BusMuted(
                                if (availableOnly) {
                                    TransitServicesChrome.tr("نتيجة فاضية متحققة لليوم ده؛ بعض المصادر مش متاحة.")
                                } else if (afterMinutes != null) {
                                    TransitServicesChrome.tr("مفيش رحلات بتقوم بعد {time} عند {company} في اليوم ده — ", mapOf("time" to (formatMinutesOfDay(afterMinutes)), "company" to (group.nameAr))) +
                                        TransitServicesChrome.tr("جرّب وقت بدري أو شيل الفلتر.")
                                } else {
                                    TransitServicesChrome.tr("مفيش رحلات بتقوم عند {company} في اليوم ده حسب آخر قراءة — ده مش معناه إن الخط موقوف.", mapOf("company" to (group.nameAr)))
                                },
                            )
                        }
                        else -> {
                            BusMuted(TransitServicesChrome.tr("الرحلات دي مقروءة دلوقتي من موقع الشركة — المقاعد ممكن تتغير."))
                            BusMuted(TransitServicesChrome.tr("{n} {trips} في المسار ده", mapOf("n" to ltr("${byTime.size}"), "trips" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.trips(byTime.size)))))
                            if (hours.size > 1) {
                                FlowRow(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                                ) {
                                    TChip(TransitServicesChrome.tr("كل الساعات"), hour == null) { requestedHour = null }
                                    hours.forEach { h ->
                                        TChip(BusDepartureIndex.hourLabel(h.hour), hour == h.hour) {
                                            requestedHour = if (hour == h.hour) null else h.hour
                                        }
                                    }
                                }
                            }
                            val timeless = busTimelessCount(byTime)
                            if (timeless > 0 && hour == null) {
                                BusMuted(TransitServicesChrome.tr("و{count} {trips} من غير وقت قيام في القراءة دي.", mapOf("count" to ltr("$timeless"), "trips" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.trips(timeless)))))
                            }
                            // How many trips the model actually holds for this company: the board showed one
                            // card while GoBus's answer for one station pair alone carried four.
                            // The trips are part of the screen's own scroll (design decision, Muse 2026-12-16):
                            // the screen scrolls as one page, so no inner scroller here. With 11 GoBus trips the
                            // 23:00 card is simply further down the same scroll.
                            shown.forEach { trip -> LiveBusTripCard(trip, state.bookUrl, group.nameAr, vm, state.readAt) }
                        }
                    }
                }
                is BusBoardState.Snapshot -> {
                    RfCard {
                        BusAmber(
                            TransitServicesChrome.tr("الموقع ما ردّش، فدي أسعار محفوظة مش رحلات حية: أسعار يوم ") +
                                DateFormat.dmy(state.travelDate) +
                                TransitServicesChrome.tr(". التوافر يتأكد وقت الحجز، والمواعيد مش مذكورة في العينة."),
                        )
                    }
                    if (!availableOnly) filterBusTripsByDepartAfter(state.trips, afterMinutes).forEach { trip ->
                        LiveBusTripCard(trip, state.bookUrl, group.nameAr, vm)
                    }
                }
                is BusBoardState.Handoff -> HandoffBusCard(state.descriptor, state.reasonAr)
                is BusBoardState.Unavailable -> RfCard {
                    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        BusMuted(state.reasonAr)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                            RfButtonSecondary(text = TransitServicesChrome.tr("جرّب تاني"), onClick = { vm.loadBoard() })
                            if (state.bookUrl.isNotEmpty()) {
                                RfButtonSecondary(
                                    text = TransitServicesChrome.tr("احجز أونلاين ↗"),
                                    onClick = { runCatching { uri.openUri(state.bookUrl) } },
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
                fontWeight = FontWeight.Bold,
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            )
            BusMuted(reasonAr)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                val booking = descriptor.bookingUrl ?: descriptor.siteUrl
                if (!booking.isNullOrEmpty()) {
                    RfButton(text = TransitServicesChrome.tr("افتح موقع الحجز ↗"), onClick = { runCatching { uri.openUri(booking) } })
                }
                descriptor.dialNumber?.let { number ->
                    RfButtonSecondary(
                        text = TransitServicesChrome.tr("اتصل بـ {number}", mapOf("number" to (number))),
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

/**
 * One trip: times biggest, brass route inside the card, company badge, truth-ruled seats.
 *
 * Fusion panel surface (radius 18, 16dp sides), not the literal
 * FusionTripCard ticket: this card carries station addresses, class,
 * duration, the next-day mark, snapshot price notes, booking/directions
 * actions and the GoBus seat map, all of which the ticket would drop —
 * and its 28sp times are the board's scanning anchor. Seats stay
 * source-only (SeatsChip hides when the answer carried no count), a
 * missing fare still prints «السعر غير مذكور», and no trip gets a
 * best-trip label or an example price.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveBusTripCard(trip: BusTrip, bookUrl: String, companyNameAr: String, vm: BusViewModel, readAt: Instant? = null) {
    val p = LocalRafeeq.current
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val seatMaps by vm.seatMaps.collectAsState()
    val seatBusy by vm.seatMapBusy.collectAsState()
    var seatsOpen by rememberSaveable(trip.id) { mutableStateOf(false) }
    /** A seat that changed between opening the map and confirming it; null when nothing is wrong. */
    var seatNotice by remember(trip.id) { mutableStateOf<String?>(null) }
    val isSnapshot = trip.originKind == BusTripOrigin.SNAPSHOT
    var now by remember(readAt) { mutableStateOf(Instant.now()) }
    LaunchedEffect(readAt) {
        val expiry = readAt?.plusSeconds(120) ?: return@LaunchedEffect
        val wait = java.time.Duration.between(Instant.now(), expiry).toMillis()
        if (wait > 0) kotlinx.coroutines.delay(wait)
        now = Instant.now()
    }
    val fresh = readAt != null && !readAt.isAfter(now) && now.isBefore(readAt.plusSeconds(120))
    eg.rafeeq.app.ui.kit.RfCard {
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
                            fontSize = RafeeqType.display, fontWeight = FontWeight.Bold,
                        )
                        Text(routeArrow(), fontSize = RafeeqType.heading, color = p.mutedText)
                        // A bare «؟» where a clock should be is not a missing value, it is a puzzle (Ahmed's
                        // video, 25 Dec: «10:15 ؟»). An unpublished arrival says so in words.
                        val arrival = trip.arriveHhMm()
                        if (arrival != null) {
                            Text(arrival, fontSize = RafeeqType.display, fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                TransitServicesChrome.tr("وقت الوصول مش منشور"),
                                fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                fontWeight = FontWeight.Bold, color = p.mutedText,
                            )
                        }
                        if (trip.arrivesNextDay()) BusMuted(TransitServicesChrome.tr("(اليوم التالي)"))
                    }
                } else {
                    Text(
                        TransitServicesChrome.tr("الموعد غير مذكور في العينة"),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(p.statusBadgeFill)
                        .border(1.dp, p.statusBadgeBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
                ) {
                    Text(
                        TransitServicesChrome.tr(companyNameAr),
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.statusBadgeText,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                "${trip.fromName} ${routeArrow()} ${trip.toName}",
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            )
            trip.fromAddress?.let { BusMuted(TransitServicesChrome.tr("محطة القيام: {station}", mapOf("station" to (it)))) }
            trip.toAddress?.let { BusMuted(TransitServicesChrome.tr("محطة النزول: {station}", mapOf("station" to (it)))) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
            ) {
                BusClassNames.display(trip.operator, trip.className)?.let { BusPill(BusDepartureIndex.isolateLatinLabel(it)) }
                trip.durationMin?.let { BusMuted(TransitServicesChrome.tr("المدة: {minutes} {mins}", mapOf("minutes" to (it), "mins" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.minutes(it))))) }
            }
            // Price with the seat chip beside it (Muse, 2026-12-18):
            // count at 10+, «آخر مقاعد» under 10, «نفدت» in the rose at a
            // real 0, and no chip at all when the answer carried no count —
            // a booked-out verdict without a count still shows «نفدت».
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                when {
                    isSnapshot && trip.priceNoteAr != null -> BusAmber(trip.priceNoteAr)
                    trip.fareEgp != null && (fresh || isSnapshot) -> Text(
                        TransitServicesChrome.tr("السعر: {price} ج.م", mapOf("price" to (fmtEgp(trip.fareEgp)))),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
                    )
                    else -> BusMuted(TransitServicesChrome.tr("السعر غير مذكور"))
                }
                // One rule in both places (main, 22 Dec): once the map is read for this trip, the operator's count
                // shows only if the grid agrees with it - the card must not keep a number the sheet refused to print.
                val gridMap = (seatMaps[trip.id] as? BusSeatMapResult.Ok)?.map
                val operatorCount = when (val availability = trip.availability()) {
                    is BusAvailability.Available -> availability.seatsRemaining
                    BusAvailability.SoldOut -> 0
                    is BusAvailability.Uncertain -> null
                }
                val count = if (!fresh || gridMap != null &&
                    (!gridMap.isForTrip(trip) || !gridMap.isCurrent(System.currentTimeMillis()) ||
                        honestSeatCount(trip.seatsLeft, gridMap) == null)) null else operatorCount
                if (count != null) SeatsChip(count)
                else if (fresh && gridMap == null && trip.availability() is BusAvailability.Available && trip.bookable) {
                    BusPill(TransitServicesChrome.tr("متاح"))
                } else BusMuted(TransitServicesChrome.tr("المقاعد غير مؤكدة — اتأكد وقت الحجز"))
            }
            if (!fresh && !isSnapshot) BusMuted(TransitServicesChrome.tr("آخر قراءة قديمة أو وقتها غير معروف. السعر والمقاعد لازم يتأكدوا من الحجز الرسمي."))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                if (trip.bookable && !isSnapshot && fresh && trip.availability() is BusAvailability.Available) {
                    RfButton(text = TransitServicesChrome.tr("احجز أونلاين ↗"), onClick = { runCatching { uri.openUri(bookUrl) } })
                } else if (isSnapshot || trip.bookable || trip.availability() is BusAvailability.Uncertain) {
                    RfButtonSecondary(text = TransitServicesChrome.tr("راجع الحجز الرسمي ↗"), onClick = { runCatching { uri.openUri(bookUrl) } })
                }
                if (trip.operator == BusOperatorIds.GOBUS && trip.tripDataId != null) {
                    RfButtonSecondary(
                        text = if (seatsOpen) TransitServicesChrome.tr("اخفي خريطة المقاعد") else TransitServicesChrome.tr("خريطة المقاعد"),
                        onClick = {
                            seatsOpen = !seatsOpen
                            if (seatsOpen) vm.loadSeatMap(trip)
                        },
                    )
                }
                if (trip.fromName.isNotBlank() && trip.fromName != "؟") {
                    RfButtonSecondary(
                        text = TransitServicesChrome.tr("اتجاه محطة القيام"),
                        onClick = {
                            openPlaceDirections(context, trip.fromName, trip.fromLatitude, trip.fromLongitude)
                        },
                    )
                }
                if (trip.toName.isNotBlank() && trip.toName != "؟") {
                    RfButtonSecondary(
                        text = TransitServicesChrome.tr("اتجاه محطة النزول"),
                        onClick = {
                            openPlaceDirections(context, trip.toName, trip.toLatitude, trip.toLongitude)
                        },
                    )
                }
            }
            // The map is its own sheet now (main, 22 Dec): the card keeps the trip, the sheet keeps the coach.
            // Confirming reads the map again before the handoff, so the seat named on the way to GoBus is a seat
            // that was still free a moment ago; a seat taken in the meantime says so instead of opening a booking
            // for it.
            if (seatsOpen) {
                GoBusSeatSheet(
                    trip = trip,
                    companyNameAr = companyNameAr,
                    receivedMap = (seatMaps[trip.id] as? BusSeatMapResult.Ok)?.map,
                    fareFresh = fresh,
                    busy = seatBusy.contains(trip.id),
                    failed = seatMaps[trip.id] is BusSeatMapResult.Failed,
                    notice = seatNotice,
                    onRetry = {
                        seatNotice = null
                        vm.loadSeatMap(trip)
                    },
                    onConfirm = { seats ->
                        seatNotice = null
                        vm.reloadSeatMapThen(trip) { answer ->
                            val fresh = (answer as? BusSeatMapResult.Ok)?.map?.takeIf {
                                it.drawable && it.isForTrip(trip) && it.isCurrent(System.currentTimeMillis())
                            }
                            val gone = seats.firstOrNull { picked ->
                                fresh?.seats?.firstOrNull { it.no == picked.no }?.let { updated ->
                                    updated.selectable && updated.posX == picked.posX && updated.posY == picked.posY &&
                                        updated.priceEgp == picked.priceEgp
                                } != true
                            }
                            when {
                                fresh == null -> seatNotice = TransitServicesChrome.tr("مش قادر أتأكد من الكراسي دلوقتي — جرّب تاني.")
                                gone == null -> {
                                    seatsOpen = false
                                    runCatching { uri.openUri(bookUrl) }
                                }
                                else -> seatNotice = TransitServicesChrome.tr(
                                    "حالة أو مكان أو سعر الكرسي {n} اتغير — راجع الخريطة واختار من جديد.",
                                    mapOf("n" to gone.no),
                                )
                            }
                        }
                    },
                    onDismiss = {
                        seatsOpen = false
                        seatNotice = null
                    },
                )
            }
        }
    }
}

