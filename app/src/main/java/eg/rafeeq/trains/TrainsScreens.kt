package eg.rafeeq.trains

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.DepartAfterText
import eg.rafeeq.app.ui.ltr

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.kit.EmptyState
import eg.rafeeq.app.ui.kit.fadeHorizontalEdges
import eg.rafeeq.app.ui.kit.ErrorState
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfAction
import eg.rafeeq.app.ui.kit.RfActionFamily
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.ValueChip
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.actionSoftText
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.subtleText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.util.FailureText
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Trains screens (Compose).
 *
 * ARTIST'S EYE — the visual contract for these screens (Ahmed, 2026-12-09 19:40
 * EET: screen-by-screen review, zero mistakes, tidy and organised, world-class
 * standard — the app may be handed to someone or entered in a competition):
 * - ONE question per screen, answered in reading order: where → when → which
 *   train → what it costs → what to do (book / track). No screen carries two
 *   answers to the same question (one route + one day for the whole tab).
 * - Hierarchy is fixed: departure→arrival times are the biggest thing on a
 *   card (RafeeqType.display, extra-bold); the train number is a small badge;
 *   class rows are quiet caption rows; fares are bold but never bigger than
 *   the times. A rider scans times first — the layout admits it.
 * - One card = one train. No nested cards inside cards; dividers, not boxes,
 *   separate the class rows. Timetable-only trains (not on sale) are visually
 *   quieter — smaller times, muted note — under their own heading, so a
 *   "not on sale" train can never be mistaken for a bookable one. (The kit
 *   has no dashed border, so the old dashed outline is gone with the swap.)
 * - Touch targets ≥ 48dp on every button and chip (the React tree's `min-h-11`
 *   rule, ported). Chips wrap; nothing clips at 320dp wide.
 * - Arabic-first: station names in standard spelling (القاهرة، الإسكندرية),
 *   Latin digits for times (HH:mm) and train numbers, "ج.م" after fares.
 *   Times are Cairo wall-clock; a next-day arrival is labelled "(اليوم التالي)".
 * - States are the kit's StateViews (LoadingState / EmptyState / ErrorState),
 *   one card per state, title + body + one action. The old local StateCard /
 *   LoadingCard seam is gone — the kit is live here now (dec10 catch-up).
 * - SOURCES RULE (revised 2026-12-09 per Instinct, answer 4 — this also
 *   decides the open D1 in TRAINS_PLAN.md §8): no source NAME, URL or link
 *   anywhere on these screens — attribution lives in Profile >
 *   مصادر المعلومات ([TrainsSourcesProvider]). The ONE exception is the
 *   price-date line under a price card: the SOURCE date + OUR reading date,
 *   or "غير مذكور" when the source states no date. Dates are freshness
 *   labels, not citations — never a source name or URL. The only outbound
 *   action is the "الحجز الرسمي" button (how the user buys a ticket).
 * - Trains-finish batch (2026-12-11, Ahmed's transport review): the search
 *   card carries the preview's designed Nile/teal band with the brass dotted
 *   route; the dot travels INSIDE the band/card (internal motion only, the
 *   card itself never moves). Date calendar AND departure-time picker
 *   («القيام بعد») filter the board; the active time filter is always stated
 *   with one-tap clear. Every station offers Google Maps directions —
 *   verified coordinates as a pin, otherwise a station-name search query
 *   (never a claimed pin). Swap is a drawn glyph + label between the fields.
 *
 * What the screens deliberately do NOT do:
 * - No live map of the train and no vehicle location on a map, ever:
 *   Instinct confirmed 2026-12-09 there is no live GPS and no GTFS-Realtime
 *   on ENR's side either, so no map pretends to show one. Tracking shows the
 *   RIDER's own progress (phone GPS or schedule estimate, labelled as such)
 *   and the next station — nothing more. The rider's own-phone GPS trip
 *   tracking is untouched by this rule: it is the user's location, not a
 *   vehicle location.
 * - No seat map: ENR publishes seats-remaining per class, not a map. The card
 *   shows the seat counts ENR returned, and nothing else — the crowd badge that
 *   came from rider reports is no longer drawn (Muse, 21 Dec, answer 4: seats
 *   first, stations second, tracking and crowding gone).
 * - No fare without a band: if no fare band set is cached, the fare card says
 *   "الأجرة غير متاحة حاليًا" instead of showing a number.
 */


// One clock for the whole screen (Muse, 19 Dec): the ticket clock in TrainClock, used by the cards, the timetable
// rows and the read stamp alike. The screen used to print 24-hour times in the timetable section only.
private fun timeOf12(iso: String): String = TrainClock.of(iso, english = Strings.lang == "en")

private fun isNextDay(train: Train): Boolean {
    val dep = runCatching { OffsetDateTime.parse(train.departIso).toLocalDate() }.getOrNull()
    val arr = runCatching { OffsetDateTime.parse(train.arriveIso).toLocalDate() }.getOrNull()
    return dep != null && arr != null && arr > dep
}


/** Instant → dd/MM/yyyy in Cairo time, for price-date lines (Instinct answer 4). */

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/**
 * Google Maps directions to a station (Ahmed 2026-12-11). Verified
 * coordinates go as the destination pin; a station without verified
 * coordinates goes as a name search — Maps resolves it, we claim no pin.
 * Same handoff shape as MetroTab's station buttons.
 */
private fun hasVerifiedMapPin(station: EnrStation): Boolean {
    val lat = station.latitude ?: return false
    val lon = station.longitude ?: return false
    return station.hasVerifiedCoordinates && lat.isFinite() && lon.isFinite() &&
        lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)
}

private fun openStationDirections(context: Context, station: EnrStation) {
    val destination = if (hasVerifiedMapPin(station)) {
        "${station.latitude},${station.longitude}"
    } else {
        Uri.encode(TransitServicesChrome.tr("محطة قطار {station}", mapOf("station" to station.displayName())))
    }
    val url = if (hasVerifiedMapPin(station)) "https://www.google.com/maps/dir/?api=1&destination=$destination"
        else "https://www.google.com/maps/search/?api=1&query=$destination"
    openUrl(context, url)
}


/** Drawn swap glyph (two vertical arrows) — no text-as-icon, no new drawable. */
@Composable
private fun SwapGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        val head = 4.dp.toPx()
        // Up arrow on the right, down arrow on the left.
        drawLine(color, Offset(w * 0.68f, h * 0.82f), Offset(w * 0.68f, h * 0.18f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f - head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f + head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.18f), Offset(w * 0.32f, h * 0.82f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f - head, h * 0.86f - head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f + head, h * 0.86f - head), stroke, StrokeCap.Round)
    }
}

/** Entry point: the trains tab. */
/** The trains screen's own 52dp bar (design s1): the back chevron at the start, then the title. */
@Composable
private fun TrainsTopBar(title: String, onBack: (() -> Unit)?) {
    val p = LocalRafeeq.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The bar sits on the page axis and its back control is a real target (Muse, 24 Dec: 16 to the card edge, and
    // the leading edge follows a 48 target when one exists). It was a 12dp row with a 24dp chevron as the tap
    // target — under her 48 floor — so the title started at 44 with a back button and 12 without, two different
    // edges on the same screen. Now the target is 48 and the title follows it with no gap: 16, or 16 + 48.
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = RafeeqSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) Box(
            Modifier.size(48.dp).clip(CircleShape).clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (rtl) R.drawable.rf_chevron_right else R.drawable.rf_chevron_left),
                contentDescription = TransitServicesChrome.tr("رجوع"),
                tint = p.subtleText,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            title,
            fontSize = 18.sp,
            lineHeight = RafeeqType.lineHeight(18.sp),
            fontWeight = FontWeight.ExtraBold,
            color = p.onCard,
            maxLines = 1,
            letterSpacing = (-0.2).sp,
        )
    }
}

/** «احجز أونلاين»: the railway page for a normal train, the operator's own app for a sleeper. */
private fun bookTrain(context: Context, train: Train) {
    when (TrainsDesignLogic.bookTarget(train)) {
        BookTarget.RAILWAY -> openUrl(context, EnrEndpoints.bookingLink(train.from, train.to, train.date))
        BookTarget.SLEEPER_APP -> {
            val market = Intent(Intent.ACTION_VIEW, Uri.parse(TrainsDesignLogic.SLEEPER_MARKET))
            if (runCatching { context.startActivity(market) }.isFailure) openUrl(context, TrainsDesignLogic.SLEEPER_STORE)
        }
    }
}

