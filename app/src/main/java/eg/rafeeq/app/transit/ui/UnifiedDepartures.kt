package eg.rafeeq.app.transit.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.transit.bus.*
import eg.rafeeq.trains.EnrStations
import eg.rafeeq.trains.TrainsGraph
import eg.rafeeq.trains.TrainClassAvailability
import eg.rafeeq.trains.TrainsUiState
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.ZoneId

private data class Departure(
    val operator: String, val origin: String, val destination: String, val time: String,
    val minutes: Int?, val price: Double?, val seats: Int?, val link: String, val readAt: String,
    val trainClasses: List<TrainClassAvailability> = emptyList(),
    /** The live bus trip behind this row, when there is one. It carries the seat-map keys and the station pins, so the
     *  same seat sheet and the same directions the operator card offers work here too (main, 22 Dec). */
    val trip: BusTrip? = null,
)
private data class SearchResult(val date: LocalDate, val rows: List<Departure>, val partial: Boolean)
private val cairoZone = ZoneId.of("Africa/Cairo")
private fun label(key: String) = TransitServicesChrome.tr(key)
private fun clock(s: String?) = Regex("""(?<![0-9])(?:[01][0-9]|2[0-3]):[0-5][0-9]""")
    .find(s.orEmpty())?.value.orEmpty()

// An explicitly dated provider trip can never leak into a different travel day.
internal fun departureMatchesDay(departAt: String?, date: LocalDate): Boolean {
    val prefix = departAt?.take(10).orEmpty()
    return prefix == date.toString()
}

private fun CoroutineScope.readSource(timeoutMs: Long = 20_000L, block: suspend () -> List<Departure>?) = async {
    try { withTimeoutOrNull(timeoutMs) { block() } }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { null }
}

private val superJetBoard by lazy { BusLiveWiring.superJetEngine({ "" }, { "" }) }

