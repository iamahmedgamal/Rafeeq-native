package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.bus.BusSortMode
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.BusViewModel
import eg.rafeeq.app.transit.bus.MergedTrip
import eg.rafeeq.app.transit.bus.mergeBoard
import eg.rafeeq.app.transit.bus.mergedSummaryAr
import eg.rafeeq.app.transit.bus.sortMerged
import eg.rafeeq.app.transit.bus.rememberBusViewModel
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip

/**
 * «الأفضل» — the one search Ahmed asked for, as its own tab inside the transport section. The company tabs stay exactly
 * as they are; this screen only reads them.
 *
 * Two modes:
 * - سفر: from, to and date, and every live carrier in one ranked list. The train is not ranked with them, because its
 *   timetable is a dated sample and a sample sorted beside live prices reads as a live price; it is named below the
 *   list with its date and its official booking link instead.
 * - داخلي: metro and BRT give a real route, a real fare and a station count from the bundled line data, so those are
 *   ranked by fare and by station count. There are no departure times for these modes anywhere in that data, so the
 *   screen says so at the top and never prints a clock it does not have. Microbuses are listed with their stand and
 *   their confirmed fare and are not ranked.
 */
@Composable
fun BestTripTab(repo: TransitRepo) {
    var travel by rememberSaveable { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Bold("الأفضل", 16)
                Muted("اختار من وإلى، وتشوف كل الشركات في قائمة واحدة — بالأرخص أو بالأسرع — وبعدها تحجز من موقع الشركة.")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RfChip(text = "سفر", selected = travel, onClick = { travel = true })
            RfChip(text = "داخلي", selected = !travel, onClick = { travel = false })
        }
        if (travel) TravelMode() else LocalMode(repo)
    }
}