/**
 * The trains tab, drawn to the locked design (Ahmed, 21 Dec 2026 — screens s1–s4).
 *
 * One route, one day, one list. The route card is the only place the two stations live and the two day chips are
 * the search itself: picking one reloads the board for that day. Everything the card shows about money, seats,
 * classes and the booking destination comes from the booking reply through [TrainsDesignLogic]; a train the reply
 * does not price keeps its card and says so instead of carrying a number.
 *
 * The screen owns its own 52dp bar (the design's own header): «القطارات» over the list, «قطار 80» over the stops,
 * and back from the stops returns to the list. Back from the list is the tab's back — the caller's, which returns
 * to the transport sections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainsScreen(
    viewModel: TrainsViewModel,
    onBack: (() -> Unit)? = null,
    initialNumber: String = "",
) {
    val sourceState by viewModel.uiState.collectAsState()
    val state = remember(sourceState) { sourceState.withCachedSchedule() }
    val from by viewModel.from.collectAsState()
    val to by viewModel.to.collectAsState()
    val date by viewModel.date.collectAsState()
    val selectedClassChoice by viewModel.selectedClass.collectAsState()
    val availableOnlyChoice by viewModel.availableOnly.collectAsState()
    val cachedSchedule = (state as? TrainsUiState.Live)?.cachedNote != null
    // Price/class/seat data in a cached booking reply is stale. Keep the user's chosen filters for a future
    // successful search, but do not use them to hide the only schedule we can show offline.
    val selectedClass = if (cachedSchedule) "" else selectedClassChoice
    val availableOnly = availableOnlyChoice
    val stopsMap by viewModel.stops.collectAsState()
    val stopsBusy by viewModel.stopsBusy.collectAsState()
    val context = LocalContext.current
    // Refresh only while the screen is resumed, once at the minute boundary; no background polling or network.
    // Both the day label and departures use this clock so a train that has left cannot reappear after midnight.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
    }
    var clockNow by remember { mutableStateOf(java.time.ZonedDateTime.now(CAIRO_ZONE)) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    clockNow = java.time.ZonedDateTime.now(CAIRO_ZONE)
                    resumed = true
                }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    androidx.compose.runtime.LaunchedEffect(resumed) {
        if (resumed) {
            while (true) {
                val now = java.time.ZonedDateTime.now(CAIRO_ZONE)
                clockNow = now
                val nextMinute = now.withSecond(0).withNano(0).plusMinutes(1)
                kotlinx.coroutines.delay(java.time.Duration.between(now, nextMinute).toMillis().coerceAtLeast(1L) + 10L)
            }
        }
    }
    val today = clockNow.toLocalDate()
    // The trains screen owns its scroll, and the R button reads that offset. Entering the screen with whatever
    // offset the previous one left behind made the rule believe this screen was already scrolled down, so the
    // button stayed hidden on arrival (main, 21 Dec 2026 — six shots with no R).
    androidx.compose.runtime.LaunchedEffect(Unit) { eg.rafeeq.app.ui.home.FabScroll.px.value = 0 }

    // Departure-time filter (minutes-of-day, Cairo); -1 = any time.
    var after by rememberSaveable { mutableStateOf(-1) }
    var dayPartKey by rememberSaveable { mutableStateOf("") }
    var sortName by rememberSaveable { mutableStateOf(TrainSort.NEAREST.name) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    // Which side the station sheet is choosing, "" when it is closed.
    var pickSide by rememberSaveable { mutableStateOf("") }
    // The train whose stops screen is open (its "$number|$departIso" key), "" for the list.
    var stationsKey by rememberSaveable { mutableStateOf("") }
    var mapTrain by remember { mutableStateOf<Train?>(null) }
    mapTrain?.let { selected -> EnrTrainSeatMapSheet(selected) { mapTrain = null } }
    // The search card is the entry point until a board exists; after that the route card is the route.
    var showSearch by rememberSaveable { mutableStateOf(true) }
    // Any day at all: the three chips are the quick path, this sheet is the rest of the calendar.
    var datePickerOpen by rememberSaveable { mutableStateOf(false) }
    var recent by remember { mutableStateOf(RecentTrainSearches.read(context)) }

    val afterMinutes = after.takeIf { it >= 0 }
    val dayPart = DAY_PARTS.firstOrNull { it.key == dayPartKey }
    var lookup by rememberSaveable(initialNumber) { mutableStateOf(initialNumber) }
    val rawBoard = (state as? TrainsUiState.Live)?.board
    val liveBoard = remember(rawBoard, lookup) {
        val term = eg.rafeeq.app.search.SearchIndex.norm(lookup)
        if (term.isBlank() || rawBoard == null) rawBoard else {
            fun accepts(t: Train) = eg.rafeeq.app.product.QuickFind.matchesTrain(
                term, t.number.toString(), t.from.displayName(), t.to.displayName(), t.from.en, t.to.en
            )
            rawBoard.copy(onSale = rawBoard.onSale.filter(::accepts),
                timetableOnly = rawBoard.timetableOnly.filter(::accepts))
        }
    }
    // What the board can actually be sorted by: the sort row offers only these, and a sort that stops being
    // supported falls back to the one that always is (Muse, 21 Dec).
    val liveBoardHasFares = liveBoard?.let { b -> (b.onSale + b.timetableOnly).any { tr -> tr.classes.any { it.fareEgp != null } } } == true
    val liveBoardHasDurations = liveBoard?.let { b -> (b.onSale + b.timetableOnly).any { it.durationMin > 0 } } == true
    val availabilityKnown = !cachedSchedule && liveBoard?.let { bookingSeatsFresh(it.readAt, maxOf(clockNow.toInstant(), Instant.now())) } == true
    // A train that has already left cannot be boarded: for today's board it is marked, and the counter counts
    // only the ones a person can still take (Muse, 21 Dec).
    fun hasDeparted(train: Train): Boolean = trainHasDeparted(train, clockNow.toInstant())
    // What a filter would leave on screen, so the sheet's own button can say how many trips it is offering —
    // the same number the counter prints, from the same rule.
    val boardShownCount = liveBoard?.let { b ->
        filterByDayPart(filterByDepartAfter(b.onSale, afterMinutes), dayPart)
            .filter { matchesBoardAvailability(it, selectedClass, availableOnly, availabilityKnown) } +
            filterByDayPart(filterByDepartAfter(b.timetableOnly, afterMinutes), dayPart)
                .filter { showTimetableRows(selectedClass, availableOnly) }
    }.orEmpty().count { !hasDeparted(it) }
    val wantedSort = runCatching { TrainSort.valueOf(sortName) }.getOrDefault(TrainSort.NEAREST)
    val sortMode = when {
        wantedSort == TrainSort.CHEAPEST && !liveBoardHasFares -> TrainSort.NEAREST
        wantedSort == TrainSort.FASTEST && !liveBoardHasDurations -> TrainSort.NEAREST
        else -> wantedSort
    }
    val filterCount = TrainsDesignLogic.activeFilters(dayPart, afterMinutes, availableOnly)
    val dayLabel = when (TrainsDesignLogic.dayOffset(date, today)) {
        0 -> TransitServicesChrome.tr("النهاردة")
        1 -> TransitServicesChrome.tr("بكرة")
        2 -> TransitServicesChrome.tr("بعد بكرة")
        else -> eg.rafeeq.app.transit.DateFormat.travelDay(date, today)
    }

    if (filterOpen) {
        DesignFilterSheet(
            dayLabel = TransitServicesChrome.tr("رحلات {day} · {date}", mapOf(
                "day" to dayLabel,
                "date" to eg.rafeeq.app.transit.DateFormat.travelDayShort(date),
            )),
            dayPart = dayPart,
            afterMinutes = afterMinutes,
            availableOnly = availableOnly,
            sort = sortMode,
            canSortByPrice = liveBoardHasFares,
            canSortBySpeed = liveBoardHasDurations,
            canFilterAvailability = true,
            resultCount = boardShownCount,
            onDayPart = { dayPartKey = it?.key ?: "" },
            onAfter = { after = it ?: -1 },
            onAvailable = { viewModel.setAvailableOnly(it) },
            onSort = { sortName = it.name },
            onClearAll = {
                viewModel.setAvailableOnly(false)
                dayPartKey = ""
                after = -1
                sortName = TrainSort.NEAREST.name
            },
            onDismiss = { filterOpen = false },
        )
    }
    if (datePickerOpen) {
        val pickerState = rememberDatePickerState(
            // The DatePicker calendar is UTC midnight (build review, 25 Dec): seeding it from Cairo start of day
            // - 22:00 UTC the evening before - opened the picker on the previous day, so a person who pressed
            // «اختار» without moving anything searched a day that had already gone. Same line as
            // transit/ui/BusScreens.kt and UnifiedTransportScreen.kt.
            initialSelectedDateMillis = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(CAIRO_ZONE).toLocalDate()
                    return !d.isBefore(today)
                }
            },
        )
        ModalBottomSheet(onDismissRequest = { datePickerOpen = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                Text(
                    TransitServicesChrome.tr("يوم السفر"),
                    fontWeight = FontWeight.Bold, fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                )
                eg.rafeeq.app.ui.kit.ArabicDatePicker(state = pickerState)
                RfAction(
                    text = TransitServicesChrome.tr("اختار"),
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            viewModel.setRoute(from, to, Instant.ofEpochMilli(ms).atZone(CAIRO_ZONE).toLocalDate())
                        }
                        datePickerOpen = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (pickSide.isNotEmpty()) {
        StationSheet(
            label = if (pickSide == "from") TransitServicesChrome.tr("محطة القيام") else TransitServicesChrome.tr("محطة النزول"),
            current = if (pickSide == "from") from else to,
            onPick = { picked ->
                val f = if (pickSide == "from") picked else from
                val t = if (pickSide == "to") picked else to
                // The board refuses a route whose two ends are the same station, so the sheet does not offer it.
                if (f != null && t != null && f.id != t.id) viewModel.setRoute(f, t, date)
                pickSide = ""
            },
            onDismiss = { pickSide = "" },
        )
    }

    val openTrain = liveBoard?.let { b ->
        (b.onSale + b.timetableOnly).firstOrNull { trainRequestKey(it) == stationsKey }
    }

    // ── The stops of one train (design s2) ────────────────────────────────────
    if (openTrain != null) {
        val key = trainRequestKey(openTrain)
        val stops = stopsMap[key]
        val countText = TrainsDesignLogic.stationsCountText(stops)
        Column(Modifier.fillMaxSize()) {
            TrainsTopBar(
                TransitServicesChrome.tr("قطار {number}", mapOf("number" to ltr(openTrain.number))),
                onBack = { stationsKey = "" },
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_BAND_DP.dp),
            ) {
                item {
                    TrainRouteCard(
                        fromName = openTrain.from.displayName(),
                        toName = openTrain.to.displayName(),
                        nextLine = TransitServicesChrome.tr("جدول {date}", mapOf(
                            "date" to eg.rafeeq.app.transit.DateFormat.travelDayShort(openTrain.date),
                        )) + (countText?.let { " · $it" } ?: ""),
                        calendarIcon = true,
                        onPickFrom = null,
                        onPickTo = null,
                    )
                }
                item { TrainPersonalTrackingPanel(openTrain, stops) }
                item { TrainCrowdPanel(openTrain) }
                item { StationsTimeline(stops = stops, loading = key in stopsBusy) }
                if (stops.isNullOrEmpty() && key !in stopsBusy) {
                    item {
                        eg.rafeeq.app.ui.kit.RfButtonSecondary(
                            TransitServicesChrome.tr("جرّب تاني"), onClick = { viewModel.loadStops(openTrain) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        )
                    }
                }
                item {
                    TrainListNote(
                        TransitServicesChrome.tr("المواعيد من جدول السكة الحديد الرسمي — اتأكد قبل السفر."),
                    )
                }
            }
        }
        return
    }

    // ── The search, until a board exists ──────────────────────────────────────
    if (showSearch) {
        Column(Modifier.fillMaxSize()) {
            TrainsTopBar(TransitServicesChrome.tr("القطارات"), onBack)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_BAND_DP.dp),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
            ) {
                item {
                    TrainsSearchCard(
                        from = from, to = to, date = date,
                        numberQuery = lookup,
                        onNumberQueryChange = { lookup = it.take(48) },
                        departAfter = afterMinutes,
                        onRouteChange = { f, t, d -> viewModel.setRoute(f, t, d) },
                        onSwap = { viewModel.swapStations() },
                        onDepartAfterChange = { after = it ?: -1 },
                        dayPart = dayPart,
                        onDayPartChange = { dayPartKey = it?.key ?: "" },
                        sort = sortMode,
                        onSortChange = { sortName = it.name },
                        onSearch = {
                            showSearch = false
                            RecentTrainSearches.record(context, from?.id, to?.id)
                            recent = RecentTrainSearches.read(context)
                        },
                    )
                }
                if (recent.isNotEmpty()) {
                    item {
                        RecentTripsSection(
                            trips = recent,
                            onPick = { f, t ->
                                viewModel.fillRoute(f, t, date)
                                showSearch = true
                            },
                        )
                    }
                }
            }
        }
        return
    }

    // ── The board (design s1) ─────────────────────────────────────────────────
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex * 2000 + listState.firstVisibleItemScrollOffset }
            .collect { eg.rafeeq.app.ui.home.FabScroll.px.value = it }
    }
    val board = liveBoard
    val shown = board?.let {
        sortTrains(
            filterByDayPart(filterByDepartAfter(it.onSale, afterMinutes), dayPart).filter { train ->
                matchesBoardAvailability(train, selectedClass, availableOnly, availabilityKnown)
            },
            sortMode, selectedClass,
        )
    }.orEmpty()
    val timetableShown = board?.let {
        sortTrains(
            filterByDayPart(filterByDepartAfter(it.timetableOnly, afterMinutes), dayPart)
                .filter { showTimetableRows(selectedClass, availableOnly) },
            sortMode,
        )
    }.orEmpty()
    // The line under the route says when the first train on THIS screen leaves — the timetable rows included, or
    // it says there is none only when the list really is empty (main, 21 Dec 2026: shot 70 said «مفيش قيام» over
    // eighteen timetable-only trains, because it read the on-sale list alone).
    // One truth on the screen: the header, the counter and the cards all read the same list — the trips a person
    // can still take. A departed train never becomes the "nearest departure", and when nothing is left the header
    // says that instead of pointing at a time that has gone (Muse, 21 Dec 2026).
    val upcoming = (shown + timetableShown).filter { !hasDeparted(it) }
    val nextDeparture = upcoming.minByOrNull { departMinutesOfDay(it.departIso) ?: Int.MAX_VALUE }
    // The cards read the same rule as the header (main, 23 Dec): a train that has already left is not on the screen
    // at all. The header said «أقرب قيام 2:00 م» over a first card at 8:35 ص - one list filtered, one not, so the
    // person read a time above and its opposite below.
    val shownUpcoming = shown.filter { !hasDeparted(it) }
    val timetableUpcoming = timetableShown.filter { !hasDeparted(it) }
    val availabilityFilterEmpty = if (availableOnly && board != null) availabilityFilterResult(
        filterByDayPart(filterByDepartAfter(board.onSale + board.timetableOnly, afterMinutes), dayPart)
            .filter { !hasDeparted(it) }, selectedClass, availabilityKnown,
    ) else AvailabilityFilterEmpty.NO_MATCHING_TRIPS

    Column(Modifier.fillMaxSize()) {
        TrainsTopBar(TransitServicesChrome.tr("القطارات"), onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_BAND_DP.dp),
        ) {
            item {
                TrainRouteCard(
                    fromName = (from ?: board?.from)?.displayName() ?: "",
                    toName = (to ?: board?.to)?.displayName() ?: "",
                    nextLine = when (val routeState = state) {
                        TrainsUiState.Idle, TrainsUiState.Loading -> TransitServicesChrome.tr("جارٍ التحميل…")
                        is TrainsUiState.Failed -> TransitServicesChrome.tr("مش عارف دلوقتي")
                        is TrainsUiState.Empty -> TransitServicesChrome.tr("مفيش قطارات معروضة للبيع")
                        is TrainsUiState.Live -> nextDeparture?.let {
                            // Count and absolute day ride on this line (trainCountText) instead of a
                            // separate block before the first train (lane B, 22 Dec: five blocks stood
                            // between the top bar and the first card).
                            TransitServicesChrome.tr("أقرب قيام") + ": " + designTime(it.departIso) +
                                " · " + trainCountText(
                                    (shown + timetableShown).count { t -> !hasDeparted(t) },
                                    routeState.board.date,
                                )
                        } ?: when {
                            shown.isEmpty() && timetableShown.isEmpty() && (routeState.board.onSale.isNotEmpty() || routeState.board.timetableOnly.isNotEmpty()) ->
                                TransitServicesChrome.tr("مفيش قطار بالاختيارات دي")
                            shown.isEmpty() && timetableShown.isEmpty() ->
                                TransitServicesChrome.tr("مفيش قطارات على المسار ده في اليوم ده")
                            else -> TransitServicesChrome.tr("مفيش قيام باقي في اليوم ده")
                        }
                    },
                    calendarIcon = false,
                    onPickFrom = { pickSide = "from" },
                    onPickTo = { pickSide = "to" },
                    onPickDate = { datePickerOpen = true },
                )
            }
            if (lookup.isNotBlank()) item {
                RfAction(text = TransitServicesChrome.tr("امسح البحث") + " · " + lookup,
                    onClick = { lookup = "" }, family = RfActionFamily.Secondary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            item {
                TrainDayChips(
                    date = date,
                    today = today,
                    filterCount = filterCount,
                    onPickDay = { day -> viewModel.setRoute(from, to, day) },
                    onFilter = { filterOpen = true },
                )
            }
            when (val s = state) {
                TrainsUiState.Idle, TrainsUiState.Loading -> item {
                    LoadingState(label = TransitServicesChrome.tr("جارٍ التحميل…"))
                }
                is TrainsUiState.Live -> {
                    // A stale-data note stays before the trains it describes, as a plain line — a card
                    // box around one sentence was one more block to scroll past (lane B, 22 Dec).
                    if (s.cachedNote != null) item {
                        ErrorState(
                            message = TransitServicesChrome.tr("مش عارف دلوقتي"),
                            description = TransitServicesChrome.tr(s.cachedNote.orEmpty()),
                            onRetry = { viewModel.loadBoard() },
                            retryLabel = TransitServicesChrome.tr("جرّب تاني"),
                        )
                    }
                    // A single route-level refresh, never one request per displayed train.
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (availabilityKnown) {
                                val readTime = eg.rafeeq.trains.TrainClock.of(s.board.readAt.atZone(CAIRO_ZONE), english = Strings.lang == "en")
                                TrainListNote(TransitServicesChrome.tr("قراءة الساعة {time} · المقاعد ممكن تتغيّر بعدها، فاتأكد وقت الحجز.", mapOf("time" to ltr(readTime))))
                            } else {
                                TrainListNote(TransitServicesChrome.tr("المقاعد غير مؤكدة — اتأكد وقت الحجز"))
                            }
                            RfAction(
                                family = RfActionFamily.Secondary,
                                text = TransitServicesChrome.tr("اتأكد من المقاعد دلوقتي"),
                                onClick = { viewModel.loadBoard() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (upcoming.isEmpty() && availableOnly &&
                        availabilityFilterEmpty in setOf(AvailabilityFilterEmpty.UNCONFIRMED, AvailabilityFilterEmpty.EXPLICITLY_SOLD_OUT)) {
                        item {
                            EmptyState(
                                title = TransitServicesChrome.tr(if (availabilityFilterEmpty == AvailabilityFilterEmpty.EXPLICITLY_SOLD_OUT)
                                    "نفدت المقاعد" else "مفيش مقاعد متاحة مؤكدة"),
                                hint = TransitServicesChrome.tr(if (availabilityFilterEmpty == AvailabilityFilterEmpty.EXPLICITLY_SOLD_OUT)
                                    "الحجز الرسمي أكد نفاد المقاعد في القطارات المطابقة."
                                    else "فيه رحلات لكن التوافر مش مؤكد لكل الرحلات. ده مش معناه إن المقاعد نفدت."),
                                action = { RfAction(text = TransitServicesChrome.tr("إلغاء فلتر المتاح بس"),
                                    onClick = { viewModel.setAvailableOnly(false) }, modifier = Modifier.fillMaxWidth()) }, art = eg.rafeeq.app.ui.kit.EmptyArt.ROUTE
                            )
                        }
                    } else if (shown.isEmpty() && timetableShown.isEmpty() && (s.board.onSale.isNotEmpty() || s.board.timetableOnly.isNotEmpty())) {
                        item {
                            EmptyState(
                                title = TransitServicesChrome.tr("مفيش قطار بالاختيارات دي"),
                                hint = if (afterMinutes != null) {
                                    TransitServicesChrome.tr("مفيش قيام بعد {time} بالاختيارات دي — جرّب وقت بدري أو شيل الفلتر.", mapOf("time" to ltr(formatMinutesOfDay(afterMinutes))))
                                } else {
                                    TransitServicesChrome.tr("جرّب تشيل الفلتر أو تغيّر اليوم.")
                                }, art = eg.rafeeq.app.ui.kit.EmptyArt.ROUTE
                            )
                        }
                    }
                    // Every train on the day has left: say so in the body too, not only in the header line.
                    if (shownUpcoming.isEmpty() && timetableUpcoming.isEmpty() && (shown.isNotEmpty() || timetableShown.isNotEmpty()) &&
                        availabilityFilterEmpty !in setOf(AvailabilityFilterEmpty.UNCONFIRMED, AvailabilityFilterEmpty.EXPLICITLY_SOLD_OUT)) {
                        item {
                            EmptyState(
                                title = TransitServicesChrome.tr("مفيش قيام باقي في اليوم ده"),
                                hint = TransitServicesChrome.tr("القطارات اللي فاتت مش معروضة — اختار يوم تاني أو بكرة."), art = eg.rafeeq.app.ui.kit.EmptyArt.ROUTE
                            )
                        }
                    }
                    // One list, one order (Ahmed, 24 Dec): the header promised «أقرب قيام» and then a
                    // timetable-only train that leaves first sat below every on-sale card, so the line named a train
                    // the person could not find. Both kinds now render in the order the header reads, so the first
                    // card is the train that line names.
                    if (eg.rafeeq.app.BuildConfig.TRAIN_CROWD_PILOT && !eg.rafeeq.app.BuildConfig.PLAY_BUILD) {
                        item { ActiveTrainCrowdStrip() }
                    }
                    // Private phone tracking is independent of the crowd pilot, including Play.
                    // This is an entry for departed scheduled trains, never a claim the train is currently running.
                    val departedRides = (s.board.onSale + s.board.timetableOnly).filter {
                        CrowdRide.from(it)?.eligibleForDepartedEntry(clockNow.toInstant()) == true
                    }.distinctBy { trainRequestKey(it) }
                    if (departedRides.isNotEmpty()) {
                        item { TrainListNote(TransitServicesChrome.tr("قطارات فات موعد قيامها حسب الجدول — متابعة رحلتي")) }
                        items(departedRides,key = { "tracking|${trainRequestKey(it)}" }) { rideTrain ->
                            eg.rafeeq.app.ui.kit.RfButtonSecondary(
                                TransitServicesChrome.tr("متابعة رحلتي في قطار {number}", mapOf("number" to rideTrain.number)),
                                onClick = {
                                    viewModel.loadStops(rideTrain)
                                    stationsKey = trainRequestKey(rideTrain)
                                },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            )
                        }
                    }
                    val orderedUpcoming = sortTrains(shownUpcoming + timetableUpcoming, sortMode, selectedClass)
                    items(orderedUpcoming, key = { trainRequestKey(it) }) { train ->
                        val key = trainRequestKey(train)
                        // «61 محطة» is part of the card, so the stops are fetched as the card comes into view
                        // instead of waiting for a tap on «عرض المحطات» (main, 21 Dec 2026).
                        androidx.compose.runtime.LaunchedEffect(key) { viewModel.loadStops(train) }
                        DesignTrainCard(
                            train = train,
                            selectedClass = selectedClass,
                            stops = stopsMap[key],
                            departed = hasDeparted(train),
                            onStations = { viewModel.loadStops(train); stationsKey = key },
                            onBook = { bookTrain(context, train) },
                            availabilityKnown = availabilityKnown,
                            onSeatMap = if (train.onSale) ({ mapTrain = train }) else null,
                        )
                    }
                    // The timetable-only explanation sits under the trains, not above the first one: the
                    // cards themselves carry no price and no seat line - the fare row in DesignTrainCard is
                    // drawn only when there is a price or the availability is known (review, 25 Dec) - and
                    // the note is still on the screen the moment a person wonders why (lane B, 22 Dec).
                    if (!cachedSchedule && timetableUpcoming.isNotEmpty()) {
                        item {
                            TrainListNote(
                                TransitServicesChrome.tr(
                                    "القطارات اللي في الجدول بس ملهاش سعر ولا مقاعد في بيانات الحجز الرسمية — السعر والمقاعد على صفحة الحجز الرسمية.",
                                ),
                            )
                        }
                    }
                    if (s.board.skippedUnreconciled > 0) {
                        item {
                            TrainListNote(TransitServicesChrome.tr("{count} قطار يومها ما قدرناش نقرأ حالة مقاعده من الرد، فمش ظاهر هنا.", mapOf("count" to ltr(s.board.skippedUnreconciled.toString()))))
                        }
                    }
                    item {
                        TrainReturnCard(
                            fromName = s.board.from.displayName(),
                            toName = s.board.to.displayName(),
                            onGo = { viewModel.setRoute(s.board.to, s.board.from, s.board.date) },
                        )
                    }
                    if (!cachedSchedule) item { TrainListNote(TransitServicesChrome.tr("دي كل الرحلات المتاحة على المسار ده في الجدول")) }
                }
                is TrainsUiState.Empty -> item {
                    EmptyState(
                        title = TransitServicesChrome.tr("مفيش قطارات معروضة للبيع"),
                        hint = TransitServicesChrome.tr(s.messageAr),
                        action = {
                            RfAction(family = RfActionFamily.Secondary, text = TransitServicesChrome.tr("افتح الحجز الرسمي"),
                                onClick = { openUrl(context, s.bookingUrl) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }, art = eg.rafeeq.app.ui.kit.EmptyArt.ROUTE
                    )
                }
                is TrainsUiState.Failed -> {
                    item {
                        ErrorState(
                            message = TransitServicesChrome.tr("مش عارف دلوقتي"),
                            description = TransitServicesChrome.tr(s.messageAr),
                            onRetry = { viewModel.loadBoard() },
                            retryLabel = TransitServicesChrome.tr("جرّب تاني"),
                        )
                    }
                    item {
                        RfAction(family = RfActionFamily.Secondary, text = TransitServicesChrome.tr("افتح الحجز الرسمي"),
                            onClick = { openUrl(context, s.bookingUrl) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item { TrainListNote(TransitServicesChrome.tr("الأسعار والمواعيد قد تتغير — اتأكد قبل السفر.")) }
        }
    }
}

/** One route + one day + earliest departure. The only place from/to/date/time are set on this tab. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrainsSearchCard(
    from: EnrStation?, to: EnrStation?, date: LocalDate,
    departAfter: Int?,
    onRouteChange: (EnrStation?, EnrStation?, LocalDate) -> Unit,
    onSwap: () -> Unit,
    onDepartAfterChange: (Int?) -> Unit,
    numberQuery: String = "",
    onNumberQueryChange: (String) -> Unit = {},
    dayPart: DayPart? = null,
    onDayPartChange: (DayPart?) -> Unit = {},
    sort: TrainSort = TrainSort.NEAREST,
    onSortChange: (TrainSort) -> Unit = {},
    onSearch: () -> Unit = {},
) {
    val p = LocalRafeeq.current
    val context = LocalContext.current
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showSortSheet by rememberSaveable { mutableStateOf(false) }
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            // Solid Nile band, same as the other transit sections.
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(p.nile)
                    .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.md),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    // The band used to repeat the screen's own name, which the top bar had already said two lines
                    // above it (Ahmed, 24 Dec, D5-06). The band is the search, so it now carries the search's name -
                    // the same headline the transport hub's own band uses, already in the dictionary - and the
                    // subtitle underneath still says what it searches.
                    Text(
                        TransitServicesChrome.tr("من مكان لمكان"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = RafeeqType.title,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                    )
                    Text(
                        TransitServicesChrome.tr("اختار محطتين وميعاد القيام، وهنعرض قطارات اليوم."),
                        color = p.mint,
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                }
            }
            StationPickerRow(label = TransitServicesChrome.tr("محطة القيام"), station = from, onPick = { onRouteChange(it, to, date) })
            // Directions belong to the field above them and are named with
            // the station — floating text buttons read as stray lines. The
            // departure directions share one row with swap: as two stacked
            // rows they pushed the arrival field half-cut at the card's
            // visible edge in the sweep screenshot.
            // Intrinsic height + fillMaxHeight: the directions button wraps
            // to two lines and grows taller than a fixed 48dp swap button,
            // which then hung beside it (sweep 07-trains). Both now share
            // the row's height, whatever the wrapped label needs.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The same swap control every other transport screen has (main, 25 Dec): this one was a quiet text
                // button in the middle of the card, which does not read as a control at all. One component, one
                // glyph, one 48dp target - not a second implementation of the same idea.
                eg.rafeeq.app.transit.ui.TransitSwapButton(TransitServicesChrome.tr("بدّل المحطتين")) { onSwap() }
            }
            StationPickerRow(label = TransitServicesChrome.tr("محطة النزول"), station = to, onPick = { onRouteChange(from, it, date) })
            // Item 17 (Muse, 20 Dec): a thin search line right under the two fields. 48dp tall, actionSoft
            // wash, a 16dp search glyph, and a clear button once there is something to clear. It narrows the
            // board below to one train number or one station name; it is not a sheet, so it sits with the rest
            // of the search. Empty means every train, which is the state the tab opens in.
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(p.actionSoft)
                    .padding(horizontal = RafeeqSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.rf_search),
                    contentDescription = null,
                    tint = p.actionSoftText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.size(RafeeqSpacing.xs))
                BasicTextField(
                    value = numberQuery,
                    onValueChange = onNumberQueryChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrect = false),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = p.actionSoftText,
                        fontSize = RafeeqType.body,
                        fontWeight = FontWeight.Medium,
                        textDirection = androidx.compose.ui.text.style.TextDirection.Rtl,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(p.actionSoftText),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (numberQuery.isEmpty()) {
                            Text(
                                TransitServicesChrome.tr("رقم القطار أو اسم المحطة"),
                                color = p.mutedText,
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    },
                )
                if (numberQuery.isNotEmpty()) {
                    eg.rafeeq.app.ui.kit.RfAction(text = TransitServicesChrome.tr("امسح البحث"), onClick = { onNumberQueryChange("") }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, iconOnly = true, iconRes = R.drawable.rf_x)
                }
            }
            // The travel date is a real picker, not display-only text:
            // Material 3 DatePickerDialog, past dates rejected (the
            // repository refuses them too, but the picker must never offer
            // a date the board cannot answer for). Beside it the departure
            // time (Ahmed 2026-12-11): «القيام بعد» filters the board.
            // Full width, no side lane for the FAB (Ahmed, 2026-12-18):
            // bottom clearance at the end of the scroll is the only
            // clearance; the date/time row keeps the card's full width.
            // After 19:00 the tab opens on tomorrow, and says so instead of showing an empty list on a closed day.
            run {
                val cairoNow = java.time.ZonedDateTime.now(CAIRO_ZONE)
                if (cairoNow.hour >= 19 && date == cairoNow.toLocalDate().plusDays(1)) {
                    // A notice, not a caption (main, 25 Dec, from the ten-shot review): it sat in the same grey as
                    // the labels around it, and the one thing it has to say is «the day you are looking at is
                    // closed». The palette already owns the pair for this — warningSurface under warningInk —
                    // so the row is a wash with ink at full strength, no icon, no box taller than its sentence.
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(RafeeqRadius.control))
                            .background(p.warningSurface)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            TransitServicesChrome.tr("بيع نفس اليوم قفل — دي رحلات بكرة"),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            color = p.warningInk,
                        )
                    }
                }
            }
            // Item 4 (Muse, 20 Dec): three equal value chips - the travel day, the departure, the order - and
            // each one opens its own sheet. The two date chips that used to sit beside the picker are now the
            // date sheet's shortcuts, so the card carries one row of values instead of a row of chips plus two
            // text buttons.
            // Review, 20 Dec (item 3): the three chips measured 48dp / 54dp / 54dp, because a label that wraps to
            // two lines made its chip taller than the one beside it. IntrinsicSize.Min on the row and
            // fillMaxHeight on each chip gives all three the tallest chip's height, so the row is level whatever
            // its labels wrap to — the same rule the LRT chips follow.
            Row(
                Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ValueChip(
                    text = eg.rafeeq.app.transit.DateFormat.travelDay(date, LocalDate.now(CAIRO_ZONE)),
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                ValueChip(
                    text = dayPart?.let { TransitServicesChrome.tr(it.labelAr) }
                        ?: DepartAfterText.label(departAfter) { ltr(formatMinutesOfDay(it)) },
                    onClick = { showTimePicker = true },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    muted = dayPart == null && departAfter == null,
                )
                ValueChip(
                    text = when (sort) {
                        TrainSort.NEAREST -> TransitServicesChrome.tr("الأقرب مغادرة")
                        TrainSort.FASTEST -> TransitServicesChrome.tr("الأسرع")
                        TrainSort.CHEAPEST -> TransitServicesChrome.tr("الأرخص")
                    },
                    onClick = { showSortSheet = true },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            // Item 5 (Muse, 20 Dec): full card width, 50dp tall, 10dp above it, inside the card.
            RfAction(
                text = TransitServicesChrome.tr("اعرض القطارات"),
                onClick = { onRouteChange(from, to, date); onSearch() },
                enabled = from != null && to != null && from.id != to?.id,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp),
            )
        }
    }
    // ── the date sheet (item 4 + item 15) ────────────────────────────────────────────────────────────────
    if (showDatePicker) {
        val today = LocalDate.now(CAIRO_ZONE)
        val pickerState = rememberDatePickerState(
            // The DatePicker calendar is UTC midnight (build review, 25 Dec): seeding it from Cairo start of day
            // - 22:00 UTC the evening before - opened the picker on the previous day, so a person who pressed
            // «اختار» without moving anything searched a day that had already gone. Same line as
            // transit/ui/BusScreens.kt and UnifiedTransportScreen.kt.
            initialSelectedDateMillis = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(CAIRO_ZONE).toLocalDate()
                    return !d.isBefore(today)
                }
            },
        )
        ModalBottomSheet(onDismissRequest = { showDatePicker = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                Text(
                    TransitServicesChrome.tr("يوم السفر"),
                    fontWeight = FontWeight.Bold, fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                )
                // Shortcuts first, then the day part, then the calendar for any other day (item 4).
                FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    RfChip(
                        TransitServicesChrome.tr("النهارده {d}", mapOf("d" to eg.rafeeq.app.transit.DateFormat.travelDayShort(today))),
                        selected = date == today,
                        onClick = { onRouteChange(from, to, today); showDatePicker = false },
                    )
                    RfChip(
                        TransitServicesChrome.tr("بكرة {d}", mapOf("d" to eg.rafeeq.app.transit.DateFormat.travelDayShort(today.plusDays(1)))),
                        selected = date == today.plusDays(1),
                        onClick = { onRouteChange(from, to, today.plusDays(1)); showDatePicker = false },
                    )
                    // «الأسبوع» = the same weekday next week (Muse, 20 Dec), not a range and not a scroll.
                    RfChip(
                        TransitServicesChrome.tr("الأسبوع {d}", mapOf("d" to eg.rafeeq.app.transit.DateFormat.travelDayShort(today.plusDays(7)))),
                        selected = date == today.plusDays(7),
                        onClick = { onRouteChange(from, to, today.plusDays(7)); showDatePicker = false },
                    )
                }
                // Item 15: the part of the day lives here, under the date shortcuts, and the chosen part shows on
                // the departure chip. Muse fixed the edges (4-7 / 7-12 / 12-17 / 17-24).
                Text(
                    TransitServicesChrome.tr("وقت اليوم"),
                    fontSize = RafeeqType.caption, color = LocalRafeeq.current.mutedText,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    RfChip(
                        TransitServicesChrome.tr("أي وقت"),
                        selected = dayPart == null,
                        onClick = { onDayPartChange(null) },
                    )
                    DAY_PARTS.forEach { part ->
                        RfChip(
                            TransitServicesChrome.tr(part.labelAr),
                            selected = dayPart?.key == part.key,
                            onClick = { onDayPartChange(part) },
                        )
                    }
                }
                eg.rafeeq.app.ui.kit.ArabicDatePicker(state = pickerState)
                RfAction(
                    text = TransitServicesChrome.tr("اختار"),
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            onRouteChange(from, to, Instant.ofEpochMilli(ms).atZone(CAIRO_ZONE).toLocalDate())
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
                Spacer(Modifier.height(RafeeqSpacing.md))
            }
        }
    }
    // ── the departure sheet ──────────────────────────────────────────────────────────────────────────────
    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = (departAfter ?: (8 * 60)) / 60,
            initialMinute = (departAfter ?: (8 * 60)) % 60,
            is24Hour = true,
        )
        ModalBottomSheet(onDismissRequest = { showTimePicker = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                Text(
                    TransitServicesChrome.tr("القيام بعد"),
                    fontWeight = FontWeight.Bold, fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                )
                // Quick values, then the picker for an exact minute.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    listOf(6, 8, 12, 16, 20).forEach { hour ->
                        RfChip(
                            ltr(formatMinutesOfDay(hour * 60)),
                            selected = departAfter == hour * 60,
                            onClick = { onDepartAfterChange(hour * 60); showTimePicker = false },
                        )
                    }
                }
                TimePicker(state = timeState)
                Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    RfAction(
                        text = TransitServicesChrome.tr("اختار"),
                        onClick = {
                            onDepartAfterChange(timeState.hour * 60 + timeState.minute)
                            showTimePicker = false
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                    RfAction(family = RfActionFamily.Secondary, text = TransitServicesChrome.tr("أي وقت"),
                        onClick = { onDepartAfterChange(null); showTimePicker = false },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                }
                Spacer(Modifier.height(RafeeqSpacing.md))
            }
        }
    }
    // ── the order sheet ─────────────────────────────────────────────────────────────────────────────────
    if (showSortSheet) {
        ModalBottomSheet(onDismissRequest = { showSortSheet = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                Text(
                    TransitServicesChrome.tr("الترتيب"),
                    fontWeight = FontWeight.Bold, fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                )
                listOf(
                    TrainSort.NEAREST to TransitServicesChrome.tr("الأقرب في المغادرة"),
                    TrainSort.FASTEST to TransitServicesChrome.tr("الأسرع"),
                    TrainSort.CHEAPEST to TransitServicesChrome.tr("الأرخص"),
                ).forEach { (mode, label) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { onSortChange(mode); showSortSheet = false },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label,
                            modifier = Modifier.weight(1f),
                            fontWeight = if (sort == mode) FontWeight.Bold else FontWeight.Medium,
                            fontSize = RafeeqType.body,
                        )
                        if (sort == mode) {
                            Icon(
                                painterResource(R.drawable.rf_check),
                                contentDescription = null,
                                tint = LocalRafeeq.current.brand,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(RafeeqSpacing.md))
            }
        }
    }
}

/**
 * «آخر مشاويرك» (item 6, Muse's option أ): the two routes the person last searched, and nothing else. Tapping a
 * row puts the route back in the search card without searching - the button stays theirs to press. No dates, no
 * results and no home/work chips: the section says only what the app actually recorded.
 */