private suspend fun searchDay(ctx: Context, from: String, to: String, date: LocalDate) = coroutineScope {
    val rail = readSource {
        fun railStop(value: String) = EnrStations.findByName(value)?.takeIf {
            val key = EnrStations.normalise(value)
            key == EnrStations.normalise(it.ar) || value.equals(it.en, true) ||
                (value == "رمسيس" && it.code == "108")
        }
        val b = railStop(to) ?: return@readSource emptyList<Departure>()
        val a = railStop(from) ?: return@readSource emptyList<Departure>()
        if (a.id == b.id) return@readSource emptyList<Departure>()
        val state = TrainsGraph.repository(ctx).dayBoard(a, b, date)
        if (state is TrainsUiState.Empty) return@readSource emptyList<Departure>()
        val live = state as? TrainsUiState.Live ?: return@readSource null
        val board = live.board
        if (board.date != date || board.from.id != a.id || board.to.id != b.id) return@readSource null
        (board.onSale + board.timetableOnly).filter { it.date == date }.map { t ->
            val current = live.cachedNote == null && java.time.Duration.between(board.readAt, java.time.Instant.now()).seconds in 0..120 && t.onSale && t in board.onSale
            val trainMinutes = t.durationMin.takeIf { it > 0 }
            val trainFare = if (current) t.classes.filter { !it.soldOutFlag && it.seatsRemaining > 0 }
                .mapNotNull { it.fareEgp }.filter { it.isFinite() && it > 0 }.minOrNull() else null
            Departure("ENR · " + t.number, a.ar, b.ar, clock(t.departIso),
                trainMinutes,
                trainFare,
                t.totalSeats.takeIf { current && it >= 0 && t.classes.isNotEmpty() },
                "https://obs.enr.gov.eg/", board.readAt.atZone(cairoZone).toLocalDateTime().withNano(0).toString(), if (current) t.classes else emptyList())
        }
    }
    val repo = BusWiring.repository(ctx)
    val superJet = readSource(60_000L) {
        val board = superJetBoard.board(BusOperatorIds.SUPERJET, from, to, date)
        if (board.freshness != eg.rafeeq.app.transit.liveseats.LiveFreshness.LIVE) return@readSource null
        val fresh = java.time.Duration.between(board.fetchedAt, java.time.Instant.now()).seconds in 0..120
        val matching = board.trips.filter { departureMatchesDay(it.departAt, date) }
        if (matching.isEmpty() && board.trips.isNotEmpty()) return@readSource null
        matching.map { trip -> Departure("سوبر جيت", trip.fromName.ifBlank { from }, trip.toName.ifBlank { to },
            clock(trip.departAt), null, trip.fareEgp?.takeIf { fresh && it.isFinite() && it > 0 },
            trip.seatsLeft?.takeIf { fresh && it >= 0 }, trip.bookingUrl ?: board.bookingUrl.orEmpty(),
            board.fetchedAt.atZone(cairoZone).toLocalDateTime().withNano(0).toString()) }
    }
    val buses = BusOperators.live().filter { it.descriptor.id != BusOperatorIds.SUPERJET }.map { provider -> readSource {
        val op = provider.descriptor
        val places = (repo.places(op.id) as? BusPlacesResult.Ok)?.places ?: return@readSource null
        val cities = mergeBusPlaces(mapOf(op.id to places))
        fun resolve(s: String): UnifiedBusPlace? {
            val matching = cities.filter { normaliseBusPlaceName(it.displayName) == normaliseBusPlaceName(s) ||
                it.nameEn?.equals(s, true) == true }
            return matching.singleOrNull() ?: matching.singleOrNull { it.isCity }
                ?: cities.firstOrNull { it.regionKey == normaliseBusPlaceName(s) }?.let {
                    UnifiedBusPlace(normaliseBusPlaceName(s), s, null, emptyMap())
                }
        }
        val a = resolve(from) ?: return@readSource emptyList<Departure>()
        val b = resolve(to) ?: return@readSource emptyList<Departure>()
        if (a.key == b.key) return@readSource emptyList<Departure>()
        val rows = mutableListOf<Departure>()
        var incomplete = false
        for ((origin, dest) in BusStationExpansion.pairs(a, b, op.id, places)) {
            val board = repo.board(op.id, origin, dest, date) as? BusBoardState.Live
            if (board == null) { incomplete = true; continue }
            for (trip in board.trips) {
                if (trip.originKind != BusTripOrigin.LIVE) continue
                if (!departureMatchesDay(trip.departAt, date)) { incomplete = true; continue }
                val direct = op.id == BusOperatorIds.GOBUS || op.id == BusOperatorIds.HIGHJET
                rows += Departure(op.nameAr, trip.fromName, trip.toName, clock(trip.departAt),
                    trip.durationMin?.takeIf { it > 0 },
                    trip.fareEgp?.takeIf { direct && it.isFinite() && it > 0 },
                    trip.seatsLeft?.takeIf { it >= 0 && java.time.Duration.between(board.readAt, java.time.Instant.now()).seconds in 0..120 }, board.bookUrl,
                    board.readAt.atZone(cairoZone).toLocalDateTime().withNano(0).toString(), trip = trip)
            }
        }
        if (incomplete && rows.isEmpty()) null else rows.distinct()
    } }
    val groups = listOf(rail.await(), superJet.await()) + buses.awaitAll()
    SearchResult(date, groups.filterNotNull().flatten(), groups.any { it == null })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnifiedDepartures(from: String, to: String, after: Int?) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    // The same repository the operator card reads: one source for the seat map, not a second one built for this screen.
    val repo = remember(ctx.applicationContext) { BusWiring.repository(ctx.applicationContext) }
    val scope = rememberCoroutineScope()
    val prefs = remember(ctx.applicationContext) { ctx.applicationContext.getSharedPreferences("transport_departures", Context.MODE_PRIVATE) }
    var selectedDay by remember { mutableStateOf(prefs.getInt("day_offset", 0).coerceIn(0, 2)) }
    var today by remember { mutableStateOf(LocalDate.now(cairoZone)) }
    LaunchedEffect(Unit) {
        while (true) {
            today = LocalDate.now(cairoZone)
            delay(1000L)
        }
    }
    val date = today.plusDays(selectedDay.toLong())
    val english = Strings.lang == "en"
    val dayNames = if (english) listOf("Today", "Tomorrow", "Day after tomorrow") else listOf("النهارده", "بكرة", "بعد بكرة")
    var order by remember { mutableStateOf(0) }
    Bold(dayNames[selectedDay] + " · " + date.toString(), 16)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        dayNames.forEachIndexed { index, title ->
            TChip(title, selectedDay == index) {
                if (selectedDay != index) {
                    selectedDay = index
                    prefs.edit().putInt("day_offset", index).apply()
                }
            }
        }
    }
    key(from, to, date, after) {
        var request by remember { mutableStateOf(1) }
        var busy by remember { mutableStateOf(true) }
        var result by remember { mutableStateOf<SearchResult?>(null) }
        var limit by remember { mutableStateOf(12) }
        LaunchedEffect(request) {
            busy = true
            result = null
            try {
                val response = withContext(Dispatchers.IO) { searchDay(ctx.applicationContext, from, to, date) }
                result = response.takeIf { it.date == date } ?: SearchResult(date, emptyList(), true)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { result = SearchResult(date, emptyList(), true) }
            finally { busy = false }
        }
        if (busy) Muted(label("بنراجع الرحلات…"))
        else SmallButton(if (english) "Refresh trips" else "حدّث الرحلات", onClick = {
            busy = true; result = null; limit = 12; request++
        })
        var now by remember { mutableStateOf(java.time.Instant.now()) }
        LaunchedEffect(result) {
            while (result != null) { now = java.time.Instant.now(); delay(1000L) }
        }
        result?.takeIf { it.date == date }?.let { data ->
            val options = listOf("أفضل", "أسرع", "أرخص", "أقرب قيام")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { i, title -> TChip(label(title), order == i) { order = i; limit = 12 } }
            }
            fun departure(r: Departure): Int {
                val parts = r.time.split(':')
                return if (parts.size == 2) parts[0].toInt() * 60 + parts[1].toInt() else Int.MAX_VALUE
            }
            val rows = remember(data, order, after) {
                data.rows.filter { after == null || departure(it) == Int.MAX_VALUE || departure(it) >= after }.sortedWith(
                    compareBy<Departure> { it.seats == 0 }.thenBy {
                        when (order) {
                            1 -> it.minutes?.toDouble() ?: Double.MAX_VALUE
                            2 -> it.price ?: Double.MAX_VALUE
                            3 -> departure(it).toDouble()
                            else -> if (it.seats != null && it.seats > 0) 0.0 else 1.0
                        }
                    }.thenBy { departure(it) }.thenBy { it.operator }
                )
            }
            if (data.partial) Muted(label("بعض المصادر مش متاحة دلوقتي"))
            if (rows.isEmpty()) {
                val message = if (data.partial) {
                    if (english) "No verified results for this day; some sources could not be checked." else "مفيش نتائج متحققة لليوم ده؛ بعض المصادر مش متاحة."
                } else {
                    if (english) "No direct trips found for this day with these filters." else "مفيش رحلات مباشرة لليوم ده بالاختيارات دي."
                }
                Muted(message)
            }
            rows.take(limit).forEach { row ->
                Inner {
                    Bold(row.operator + " · " + row.time.ifEmpty { "—" }, 14)
                    Body(row.origin + " " + routeArrow() + " " + row.destination)
                    Muted(row.minutes?.let { TransitServicesChrome.tr("{minutes} دقيقة", mapOf("minutes" to it)) } ?: label("المدة غير متاحة"))
                    Body(row.price?.let { TransitServicesChrome.tr("من {price} ج.م", mapOf("price" to java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString())) } ?: label("الأجرة غير متاحة"))
                    val stillFresh = runCatching { java.time.Duration.between(java.time.LocalDateTime.parse(row.readAt).atZone(cairoZone).toInstant(), now).seconds in 0..120 }.getOrDefault(false)
                    Muted(row.seats?.takeIf { stillFresh }?.let { TransitServicesChrome.tr("المقاعد المتاحة وقت القراءة {n}", mapOf("n" to it)) }
                        ?: label("المقاعد مش متاحة"))
                    if (stillFresh) row.trainClasses.forEach { cls ->
                        val name = if (english) cls.code else EnrStations.classAr(cls)
                        val price = cls.fareEgp?.takeIf { it.isFinite() && it > 0 }?.let {
                            java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() + if (english) " EGP" else " ج.م"
                        }
                        Body(listOfNotNull(name, price, if (cls.soldOutFlag) null else if (english) "${cls.seatsRemaining} seats" else "${cls.seatsRemaining} مقعد").joinToString(" · "))
                        cls.coachAvailableSeats?.takeIf { it.isNotEmpty() && it.sum() == cls.seatsRemaining }?.let { coaches ->
                            Muted((if (english) "Available seats per reported coach: " else "المقاعد المتاحة لكل عربة في الرد: ") + coaches.joinToString(" · "))
                        }
                    }
                    Muted(label("وقت القراءة") + " · " + row.readAt.replace('T', ' '))
                    if (row.link.startsWith("https://")) SmallButton(label("احجز أونلاين ↗"), onClick = {
                        runCatching { uri.openUri(row.link) }.onFailure {
                            android.widget.Toast.makeText(ctx, label("تعذر فتح الرابط"), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    })
                    // The trip behind the row, when the operator gave one: the same seat sheet and the same station
                    // directions the operator's own card offers, on the unified card too (main, 22 Dec).
                    row.trip?.let { trip ->
                        if (trip.operator == BusOperatorIds.GOBUS && trip.tripDataId != null) {
                            var seatsOpen by remember(trip.id) { mutableStateOf(false) }
                            var seatMap by remember(trip.id) { mutableStateOf<BusSeatMap?>(null) }
                            var seatBusy by remember(trip.id) { mutableStateOf(false) }
                            var seatFailed by remember(trip.id) { mutableStateOf(false) }
                            var seatNotice by remember(trip.id) { mutableStateOf<String?>(null) }
                            var seatRequest by remember(trip.id) { mutableStateOf(0) }
                            LaunchedEffect(seatsOpen, seatRequest) {
                                if (!seatsOpen) return@LaunchedEffect
                                seatBusy = true
                                seatFailed = false
                                val answer = withContext(Dispatchers.IO) { repo.seatMap(trip) }
                                seatMap = (answer as? BusSeatMapResult.Ok)?.map
                                seatFailed = answer !is BusSeatMapResult.Ok
                                seatBusy = false
                            }
                            SmallButton(
                                label(if (seatsOpen) "اخفي خريطة المقاعد" else "خريطة المقاعد"),
                                onClick = { seatsOpen = !seatsOpen },
                            )
                            if (seatsOpen) GoBusSeatSheet(
                                trip = trip,
                                companyNameAr = row.operator,
                                map = seatMap,
                                busy = seatBusy,
                                failed = seatFailed,
                                notice = seatNotice,
                                onRetry = { seatNotice = null; seatRequest++ },
                                onConfirm = { seats ->
                                    seatNotice = null
                                    // Read the map again before the handoff, exactly as the operator card does: the
                                    // seat named on the way to GoBus is one that was still free a moment ago.
                                    scope.launch {
                                        val answer = withContext(Dispatchers.IO) { repo.seatMap(trip) }
                                        val fresh = (answer as? BusSeatMapResult.Ok)?.map
                                        val gone = seats.firstOrNull { picked ->
                                            fresh?.seats?.firstOrNull { it.no == picked.no }?.selectable != true
                                        }
                                        when {
                                            fresh == null -> seatNotice = TransitServicesChrome.tr("مش قادر أتأكد من الكراسي دلوقتي — جرّب تاني.")
                                            gone == null -> {
                                                seatsOpen = false
                                                runCatching { uri.openUri(row.link) }.onFailure {
                                                    android.widget.Toast.makeText(ctx, label("تعذر فتح الرابط"), android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            else -> seatNotice = TransitServicesChrome.tr(
                                                "الكرسي {n} اتاخد وإحنا فاتحين — الشبكة اتحدّثت، اختار غيره.",
                                                mapOf("n" to gone.no),
                                            )
                                        }
                                    }
                                },
                                onDismiss = { seatsOpen = false },
                            )
                        }
                        if (trip.fromName.isNotBlank() && trip.fromName != "؟") {
                            SmallButton(label("اتجاه محطة القيام"), onClick = {
                                openPlaceDirections(ctx, trip.fromName, trip.fromLatitude, trip.fromLongitude)
                            })
                        }
                        if (trip.toName.isNotBlank() && trip.toName != "؟") {
                            SmallButton(label("اتجاه محطة النزول"), onClick = {
                                openPlaceDirections(ctx, trip.toName, trip.toLatitude, trip.toLongitude)
                            })
                        }
                    }
                }
            }
            if (rows.size > limit) SmallButton(label("عرض المزيد"), onClick = { limit += 12 })
        }
        // Every operator that has no public API is a row of its own, not a silence: the traveller sees the company
        // exists on this corridor and gets its own booking site (or the hotline) instead of a number nobody can read
        // (main, 22 Dec).
        Muted(label("شركات تانية على نفس الخط"))
        BusOperators.handoffs().forEach { provider ->
            val d = provider.descriptor
            Inner {
                Bold(d.nameAr, 14)
                d.handoffReasonAr?.takeIf { it.isNotBlank() }?.let { Muted(it) }
                val site = d.siteUrl
                if (!site.isNullOrBlank()) SmallButton(label("احجز عندها"), onClick = {
                    runCatching { uri.openUri(site) }.onFailure {
                        android.widget.Toast.makeText(ctx, label("تعذر فتح الرابط"), android.widget.Toast.LENGTH_SHORT).show()
                    }
                })
                d.dialNumber?.takeIf { it.isNotBlank() }?.let { number ->
                    SmallButton(TransitServicesChrome.tr("اتصل بـ {number}", mapOf("number" to number)), onClick = {
                        openUrl(ctx, "tel:$number")
                    })
                }
            }
        }
    }
}