@Composable
private fun TravelMode() {
    val vm = rememberBusViewModel()
    val placesState by vm.places.collectAsState()
    val from by vm.from.collectAsState()
    val to by vm.to.collectAsState()
    val date by vm.date.collectAsState()
    val board by vm.board.collectAsState()
    var sortIndex by rememberSaveable { mutableStateOf(0) }
    val sorts = listOf(
        BusSortMode.PRICE to "الأرخص",
        BusSortMode.DURATION to "الأسرع",
        BusSortMode.DEPARTURE to "وقت القيام",
    )
    val sortMode = sorts[sortIndex.coerceIn(0, sorts.lastIndex)].first
    val uri = LocalUriHandler.current

    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val ps = placesState) {
                is BusViewModel.PlacesState.Ready -> {
                    val options = vm.placeOptions(ps.places, departure = true)
                    val names = options.map { it.displayName }.distinct()
                    SelectField(names, from?.displayName ?: "", { picked ->
                        vm.selectFrom(options.firstOrNull { it.displayName == picked })
                    }, { if (it.isEmpty()) "من: اختار" else "من: $it" })
                    val toOptions = vm.placeOptions(ps.places, departure = false)
                    val toNames = toOptions.map { it.displayName }.distinct()
                    SelectField(toNames, to?.displayName ?: "", { picked ->
                        vm.selectTo(toOptions.firstOrNull { it.displayName == picked })
                    }, { if (it.isEmpty()) "إلى: اختار" else "إلى: $it" })
                    Muted("يوم السفر: $date")
                    RfButton(
                        text = "اعرض الأفضل",
                        onClick = { vm.loadBoard() },
                        enabled = vm.canSearch(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!vm.canSearch()) Muted("اختار محطة قيام ومحطة وصول مختلفتين.")
                }
                BusViewModel.PlacesState.Loading, BusViewModel.PlacesState.Idle -> Muted("جارٍ تحميل المحطات…")
                is BusViewModel.PlacesState.Failed -> {
                    Muted(ps.reasonAr)
                    RfButtonSecondary(text = "جرّب تاني", onClick = { vm.loadPlaces() }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    when (val b = board) {
        BusViewModel.BoardUiState.Idle -> Unit
        BusViewModel.BoardUiState.Loading -> RfCard { Muted("جارٍ قراءة الرحلات من مواقع الشركات…") }
        is BusViewModel.BoardUiState.Handoff -> RfCard { Muted(b.reasonAr) }
        is BusViewModel.BoardUiState.Results -> {
            val merged = remember(b.groups) { mergeBoard(b.groups) }
            val rows = remember(merged, sortMode) { sortMerged(merged.rows, sortMode, merged.nearestUnavailable) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sorts.forEachIndexed { index, entry ->
                    RfChip(text = entry.second, selected = sortIndex == index, onClick = { sortIndex = index })
                }
            }
            Muted(mergedSummaryAr(merged))
            rows.forEach { row -> BestTripRow(row, uri) }
            merged.asides.forEach { aside -> RfCard { Muted(aside.reasonAr) } }
            TrainAside(uri)
        }
    }
}

@Composable
private fun BestTripRow(row: MergedTrip, uri: androidx.compose.ui.platform.UriHandler) {
    val trip = row.trip
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Bold(row.companyNameAr, 13)
                Bold(departClockAr(trip.departAt) ?: "الوقت مش معلن", 13)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Body(trip.fareEgp?.let { "${formatEgp(it)} جنيه" } ?: "السعر مش معلن", 12)
                Body(
                    trip.durationMin?.let { "مدة ${it / 60}س ${it % 60}د" } ?: "المدة مش معلنة",
                    12,
                )
            }
            Body(seatsLineAr(trip.toLiveTrip()), 12)
            if (trip.bookable && row.bookUrl.isNotEmpty()) {
                RfButtonSecondary(
                    text = "احجز من ${row.companyNameAr} ↗",
                    onClick = { uri.openUri(row.bookUrl) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** The train, named honestly below the ranked list instead of ranked beside live prices. */
@Composable
private fun TrainAside(uri: androidx.compose.ui.platform.UriHandler) {
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Bold("القطار", 13)
            Muted(
                "مواعيد القطار وأسعاره في التطبيق عينة مسجّلة بتاريخ قراءتها، مش جدول حي، فمش داخلة في الترتيب " +
                    "جنب أسعار الشركات الحية. شوف قسم القطارات للعينة ومصدرها، والحجز من موقع سكك حديد مصر.",
            )
            RfButtonSecondary(
                text = "موقع الحجز الرسمي (سكك حديد مصر) ↗",
                onClick = { uri.openUri("https://obs.enr.gov.eg") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class LocalOption(val modeAr: String, val stations: Int, val fare: Int?)

@Composable
private fun LocalMode(repo: TransitRepo) {
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    val stationNames = remember(repo) {
        repo.metroStations.mapNotNull { it["name"] as? String }.distinct().sorted()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RfCard {
            Muted(
                "الأسعار وعدد المحطات محسوبين من بيانات الخطوط اللي في التطبيق. المواعيد مش منشورة للمودات دي، " +
                    "فمفيش ترتيب بالأسرع هنا — الترتيب بالسعر وعدد المحطات بس.",
            )
        }
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectField(stationNames, from, { from = it }, { if (it.isEmpty()) "من: اختار محطة" else "من: $it" })
                SelectField(stationNames, to, { to = it }, { if (it.isEmpty()) "إلى: اختار محطة" else "إلى: $it" })
            }
        }
        if (from.isNotEmpty() && to.isNotEmpty() && from != to) {
            val options = remember(from, to) {
                val out = ArrayList<LocalOption>()
                repo.data.solveMetroRoute(from, to, true)?.let { out += LocalOption("المترو", it.count, it.fare) }
                runCatching { repo.data.solveBrtRoute(from, to) }.getOrNull()
                    ?.let { out += LocalOption("الترددي BRT", it.count, it.fare) }
                out
            }
            if (options.isEmpty()) {
                RfCard { Muted("مفيش مسار محسوب بين المحطتين دول في بيانات المترو أو الترددي — جرّب محطة تانية.") }
            } else {
                val best = options.minByOrNull { it.fare ?: Int.MAX_VALUE }
                RfCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Bold("الأفضل", 13)
                        Body(
                            best?.let { "${it.modeAr} · ${it.stations} محطة · ${it.fare?.let { f -> "$f جنيه" } ?: "السعر مش معلن"}" }
                                ?: "مفيش خيار محسوب",
                            12, bold = true,
                        )
                    }
                }
                options.forEach { option ->
                    RfCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Body(option.modeAr, 12)
                            Body("${option.stations} محطة", 12)
                            Body(option.fare?.let { "$it جنيه" } ?: "السعر مش معلن", 12)
                        }
                    }
                }
            }
        }
        MicrobusAside(repo)
    }
}

/** Microbuses: a stand and a confirmed fare, never a ranking, because nothing here publishes a departure time. */
@Composable
private fun MicrobusAside(repo: TransitRepo) {
    val hubs = remember(repo) { repo.microbusHubs }
    if (hubs.isEmpty()) return
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Bold("الميكروباص", 13)
            Muted("المواقف والأجرة المؤكدة بس. مفيش مواعيد منشورة للميكروباص، فمفيش ترتيب.")
            hubs.take(12).forEach { hub ->
                val name = (hub["name"] as? String) ?: (hub["nameAr"] as? String) ?: return@forEach
                val fare = (hub["fare"] as? Number)?.toInt()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Body(name, 12)
                    Body(fare?.let { "$it جنيه" } ?: "الأجرة مش مؤكدة", 12)
                }
            }
        }
    }
}

/** One bus trip as the live-seats card wants it, so the seat sentence stays the single implementation. */
private fun BusTrip.toLiveTrip() = eg.rafeeq.app.transit.liveseats.LiveTrip(
    id = id,
    operator = operator,
    fromName = fromName,
    toName = toName,
    departAt = departAt,
    className = className,
    seatsLeft = seatsLeft,
    seatsState = when {
        bookedOut == true || seatsLeft == 0 -> eg.rafeeq.app.transit.liveseats.SeatsState.SOLD_OUT
        seatsLeft != null && seatsLeft > 0 -> eg.rafeeq.app.transit.liveseats.SeatsState.KNOWN
        else -> eg.rafeeq.app.transit.liveseats.SeatsState.UNCERTAIN
    },
)

/** Currency with Western digits and no invented precision. */
private fun formatEgp(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(java.util.Locale.US, "%.2f", value)