@Composable
fun RecentTripsSection(trips: List<Pair<EnrStation, EnrStation>>, onPick: (EnrStation, EnrStation) -> Unit) {
    val p = LocalRafeeq.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        Text(
            TransitServicesChrome.tr("آخر مشاويرك"),
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = p.mutedText,
            modifier = Modifier.padding(top = RafeeqSpacing.md),
        )
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                trips.forEachIndexed { index, (from, to) ->
                    if (index > 0) {
                        androidx.compose.material3.HorizontalDivider(color = p.line)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPick(from, to) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(32.dp)
                                .clip(RoundedCornerShape(RafeeqRadius.small))
                                .background(p.mintWash),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.rf_transport_train),
                                contentDescription = null,
                                tint = p.brandText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.size(RafeeqSpacing.sm))
                        Text(
                            TransitServicesChrome.tr("قطار") + " · " +
                                TransitServicesChrome.tr("{from} ← {to}", mapOf("from" to from.displayName(), "to" to to.displayName())),
                            modifier = Modifier.weight(1f),
                            fontSize = RafeeqType.label,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            painterResource(R.drawable.rf_chevron_left),
                            contentDescription = null,
                            tint = p.mutedText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationPickerRow(label: String, station: EnrStation?, onPick: (EnrStation) -> Unit) {
    // A real search field over all 38 bookable stations: normalised contains
    // on the Arabic and English names, with an exact findByName match first.
    // The old shape showed the first 8 stations and a note telling the
    // person to type — with no field to type in.
    val p = LocalRafeeq.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query) { EnrStations.search(query) }
    Column {
        // Review, 20 Dec (item 4): the label is above the field, exactly as TransitSelectField draws it — same
        // size, same muted colour, same 4dp gap — so one component no longer has two shapes across three tabs.
        // The «حدد من الخريطة» action that lived inside each field is gone (Ahmed, 21 Dec: «ايه لازمة أعرض من الخريطة
        // دي؟ ما نبحث عادي ليه زراير ملهاش لازمة وخلاص»). The field opens the station list and that is the whole
        // interaction — the station sheet still carries its own directions row for a station already chosen.
        // The label sits on the same leading edge as the value inside the field under it (main, 24 Dec): it had no
        // horizontal inset while the value had 8 start and 4 end, so the label's ink ended at the card's edge and the
        // value's ended 8dp short of it - two edges for one component. Measured on 69-trains-search at 390: label
        // 914-1122, value 60-1098 inside a card that ends at 1122 and 48.
        Text(
            label,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = p.mutedText,
            modifier = Modifier.padding(start = RafeeqSpacing.sm, bottom = 4.dp),
        )
        // The same field the transport hub draws (main, 25 Dec, from the independent review, item 3): a 1dp edge
        // and a chevron at the end. The trains field was a bare mint wash with no edge and no cue, so it read as a
        // filled label rather than something that opens a picker, and the two screens spoke two shapes for one
        // control. The wash and the ink stay exactly as they were; the edge and the chevron are the hub's.
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control))
                .background(p.actionSoft)
                .border(
                    BorderStroke(1.dp, if (LocalIsDark.current) p.nightLine else p.line),
                    RoundedCornerShape(RafeeqRadius.control),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clickable { expanded = !expanded }
                    // Symmetric (main, 24 Dec): 8 start and 4 end put the value 8dp from the card's edge on one side
                    // and 4dp on the other, which is the 1038-wide field the audit measured inside 48..1122.
                    .padding(horizontal = RafeeqSpacing.sm),
                contentAlignment = Alignment.CenterStart,
            ) {
                // The field sits on [actionSoft], which follows the theme now (light mint / #1E4149), so the value
                // takes [actionSoftText] — dark nile on light, paper on dark — instead of a fixed ink that only read
                // on one of them.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(station?.displayName() ?: TransitServicesChrome.tr("اختار محطة"), color = p.actionSoftText, fontWeight = FontWeight.Bold, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(
                        painterResource(if (expanded) R.drawable.rf_chevron_up else R.drawable.rf_chevron_down),
                        contentDescription = null,
                        tint = p.actionSoftText.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        // Review, 20 Dec (items 15 and 40): the picker was a two-row strip inside the card — «٣٩ محطة» and two
        // rows, the second cut by the card's edge, with the search field in the card above it. It is a full sheet
        // now, as the review asked («ملء الشاشة أو ورقة طويلة بالبحث»): the search sits inside it at the top, every
        // row is a 52dp target, and the whole catalogue is reachable — no take(8), no «كمّل الكتابة عشان تضيّق».
        if (expanded) {
            ModalBottomSheet(onDismissRequest = { expanded = false; query = "" }) {
                // The title LOOKED cut by the sheet's top edge (screens 420e7154 and d7a2ce0b). It was not: the
                // geometry was fine and the cause was the colour, fixed two lines below. The two wrong fixes are
                // recorded here so they do not come back - an extra top padding (lg) pushed the title 57dp below
                // the drag handle (tree on 1102ce4f: handle ends y=1344, title starts y=1458, density 2), and a
                // height cap changed nothing. After the colour fix the gap is 33dp and the title reads whole
                // (tree on the 44-station-sheet run: handle ends y=1344, title starts y=1410, density 2).
                // No extra top padding: the sheet already puts its own gap under the handle, and the date and sort
                // sheets in this file carry none either - this one matches them.
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    // The colour was `p.ink`, which in this theme is darker than the sheet's own surface: the title
                    // read as a washed-out teal strip and looked cut (shots on 420e7154, d7a2ce0b, 344a0520 and
                    // 1102ce4f). The padding and the height cap changed nothing because the geometry was fine.
                    // Other sheets in this file set no colour and inherit the sheet's content colour; this one now
                    // does the same.
                    Text(
                        label,
                        fontSize = RafeeqType.title,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(TransitServicesChrome.tr("اكتب اسم المحطة..."), fontSize = RafeeqType.body) },
                        singleLine = true,
                        // No autocorrect and no suggestion strip (main, 25 Dec, from the independent review, item 6):
                        // the station names are Arabic proper nouns, and an English keyboard offered to replace them
                        // with English words - the field is a lookup, not prose. The train-number field below takes
                        // no suggestions either.
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrect = false),
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                eg.rafeeq.app.ui.kit.RfAction(TransitServicesChrome.tr("امسح البحث"), { query = "" }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true)
                            }
                        } else null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    // Result count is always stated, so a narrowed list never reads as the whole catalogue.
                    Text(
                        TransitServicesChrome.tr("{n} {stations}", mapOf("n" to matches.size, "stations" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.stations(matches.size)))),
                        fontSize = RafeeqType.caption, color = p.mutedText,
                        modifier = Modifier.padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
                    )
                    if (matches.isEmpty()) {
                        Text(
                            TransitServicesChrome.tr("مفيش نتائج لـ«{query}»", mapOf("query" to query.trim())),
                            fontSize = RafeeqType.body, color = p.mutedText,
                            modifier = Modifier.padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
                        )
                        Text(
                            TransitServicesChrome.tr("مفيش محطة بالاسم ده في الحجز الرسمي."),
                            fontSize = RafeeqType.caption, color = p.mutedText,
                            modifier = Modifier.padding(horizontal = RafeeqSpacing.sm),
                        )
                    } else {
                        // An explicit cap, not weight: the sheet measures its content with an unbounded height, so a
                        // weighted list neither shrinks nor scrolls — the header got pushed past the sheet's top edge
                        // and «محطة القيام» was drawn cut (shots on 420e7154, d7a2ce0b and 344a0520).
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                            items(matches, key = { it.id }) { candidate ->
                                val isSelected = candidate.id == station?.id
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(RafeeqRadius.small))
                                        .background(if (isSelected) p.selectedFill else Color.Transparent)
                                        .semantics { selected = isSelected }
                                        .clickable { onPick(candidate); expanded = false; query = "" }
                                        .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isSelected) {
                                        // Drawn check, not a text glyph.
                                        Canvas(Modifier.size(16.dp)) {
                                            val w = size.width; val h = size.height; val stroke = 2.dp.toPx()
                                            drawLine(p.selectedText, Offset(w * 0.15f, h * 0.55f), Offset(w * 0.42f, h * 0.82f), stroke, StrokeCap.Round)
                                            drawLine(p.selectedText, Offset(w * 0.42f, h * 0.82f), Offset(w * 0.88f, h * 0.2f), stroke, StrokeCap.Round)
                                        }
                                        Spacer(Modifier.size(RafeeqSpacing.sm))
                                    }
                                    Text(
                                        candidate.displayName(),
                                        color = if (isSelected) p.selectedText else Color.Unspecified,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    // Secondary line: ENR's English name, and nothing else. The number that used to
                                    // follow it (44311 for أبوتشت) is ENR's own internal station code, not a postcode
                                    // — but 44xxx is the Sharqia range and Abu Tisht's real postcode is 83661 in
                                    // Qena, so a person reading it as a postcode would be sent to the wrong
                                    // governorate. Nothing uses the code: search matches the English name and seats
                                    // are keyed by the 18-digit id. It stays in the catalogue (EnrStations), off the
                                    // screen (main, 20 Dec).
                                    Text(
                                        ltr(candidate.en),
                                        fontSize = RafeeqType.caption, color = p.mutedText, maxLines = 1,
                                    )
                                }
                                Box(Modifier.fillMaxWidth().height(1.dp).background(p.dividerLine.copy(alpha = 0.5f)))
                            }
                        }
                    }
                    // 96dp bottom clearance inside the sheet itself: the floating Ask button (44dp + 14dp edge
                    // margin) covered «أسوان» in the 2026-12-17 screenshot; this lets the last rows scroll fully
                    // clear of it and the tab bar without shifting the whole screen sideways.
                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TrainFilterSheet(
    classes: List<String>, classNames: Map<String, String>, selectedClass: String, onSelectClass: (String) -> Unit,
    availableOnly: Boolean, onAvailable: (Boolean) -> Unit,
    afterMinutes: Int?, onAfter: (Int?) -> Unit,
    dayPart: DayPart?, onDayPart: (DayPart?) -> Unit,
    sort: TrainSort, onSort: (TrainSort) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit,
) {
    val english = Strings.lang == "en"
    var showExactTime by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (english) "Filters" else "فلترة", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = RafeeqType.title)
                eg.rafeeq.app.ui.kit.RfAction(if (english) "Clear all" else "مسح الكل", onClear, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true)
            }
            Text(if (english) "Class" else "الدرجة", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RfChip(text = if (english) "All" else "الكل", selected = selectedClass.isEmpty(), onClick = { onSelectClass("") })
                classes.distinct().forEach { code ->
                    // Arabic screen: the reply's own label when this code was seen with one. English screen: the
                    // dictionary's name for the code, because a provider string is Arabic and would sit untranslated
                    // in a Latin sheet.
                    RfChip(
                        text = if (Strings.lang == "en") TransitServicesChrome.tr(EnrStations.classAr(code))
                        else classNames[code] ?: EnrStations.classAr(code),
                        selected = selectedClass == code, onClick = { onSelectClass(code) },
                    )
                }
            }
            Text(if (english) "Departure time" else "وقت القيام", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RfChip(text = if (english) "Any time" else "أي وقت", selected = dayPart == null && afterMinutes == null, onClick = { onDayPart(null); onAfter(null) })
                DAY_PARTS.forEach { part -> RfChip(text = TransitServicesChrome.tr(part.labelAr), selected = dayPart?.key == part.key, onClick = { onDayPart(if (dayPart?.key == part.key) null else part) }) }
            }
            RfAction(family = RfActionFamily.Secondary, text = afterMinutes?.let { TransitServicesChrome.tr("القيام بعد {time}", mapOf("time" to ltr(formatMinutesOfDay(it)))) }
                    ?: TransitServicesChrome.tr("القيام بعد"),
                onClick = { showExactTime = !showExactTime }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            )
            if (showExactTime) {
                val initial = afterMinutes ?: 480
                val time = rememberTimePickerState(initialHour = initial / 60, initialMinute = initial % 60, is24Hour = true)
                TimePicker(state = time)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RfAction(text = TransitServicesChrome.tr("اختار"), onClick = { onAfter(time.hour * 60 + time.minute); showExactTime = false }, modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                    RfAction(family = RfActionFamily.Secondary, text = if (english) "Clear time" else "مسح الوقت", onClick = { onAfter(null); showExactTime = false }, modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                }
            }
            RfChip(text = TransitServicesChrome.tr("المتاح بس"), selected = availableOnly, onClick = { onAvailable(!availableOnly) })
            Text(if (english) "Sort" else "الترتيب", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TrainSort.values().forEach { option ->
                    val label = when (option) {
                        TrainSort.NEAREST -> "الأقرب في المغادرة"
                        TrainSort.FASTEST -> "الأسرع"
                        TrainSort.CHEAPEST -> "الأرخص"
                    }
                    RfChip(text = TransitServicesChrome.tr(label), selected = sort == option, onClick = { onSort(option) })
                }
            }
            MutedText(if (english) "Train types are not supplied by the booking source." else "نوع القطار مش متاح من مصدر الحجز.")
            RfAction(text = if (english) "Show results" else "اعرض النتائج", onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterChips(
    classes: List<String>,
    selectedClass: String,
    onSelectClass: (String) -> Unit,
    availableOnly: Boolean,
    onToggleAvailableOnly: () -> Unit,
    afterMinutes: Int?,
    onClearDepartAfter: () -> Unit,
) {
    // One scrolling row holds every filter on the screen (Muse, 21 Dec, answer 5): the class chips with «الكل»
    // first, then «المتاح بس», then the departure-time chip when a time is set. The label is the card's own class
    // name (answer 6), so a chip can never name a class the card does not, and the row scrolls sideways instead
    // of wrapping — a second filter line pushed the first result down.
    val rowState = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyRow(
        state = rowState,
        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        // Muse (21 Dec): a chip cut at the screen edge reads as a broken word — fade only the side that has more.
        modifier = Modifier.fadeHorizontalEdges(rowState),
    ) {
        if (classes.size > 1) {
            item { RfChip(text = TransitServicesChrome.tr("الكل"), selected = selectedClass.isEmpty(), onClick = { onSelectClass("") }) }
            items(classes, key = { it }) { code ->
                RfChip(text = TransitServicesChrome.tr(EnrStations.classAr(code)), selected = selectedClass == code, onClick = { onSelectClass(code) })
            }
        }
        item {
            RfChip(
                text = TransitServicesChrome.tr("المتاح بس"),
                selected = availableOnly,
                onClick = onToggleAvailableOnly,
            )
        }
        if (afterMinutes != null) {
            item {
                RfChip(
                    text = TransitServicesChrome.tr("القيام بعد {time}", mapOf("time" to ltr(formatMinutesOfDay(afterMinutes)))),
                    selected = true,
                    onClick = onClearDepartAfter,
                )
            }
        }
    }
}

@Composable
fun DayBoardHeader(
    fromName: String,
    toName: String,
    date: LocalDate,
    onSaleShown: Int,
    timetableShown: Int,
    hiddenByFilter: Int = 0,
    onEdit: (() -> Unit)? = null,
) {
    // Only what is on screen is counted, and timetable-only trains are
    // never folded into the result count: they are named separately as
    // not on sale. Anything a filter hid is stated, not silently dropped
    // from the arithmetic.
    // Bidi-safe counts: only the number is LTR-isolated, never the whole
    // Arabic phrase (wrapping the phrase flipped its reading order), and
    // the noun agrees with the count instead of one frozen form.
    val parts = buildList {
        if (onSaleShown > 0) add(TransitServicesChrome.tr(
            when (onSaleShown) { 1 -> "قطار واحد للبيع"; 2 -> "قطاران للبيع"; in 3..10 -> "{count} قطارات للبيع"; else -> "{count} قطارًا للبيع" },
            mapOf("count" to ltr(onSaleShown.toString()))))
        if (timetableShown > 0) add(TransitServicesChrome.tr(
            when (timetableShown) { 1 -> "قطار واحد في الجدول بس"; 2 -> "قطاران في الجدول بس"; in 3..10 -> "{count} قطارات في الجدول بس"; else -> "{count} قطارًا في الجدول بس" },
            mapOf("count" to ltr(timetableShown.toString()))))
        if (hiddenByFilter > 0) add(TransitServicesChrome.tr(
            when (hiddenByFilter) { 1 -> "قطار واحد مخفي بالفلتر"; 2 -> "قطاران مخفيان بالفلتر"; in 3..10 -> "{count} قطارات مخفية بالفلتر"; else -> "{count} قطارًا مخفي بالفلتر" },
            mapOf("count" to ltr(hiddenByFilter.toString()))))
    }
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        // The result names its own route and day: counts alone left the reader
        // to scroll back to the search card to know what these trains are for.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                TransitServicesChrome.tr("قطارات {from} ← {to}", mapOf("from" to fromName, "to" to toName)),
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Bold, fontSize = RafeeqType.title,
                lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            // Item 7 (Muse, 20 Dec): «تعديل» sits on the route line and reopens the search card in place -
            // never a sheet, never a second copy of the card.
            onEdit?.let {
                eg.rafeeq.app.ui.kit.RfAction(TransitServicesChrome.tr("تعديل"), it, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true)
            }
        }
        // Items 7 and 8 (Muse, 21 Dec): «النهارده» rides the counter's own line — the day and what it holds are
        // one fact, not two stacked lines — and the counter itself stays exactly as it was: the trains on sale,
        // the trains on the timetable only, and whatever a filter hid, each said in words.
        Text(
            eg.rafeeq.app.transit.DateFormat.travelDay(date, LocalDate.now(CAIRO_ZONE)) + " · " +
                (if (parts.isEmpty()) TransitServicesChrome.tr("مفيش رحلات معروضة") else parts.joinToString(" · ")),
            fontWeight = FontWeight.Bold, fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
        )
    }
}

