package eg.rafeeq.trains

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.kit.EmptyState
import eg.rafeeq.app.ui.kit.ErrorState
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.util.FailureText
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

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
 *   card (24sp, extra-bold); the train number is a small badge; class rows are
 *   quiet 12sp rows; fares are bold but never bigger than the times. A rider
 *   scans times first — the layout admits it.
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
 *   shows counts + a crowd badge from confirmed rider reports (labelled
 *   "تقرير ركاب"، never as official data).
 * - No fare without a band: if no fare band set is cached, the fare card says
 *   "الأجرة غير متاحة حاليًا" instead of showing a number.
 */

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

private fun timeOf(iso: String): String = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(CAIRO_ZONE).format(TIME_FORMAT)
}.getOrDefault("—")

private fun isNextDay(train: Train): Boolean {
    val dep = runCatching { OffsetDateTime.parse(train.departIso).toLocalDate() }.getOrNull()
    val arr = runCatching { OffsetDateTime.parse(train.arriveIso).toLocalDate() }.getOrNull()
    return dep != null && arr != null && arr > dep
}

private val DMY_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Instant → dd/MM/yyyy in Cairo time, for price-date lines (Instinct answer 4). */
private fun dmy(instant: Instant): String = instant.atZone(CAIRO_ZONE).format(DMY_FORMAT)

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/** Entry point: the trains tab. */
@Composable
fun TrainsScreen(viewModel: TrainsViewModel) {
    val state by viewModel.uiState.collectAsState()
    val from by viewModel.from.collectAsState()
    val to by viewModel.to.collectAsState()
    val date by viewModel.date.collectAsState()
    val classes by viewModel.classesPresent.collectAsState()
    val selectedClass by viewModel.selectedClass.collectAsState()
    val availableOnly by viewModel.availableOnly.collectAsState()
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TrainsSearchCard(
                from = from, to = to, date = date,
                onRouteChange = { f, t, d -> viewModel.setRoute(f, t, d) },
                onSwap = { viewModel.swapStations() },
            )
        }
        if (classes.size > 1) {
            item {
                ClassChips(
                    classes = classes, selected = selectedClass,
                    onSelect = { viewModel.setClassFilter(it) },
                )
            }
        }
        when (val s = state) {
            TrainsUiState.Idle -> item { EmptyState(title = "دور على قطار", hint = "اختار محطة القيام ومحطة النزول ويوم السفر.") }
            TrainsUiState.Loading -> item { LoadingState(label = "بنجيب رحلات اليوم من جدول السكة الحديد…") }
            is TrainsUiState.Live -> {
                if (s.cachedNote != null) item { RfCard { MutedText(s.cachedNote) } }
                item { DayBoardHeader(board = s.board) }
                // The available-only filter lives in the ViewModel but had no
                // toggle anywhere in the UI; it sits here, under the header.
                item {
                    RfChip(
                        text = "المتاح بس",
                        selected = availableOnly,
                        onClick = { viewModel.setAvailableOnly(!availableOnly) },
                    )
                }
                // availableOnly hides sold-out trains (totalSeats == 0 for every
                // class). A train missing from the answer is not in onSale at all:
                // it is Uncertain, shown under the timetable heading, never
                // filtered or labelled as sold out.
                val shown = s.board.onSale.filter { train ->
                    (selectedClass.isEmpty() || train.classes.any { it.code == selectedClass }) &&
                        (!availableOnly || train.totalSeats > 0)
                }
                if (shown.isEmpty() && s.board.onSale.isNotEmpty()) {
                    item { EmptyState(title = "مفيش قطار بالاختيارات دي", hint = "جرّب تشيل الفلتر أو تغيّر الدرجة.") }
                }
                items(shown, key = { "${it.number}|${it.departIso}" }) { train ->
                    TrainCard(train = train, viewModel = viewModel)
                }
                if (s.board.timetableOnly.isNotEmpty()) {
                    item { TimetableOnlyHeader(count = s.board.timetableOnly.size) }
                    items(s.board.timetableOnly, key = { "tt-${it.number}|${it.departIso}" }) { train ->
                        TimetableOnlyCard(train = train)
                    }
                }
                if (s.board.skippedUnreconciled > 0) {
                    item {
                        RfCard {
                            MutedText("${s.board.skippedUnreconciled} قطار في اليوم ده ماقدرناش نقرا مقاعده من الرد، فمش معروض هنا.")
                        }
                    }
                }
                item {
                    RfButtonSecondary(
                        text = "الحجز الرسمي للخط والتاريخ ده",
                        onClick = {
                            openUrl(context, EnrEndpoints.bookingLink(s.board.from, s.board.to, s.board.date))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            is TrainsUiState.Empty -> item {
                EmptyState(
                    title = "مفيش قطارات معروضة للبيع",
                    hint = s.messageAr,
                    action = {
                        RfButtonSecondary(
                            text = "افتح الحجز الرسمي",
                            onClick = { openUrl(context, s.bookingUrl) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
            }
            is TrainsUiState.Failed -> {
                item {
                    ErrorState(
                        message = "التوافر مش متأكد",
                        description = s.messageAr,
                        onRetry = { viewModel.loadBoard() },
                        retryLabel = "جرّب تاني",
                    )
                }
                item {
                    RfButtonSecondary(
                        text = "افتح الحجز الرسمي",
                        onClick = { openUrl(context, s.bookingUrl) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                s.cachedBoard?.let { board ->
                    item { RfCard { MutedText("دي آخر نسخة محفوظة من جدول اليوم — قد تكون قديمة.") } }
                    items(board.onSale, key = { "${it.number}|${it.departIso}" }) { train ->
                        TrainCard(train = train, viewModel = viewModel)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** One route + one day. The only place from/to/date are set on this tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainsSearchCard(
    from: EnrStation?, to: EnrStation?, date: LocalDate,
    onRouteChange: (EnrStation?, EnrStation?, LocalDate) -> Unit,
    onSwap: () -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("دور على قطار", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            StationPickerRow(label = "محطة القيام", station = from, onPick = { onRouteChange(it, to, date) })
            StationPickerRow(label = "محطة النزول", station = to, onPick = { onRouteChange(from, it, date) })
            TextButton(onClick = onSwap, modifier = Modifier.height(48.dp)) {
                Text("بدّل المحطتين", fontWeight = FontWeight.Bold)
            }
            // The travel date is a real picker now, not display-only text:
            // Material 3 DatePickerDialog, past dates rejected (the
            // repository refuses them too, but the picker must never offer
            // a date the board cannot answer for).
            TextButton(onClick = { showDatePicker = true }, modifier = Modifier.height(48.dp)) {
                Text("يوم السفر: $date${if (date == LocalDate.now(CAIRO_ZONE)) " (النهارده)" else ""}", fontWeight = FontWeight.Bold)
            }
            RfButton(
                text = "اعرض القطارات",
                onClick = { onRouteChange(from, to, date) },
                enabled = from != null && to != null && from.id != to?.id,
                modifier = Modifier.fillMaxWidth(),
            )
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
                        onRouteChange(from, to, Instant.ofEpochMilli(ms).atZone(CAIRO_ZONE).toLocalDate())
                    }
                    showDatePicker = false
                }) { Text("اختار", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء", fontWeight = FontWeight.Bold) }
            },
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
fun StationPickerRow(label: String, station: EnrStation?, onPick: (EnrStation) -> Unit) {
    // A real search field over all 39 bookable stations: normalised contains
    // on the Arabic and English names, with an exact findByName match first.
    // The old shape showed the first 8 stations and a note telling the
    // person to type — with no field to type in.
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val matches = remember(query) {
        if (query.isBlank()) EnrStations.ALL
        else {
            val normalized = EnrStations.normalise(query)
            val exact = EnrStations.findByName(query)
            val contains = EnrStations.ALL.filter {
                EnrStations.normalise(it.ar).contains(normalized) ||
                    it.en.lowercase().contains(query.trim().lowercase())
            }
            (listOfNotNull(exact) + contains).distinct()
        }
    }
    val shown = matches.take(8)
    Column {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { expanded = !expanded }.padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(station?.displayAr() ?: "اختار محطة", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        if (expanded) {
            Column(Modifier.padding(top = 4.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("اكتب اسم المحطة...", fontSize = 14.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                shown.forEach { candidate ->
                    Text(
                        candidate.displayAr(), fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                            .clickable { onPick(candidate); expanded = false; query = "" }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
                if (matches.isEmpty()) {
                    Text(
                        "مفيش محطة بالاسم ده في الحجز الرسمي.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                } else if (matches.size > shown.size) {
                    Text(
                        "${matches.size - shown.size} محطة كمان — كمّل الكتابة عشان تضيّق النتيجة.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassChips(classes: List<String>, selected: String, onSelect: (String) -> Unit) {
    // A wrapping row: the old non-wrapping Row clipped on a 320dp screen
    // despite the file's own "nothing clips at 320dp" claim.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RfChip(text = "الكل", selected = selected.isEmpty(), onClick = { onSelect("") })
        classes.forEach { code ->
            RfChip(text = EnrStations.classAr(code), selected = selected == code, onClick = { onSelect(code) })
        }
    }
}

@Composable
fun DayBoardHeader(board: DayBoard) {
    val sold = board.onSale.size
    val total = sold + board.timetableOnly.size
    Text(
        if (sold > 0) "$total رحلة في جدول اليوم · $sold منهم معروضين للبيع" else "$total رحلة في جدول اليوم",
        fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
    )
}

@Composable
fun TimetableOnlyHeader(count: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("في جدول اليوم بس", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
        Text(
            "مواعيدها من جدول السكة الحديد الرسمي. مفيش سعر ولا مقاعد ليها في رد الحجز، فمفيش رقم بنعرضه.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One bookable train: times biggest, then class rows, then actions. */
@Composable
fun TrainCard(train: Train, viewModel: TrainsViewModel) {
    val context = LocalContext.current
    val seatChecks by viewModel.seatChecks.collectAsState()
    val seatBusy by viewModel.seatCheckBusy.collectAsState()
    val stopsMap by viewModel.stops.collectAsState()
    val crowdMap by viewModel.crowd.collectAsState()
    val key = "${train.number}|${train.departIso}"
    var stopsOpen by remember { mutableStateOf(false) }
    val crowd = crowdMap[key]
    val badge = crowd?.let { crowdingBadge(it) }

    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(timeOf(train.departIso), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text(" ← ", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(timeOf(train.arriveIso), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) { Text("قطار ${train.number}", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
            Text(
                "${train.from.displayAr()} ← ${train.to.displayAr()}" +
                    (if (isNextDay(train)) " (وصول اليوم التالي)" else "") +
                    " · ${durationAr(train.durationMin)}",
                fontSize = 12.sp, fontWeight = FontWeight.Bold,
            )
            badge?.let {
                Text(
                    "الزحام (تقرير ركاب مؤكد): ${crowdLevelAr(it)}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column {
                train.classes.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(EnrStations.classAr(row.code), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            (if (row.fareEgp != null) "${row.fareEgp.toInt()} ج.م" else "السعر على الموقع") +
                                " · " + classSeatAr(row),
                            fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            // Instinct 2026-12-09, answer 4: the SOURCE date under the price,
            // plus our reading date. The live booking API states no fare date,
            // so the source date renders "غير مذكور" — never guessed.
            Text(
                "تاريخ المصدر: ${train.source.datasetCheckedAt?.takeIf { it.isNotBlank() } ?: "غير مذكور"} · اتقرا يوم ${dmy(train.source.readAt)}",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RfButtonSecondary(
                text = if (stopsOpen) "اقفل المحطات" else "محطات القطار ومواعيدها",
                onClick = { stopsOpen = !stopsOpen; viewModel.loadStops(train) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (stopsOpen) {
                val stops = stopsMap[key]
                when {
                    stops == null -> Text("بنجيب مواعيد المحطات من الجدول الرسمي…", fontSize = 12.sp)
                    stops.isEmpty() -> Text(
                        "مش لاقيين مواعيد محطات القطار ده في جدول اليوم الرسمي، فمش بنعرضها.",
                        fontSize = 12.sp,
                    )
                    else -> Column {
                        stops.forEach { stop ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stop.station?.displayAr() ?: "محطة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    listOfNotNull(
                                        stop.arriveIso?.let { "وصول ${timeOf(it)}" },
                                        stop.departIso?.let { "قيام ${timeOf(it)}" },
                                    ).joinToString(" · "),
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
            RfButtonSecondary(
                text = if (seatBusy.contains(key)) "بنسأل الحجز الرسمي…" else "اتأكد من المقاعد دلوقتي",
                onClick = { viewModel.checkSeats(train) },
                enabled = !seatBusy.contains(key),
                modifier = Modifier.fillMaxWidth(),
            )
            seatChecks[key]?.let { answer ->
                // Sold out and uncertain are rendered distinctly, per class:
                // "نفدت" ONLY for a returned count of 0; "غير مؤكد" whenever
                // the train is missing from the answer or the check failed.
                when (answer) {
                    is SeatAvailability.Known -> Column {
                        if (answer.classes.all { it.seatsRemaining == 0 }) {
                            Text(
                                "نفدت — مفيش مقاعد في الدرجات دي للقطار ده على الخط والتاريخ ده.",
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        answer.classes.forEach { row ->
                            Text(
                                "${EnrStations.classAr(row.code)}: ${classSeatAr(row)}",
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        Text("المقاعد ممكن تتغيّر بعد القراءة، فاتأكد وقت الحجز.", fontSize = 12.sp)
                    }
                    is SeatAvailability.NotFound -> Text(
                        "غير مؤكد — القطار ده مش موجود في رد الحجز الرسمي للخط والتاريخ ده، وده مش معناه إن التذاكر نفدت. راجع الحجز الرسمي.",
                        fontSize = 12.sp,
                    )
                    is SeatAvailability.UnlinkedStation -> Text(
                        "غير مؤكد — المحطة دي مش من المحطات المربوطة بالحجز الرسمي، فمش بنقدر نسأل عن مقاعد القطار ده.",
                        fontSize = 12.sp,
                    )
                    is SeatAvailability.Unknown -> Text(
                        // The raw reason is an English code ("no response",
                        // "bad json") — failureText turns it into the Arabic
                        // sentence the user can act on, or keeps an Arabic
                        // server message as it is.
                        "غير مؤكد — ${FailureText.failureText(answer.reason, "ar", "معرفناش نقرا التوافر دلوقتي.")} مفيش رقم بنعرضه — راجع الحجز الرسمي.",
                        fontSize = 12.sp,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RfButtonSecondary(
                    text = "تتبّع رحلتي",
                    onClick = { viewModel.followTrip(train, context) },
                    modifier = Modifier.weight(1f),
                )
                RfButtonSecondary(
                    text = "بلّغ عن الزحام",
                    onClick = { viewModel.loadCrowd(train) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Timetable-only train: quieter card, no price, no seats — ever. */
@Composable
fun TimetableOnlyCard(train: Train) {
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(timeOf(train.departIso), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(" ← ", fontSize = 14.sp)
                Text(timeOf(train.arriveIso), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                Text("قطار ${train.number}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text("مش معروض للبيع دلوقتي", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "التوافر غير مؤكد — غيابه من رد الحجز مش معناه إن التذاكر نفدت.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Fare card: band shown, price shown — plus the price-date line (Instinct 2026-12-09, answer 4). Source names/URLs stay in the Sources tab. */
@Composable
fun FareBandCard(network: String, stationCount: Int, bandSet: FareBandSet?) {
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("الأجرة", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            val band = bandSet?.bands?.firstOrNull { stationCount <= it.maxStations }
            when {
                bandSet == null -> Text("الأجرة غير متاحة حاليًا.", fontSize = 12.sp)
                band == null -> Text("مفيش تذكرة منشورة لعدد المحطات ده.", fontSize = 12.sp)
                else -> {
                    Text("$stationCount محطة — ${band.priceEgp.toInt()} ج.م", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    band.ticketLabelAr?.let { Text(it, fontSize = 12.sp) }
                    // Instinct 2026-12-09, answer 4: source date + our reading
                    // date under the price. datasetCheckedAt is the fare page's
                    // own stated update (e.g. "يونيو 2026"); "غير مذكور" when absent.
                    Text(
                        "تاريخ المصدر: ${bandSet.source.datasetCheckedAt?.takeIf { it.isNotBlank() } ?: "غير مذكور"} · اتقرا يوم ${dmy(bandSet.source.readAt)}",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun durationAr(minutes: Int): String {
    if (minutes <= 0) return ""
    val h = minutes / 60
    val m = minutes % 60
    return if (h == 0) "$m دقيقة" else if (m == 0) "$h ساعة" else "$h س $m د"
}

private fun seatCountAr(seats: Int): String = when (seats) {
    0 -> "نفدت"
    1 -> "مقعد واحد"
    2 -> "مقعدان"
    else -> "$seats مقعد"
}

/**
 * One class row's seat label. Sold out reads "نفدت" and only ever for a
 * returned count of 0; a class with no row in the answer is never rendered
 * as sold out (see [Train.classAvailability] — it is "غير مؤكد").
 */
private fun classSeatAr(row: TrainClassAvailability): String = when (row.availability()) {
    ClassAvailability.AVAILABLE -> seatCountAr(row.seatsRemaining)
    ClassAvailability.SOLD_OUT -> "نفدت"
    // Unreachable for a row the API returned (availability() only returns
    // AVAILABLE / SOLD_OUT); kept so the three states stay exhaustive.
    ClassAvailability.UNCERTAIN -> "غير مؤكد"
}