/**
 * The timetable section's one heading and its one explanation (Muse, 21 Dec, answers 1–3): the title says what
 * these trains are («قطارات في الجدول، ومفيش رد حجز ليها دلوقتي.»), the count lives in the counter above and is
 * not repeated here, and the reason is stated once — on this heading — instead of on every card under it.
 */
@Composable
fun TimetableOnlyHeader() {
    val p = LocalRafeeq.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        Text(
            TransitServicesChrome.tr("قطارات في الجدول، ومفيش رد حجز ليها دلوقتي."),
            fontWeight = FontWeight.Bold, fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
        Text(
            TransitServicesChrome.tr("مواعيدها من جدول السكة الحديد الرسمي. مفيش سعر ولا مقاعد ليها في بيانات الحجز، فمفيش رقم بنعرضه."),
            fontSize = RafeeqType.caption, color = p.mutedText,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
    }
}

/** One bookable train: times biggest, then class rows, then actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainCard(train: Train, viewModel: TrainsViewModel, selectedClass: String = "") {
    val p = LocalRafeeq.current
    val context = LocalContext.current
    val seatChecks by viewModel.seatChecks.collectAsState()
    val seatBusy by viewModel.seatCheckBusy.collectAsState()
    val stopsMap by viewModel.stops.collectAsState()
    val stopsBusy by viewModel.stopsBusy.collectAsState()
    val key = trainRequestKey(train)
    var stopsOpen by rememberSaveable(key) { mutableStateOf(false) }

    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Reading direction follows the language: in Arabic the
                // departure sits at the right (start) and the arrow points
                // left to arrival; in English departure is left, arrow
                // right. Each time is labelled under it (قيام / وصول) and
                // the digits themselves stay LTR-isolated.
                run {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(ltr(timeOf12(train.departIso)), fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Text(TransitServicesChrome.tr("قيام"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                        }
                        Text(if (LocalLayoutDirection.current == LayoutDirection.Rtl) " ← " else " → ", fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), color = p.mutedText)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(ltr(timeOf12(train.arriveIso)), fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Text(TransitServicesChrome.tr("وصول"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                        }
                    }
                }
                // Item 8 (Muse, 20 Dec): the train number stays on the times row, at its edge, instead of opening a
                // second title line under the times. It keeps the badge shape it had as a pill - it is the row's
                // identifier, not another sentence.
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(p.statusBadgeFill)
                        .border(1.dp, p.statusBadgeBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        TransitServicesChrome.tr("قطار {number}", mapOf("number" to ltr(train.number))),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        fontWeight = FontWeight.Bold,
                        color = p.statusBadgeText,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            // One title, the way the results line above it reads (Muse, 19 Dec): «قطار 2025 · القاهرة ←
            // الإسكندرية». The number used to sit in its own pill and the route on the line under it, so the
            // card opened with two competing labels for the same train.
            Text(
                TransitServicesChrome.tr("{from} ← {to}", mapOf("from" to train.from.displayName(), "to" to train.to.displayName())) +
                    (if (isNextDay(train)) TransitServicesChrome.tr(" (وصول اليوم التالي)") else "") +
                    " · ${durationAr(train.durationMin)}",
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            )
            // One price, not one per class (main, 19 Dec, compact transit design): three fares stacked
            // read as three different tickets for one train. The card says the cheapest fare and names the
            // classes beside it; the class-by-class breakdown stays where a person chooses a class - the
            // seats panel on the booking side - and the card no longer carries a seat bar at all.
            // «الأولى 500 ج.م · التانية 300 ج.م» (Muse, 19 Dec): the class name comes first and the price
            // after it, in the same order for every class. The old line put the fare in one column and the
            // class names in another, and RTL read them as two different tickets.
            run {
                val priced = classesForFilter(train.classes, selectedClass).filter { it.fareEgp != null }
                Text(
                    if (priced.isEmpty()) TransitServicesChrome.tr("السعر على الموقع")
                    else priced.joinToString(" · ") {
                        TransitServicesChrome.tr(EnrStations.classAr(it.code)) + " " +
                            TrainFare.text(it.fareEgp!!)
                    },
                    fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            // Item 4 (Muse, 21 Dec): seats first, then stations — the seat count is what a person acts on, and the
            // station list is the detail under it. The two buttons that used to sit here (trip tracking and a
            // crowding report) are gone with the crowding badge above.
            RfAction(family = RfActionFamily.Secondary, text = if (seatBusy.contains(key)) TransitServicesChrome.tr("بنسأل الحجز الرسمي…") else TransitServicesChrome.tr("اتأكد من المقاعد دلوقتي"),
                onClick = { viewModel.checkSeats(train) },
                enabled = !seatBusy.contains(key),
                modifier = Modifier.fillMaxWidth(),
            )
            seatChecks[key]?.let { answer ->
                // Sold out, zero-counter and uncertain are three different things: «نفدت» only when ENR's own
                // noSeats flag says so, «العداد رجع صفر» when a returned count is zero without that flag, and
                // «غير مؤكد» whenever the train is missing from the answer or the check failed.
                when (answer) {
                    is SeatAvailability.Known -> Column {
                        val matching = classesForFilter(answer.classes, selectedClass)
                        // A hedge is not information (Ahmed, 21 Dec: «غير مؤكد» is forbidden on screen). With no
                        // class in the reply there is nothing to say about this filter, so the screen says nothing
                        // instead of printing an unconfirmed verdict over the list.

                        if (matching.isEmpty()) MutedText(TransitServicesChrome.tr("المقاعد غير مؤكدة — اتأكد وقت الحجز"))
                        if (matching.isNotEmpty() && matching.all { it.availability() == ClassAvailability.SOLD_OUT }) {
                            Text(
                                TransitServicesChrome.tr("نفدت — مفيش مقاعد في الدرجات دي للقطار ده على الخط والتاريخ ده."),
                                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            )
                        }
                        matching.forEach { row ->
                            Text(
                                "${TransitServicesChrome.tr(EnrStations.classAr(row))}: ${classSeatAr(row)}",
                                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
                            )
                            // Per-coach seats only when the reply actually carried them AND they add up to the
                            // train's own remaining count: a breakdown that does not sum is not this train's, and
                            // printing it would invent seats. Never from a stale reading.
                            if (!SeatReading.isStale(answer.readAt, Instant.now())) {
                                row.coachAvailableSeats?.takeIf { it.isNotEmpty() && it.sum() == row.seatsRemaining }?.let { coaches ->
                                    MutedText(
                                        (if (Strings.lang == "en") "Available seats per reported coach: " else "المقاعد المتاحة لكل عربة في الرد: ") +
                                            coaches.joinToString(" · ")
                                    )
                                }
                            }
                        }
                        // The reading is a moment, not a fact: the count is stamped with the clock it was
                        // taken at, in Cairo time, so a person can see how old the answer is (main, 20 Dec —
                        // one reading per train, with its time). Past half an hour it stops passing for live.
                        Text(
                            TransitServicesChrome.tr(
                                if (SeatReading.isStale(answer.readAt, Instant.now())) {
                                    "قراءة الساعة {time} — مش لحظي · المقاعد ممكن تكون اتغيّرت، فاتأكد وقت الحجز."
                                } else {
                                    "قراءة الساعة {time} · المقاعد ممكن تتغيّر بعدها، فاتأكد وقت الحجز."
                                },
                                mapOf("time" to ltr(TrainClock.of(answer.readAt.atZone(TrainClock.CAIRO), english = Strings.lang == "en"))),
                            ),
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        )
                    }
                    is SeatAvailability.Aggregate -> Column {
                        val total = answer.totalSeats
                        Text(
                            if (selectedClass.isNotEmpty()) TransitServicesChrome.tr("المقاعد غير مؤكدة — اتأكد وقت الحجز")
                            else if (answer.soldOut) TransitServicesChrome.tr("نفدت المقاعد")
                            else if (total != null && total > 0) TransitServicesChrome.tr("{count} مقعد متاح", mapOf("count" to ltr(total.toString())))
                            else if (total == 0) TransitServicesChrome.tr("العداد رجع صفر — اتأكد في الحجز")
                            else TransitServicesChrome.tr("المقاعد غير مؤكدة — اتأكد وقت الحجز"),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                        )
                        MutedText(TransitServicesChrome.tr("العدد للقطار كله، مش لكل درجة."))
                        Text(
                            TransitServicesChrome.tr(
                                if (SeatReading.isStale(answer.readAt, Instant.now()))
                                    "قراءة الساعة {time} — مش لحظي · المقاعد ممكن تكون اتغيّرت، فاتأكد وقت الحجز."
                                else "قراءة الساعة {time} · المقاعد ممكن تتغيّر بعدها، فاتأكد وقت الحجز.",
                                mapOf("time" to ltr(TrainClock.of(answer.readAt.atZone(TrainClock.CAIRO), english = Strings.lang == "en"))),
                            ), fontSize = RafeeqType.caption,
                        )
                    }
                    is SeatAvailability.NotFound -> Text(
                        TransitServicesChrome.tr("راجع المحطة — القطار ده مش في بيانات الحجز الرسمية للخط والتاريخ ده، وده مش معناه إن التذاكر نفدت."),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                    is SeatAvailability.UnlinkedStation -> Text(
                        TransitServicesChrome.tr("راجع المحطة — المحطة دي مش من المحطات المربوطة بالحجز الرسمي، فمش بنقدر نسأل عن مقاعد القطار ده."),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                    is SeatAvailability.Unknown -> Text(
                        // The raw reason is an English code ("no response",
                        // "bad json") — failureText turns it into the Arabic
                        // sentence the user can act on, or keeps an Arabic
                        // server message as it is.
                        TransitServicesChrome.tr(
                            "مش عارف دلوقتي — الحجز الرسمي مردّش. جرّب تاني بعد شوية، أو راجع الحجز الرسمي بنفسك. ({reason})",
                            mapOf("reason" to FailureText.failureText(answer.reason, Strings.lang, TransitServicesChrome.tr("معرفناش نقرا التوافر."))),
                        ),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                }
            }
            // Muse (21 Dec, answer 2 of the screenshot review): the seats button is the action, the station list is
            // the detail under it. Same words, less weight — a second filled button made the two read as a choice.
            eg.rafeeq.app.ui.kit.RfAction(family = RfActionFamily.Quiet, text = if (stopsOpen) TransitServicesChrome.tr("اقفل المحطات") else TransitServicesChrome.tr("محطات القطار ومواعيدها"),
                onClick = { stopsOpen = !stopsOpen; if (stopsOpen) viewModel.loadStops(train) },
                modifier = Modifier.fillMaxWidth(),
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = stopsOpen,
                enter = androidx.compose.animation.fadeIn(eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.FAST)),
                exit = androidx.compose.animation.fadeOut(eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.PRESS)),
            ) {
                val stops = stopsMap[key]
                when {
                    key in stopsBusy -> Text(TransitServicesChrome.tr("بنجيب مواعيد المحطات من الجدول الرسمي…"), fontSize = RafeeqType.caption)
                    stops.isNullOrEmpty() -> Text(
                        TransitServicesChrome.tr("مش لاقيين مواعيد محطات القطار ده في جدول اليوم الرسمي، فمش بنعرضها."),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                    else -> Column {
                        stops.forEach { stop ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    stop.station?.displayName() ?: TransitServicesChrome.tr("محطة"),
                                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.size(RafeeqSpacing.xs))
                                Text(
                                    listOfNotNull(
                                        stop.arriveIso?.let { TransitServicesChrome.tr("وصول {arrival}", mapOf("arrival" to ltr(timeOf12(it)))) },
                                        stop.departIso?.let { TransitServicesChrome.tr("قيام {departure}", mapOf("departure" to ltr(timeOf12(it)))) },
                                        if (stop.standMin > 0) TransitServicesChrome.tr("وقوف {minutes} دقيقة", mapOf("minutes" to stop.standMin)) else null,
                                    ).joinToString(" · "),
                                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                                // Maps per station (Ahmed 2026-12-11): pin when
                                // coordinates are verified, name search otherwise.
                                stop.station?.let { station ->
                                    eg.rafeeq.app.ui.kit.RfAction(
                                        text = if (hasVerifiedMapPin(station)) TransitServicesChrome.tr("الخريطة")
                                        else if (Strings.lang == "en") "Search map" else "بحث بالخريطة",
                                        onClick = { openStationDirections(context, station) },
                                        family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Timetable-only train: quieter card, no price, no seats — ever. */
@Composable
fun TimetableOnlyCard(train: Train) {
    val p = LocalRafeeq.current
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Same reading-direction pair as TrainCard: departure at
                // the start side, arrow toward arrival, each time labelled.
                run {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(ltr(timeOf12(train.departIso)), fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Text(TransitServicesChrome.tr("قيام"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                        }
                        Text(if (LocalLayoutDirection.current == LayoutDirection.Rtl) " ← " else " → ", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = p.mutedText)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(ltr(timeOf12(train.arriveIso)), fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Text(TransitServicesChrome.tr("وصول"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(TransitServicesChrome.tr("قطار {number}", mapOf("number" to ltr(train.number))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // «في الجدول بس» (muse, 22 Dec): the badge is back on the card. It was taken off earlier the same day
            // as a duplicate of the list's own explanation, and muse's ruling is the other way: a row that carries
            // no price and no seats has to name why by itself, because a card is read alone when it is scrolled
            // to. Pill at height 26 - the shape the number badge beside it already uses - so the two read as one
            // family. The card still never shows a price or seats.
            Box(
                Modifier.padding(top = 6.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.statusBadgeFill)
                    .border(1.dp, p.statusBadgeBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    TransitServicesChrome.tr("في الجدول بس"),
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    fontWeight = FontWeight.Bold,
                    color = p.statusBadgeText,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Fare card: band shown, price shown — plus the price-date line (Instinct 2026-12-09, answer 4). Source names/URLs stay in the Sources tab. */
/**
 * «الأسعار والمصادر» — collapsed, and only when it has something real to say (Muse, 20 Dec, item 18).
 *
 * Everything in it comes from the board in hand: the cheapest fare it returned and which train carries it, one
 * line per class with the cheapest fare seen for that class, the source each row was read from with the day we
 * read it, and the count of trains that came back with no fare at all (timetable-only rows) so a missing number
 * is stated instead of hidden. A board with no priced class and no source draws nothing - an empty box is worse
 * than no box.
 */
@Composable
fun FareSourcesSection(trains: List<Train>, timetableOnly: List<Train>, selectedClass: String = "") {
    val p = LocalRafeeq.current
    val ctx = LocalContext.current
    val priced = trains.filter { lowestFareForFilter(it.classes, selectedClass) != null }
    val sources = trains.map { it.source }.distinctBy { it.labelAr + "|" + it.readAt }
    if (priced.isEmpty() && sources.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }

    // Cheapest fare per class across the whole board, so the section answers "what does AC 2 cost today?".
    val perClass: List<Pair<String, Double>> = buildMap<String, Double> {
        for (t in priced) for (c in classesForFilter(t.classes, selectedClass)) {
            val fare = c.fareEgp ?: continue
            val seen = this[c.code]
            if (seen == null || fare < seen) this[c.code] = fare
        }
    }.toList().sortedBy { it.second }

    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    TransitServicesChrome.tr("الأسعار والمصادر"),
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                )
                Icon(
                    painterResource(if (open) R.drawable.rf_chevron_up else R.drawable.rf_chevron_down),
                    contentDescription = TransitServicesChrome.tr(if (open) "اقفل" else "افتح"),
                    tint = p.mutedText,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (open) {
                val cheapest = priced.minByOrNull { t -> lowestFareForFilter(t.classes, selectedClass) ?: Double.MAX_VALUE }
                cheapest?.let { t ->
                    val fare = lowestFareForFilter(t.classes, selectedClass) ?: return@let
                    Text(
                        TransitServicesChrome.tr(
                            "أرخص سعر في الصفحة دي: {fare} ج.م على قطار {number}",
                            mapOf("fare" to TrainFare.digits(fare), "number" to ltr(t.number)),
                        ),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        fontWeight = FontWeight.Bold,
                    )
                }
                perClass.forEach { (code, fare) ->
                    Text(
                        TransitServicesChrome.tr(EnrStations.classAr(code)) + " — " +
                            (if (Strings.lang == "en") "From " else "من ") + TrainFare.text(fare),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                }
                if (timetableOnly.isNotEmpty()) {
                    Text(
                        TransitServicesChrome.tr(
                            "{count} قطار من غير سعر في الصفحة دي — دول مواعيد من جدول اليوم بس، والسعر على موقع الحجز.",
                            mapOf("count" to ltr(timetableOnly.size.toString())),
                        ),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        color = p.mutedText,
                    )
                }
                sources.forEach { src ->
                    Text(
                        src.labelAr + " · " + TransitServicesChrome.tr(
                            "اتقرأ {date}",
                            mapOf("date" to eg.rafeeq.app.transit.DateFormat.travelDay(
                                src.readAt.atZone(CAIRO_ZONE).toLocalDate(), LocalDate.now(CAIRO_ZONE))),
                        ) + (src.datasetCheckedAt?.let { " · " + TransitServicesChrome.tr("آخر تحديث للجدول: {when}", mapOf("when" to it)) } ?: ""),
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        color = p.mutedText,
                    )
                    src.url?.let { url ->
                        eg.rafeeq.app.ui.kit.RfAction(TransitServicesChrome.tr("افتح المصدر"), { openUrl(ctx, url) }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true)
                    }
                }
            }
        }
    }
}

private fun durationAr(minutes: Int): String {
    if (minutes <= 0) return ""
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> TransitServicesChrome.tr("{minutes} دقيقة", mapOf("minutes" to m))
        m == 0 -> TransitServicesChrome.tr("{hours} ساعة", mapOf("hours" to h))
        else -> TransitServicesChrome.tr("{hours} س {minutes} د", mapOf("hours" to h, "minutes" to m))
    }
}

private fun seatCountAr(seats: Int): String = when (seats) {
    0 -> TransitServicesChrome.tr("العداد رجع صفر — اتأكد في الحجز")
    1 -> TransitServicesChrome.tr("مقعد واحد")
    2 -> TransitServicesChrome.tr("مقعدان")
    else -> TransitServicesChrome.tr("{seats} مقعد", mapOf("seats" to seats))
}

/**
 * One class row's seat label. Sold out reads "نفدت" and only ever for a
 * returned count of 0; a class with no row in the answer is never rendered
 * as sold out (see [Train.classAvailability] — it is "غير مؤكد").
 */
private fun classSeatAr(row: TrainClassAvailability): String = when (row.availability()) {
    ClassAvailability.AVAILABLE -> seatCountAr(row.seatsRemaining)
    // Only ENR's own noSeats flag may say «نفدت». It has never been true in any answer we have read, so in practice
    // a zero reaches the branch below instead - the counter returned zero, which is not a claim that seats are gone.
    ClassAvailability.SOLD_OUT -> TransitServicesChrome.tr("نفدت")
    ClassAvailability.COUNTER_ZERO -> TransitServicesChrome.tr("العداد رجع صفر — اتأكد في الحجز")
    // Unreachable for a row the API returned (availability() only returns
    // AVAILABLE / SOLD_OUT); kept so the three states stay exhaustive.
    ClassAvailability.UNCERTAIN -> TransitServicesChrome.tr("راجع المحطة")
}
