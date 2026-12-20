package eg.rafeeq.app.transit.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.bus.*
import eg.rafeeq.trains.EnrStations
import eg.rafeeq.trains.TrainsGraph
import eg.rafeeq.trains.TrainsUiState
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.ZoneId

private data class Departure(
    val operator: String, val origin: String, val destination: String, val time: String,
    val minutes: Int?, val price: Double?, val seats: Int?, val link: String, val readAt: String,
)
private data class SearchResult(val rows: List<Departure>, val partial: Boolean)
private val cairoZone = ZoneId.of("Africa/Cairo")
private fun label(key: String) = TransitServicesChrome.tr(key)
private fun clock(s: String?) = Regex("""(?<![0-9])(?:[01][0-9]|2[0-3]):[0-5][0-9]""")
    .find(s.orEmpty())?.value.orEmpty()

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
                "https://obs.enr.gov.eg/", board.readAt.atZone(cairoZone).toLocalDateTime().withNano(0).toString())
        }
    }
    val repo = BusWiring.repository(ctx)
    val superJet = readSource(60_000L) {
        val board = superJetBoard.board(BusOperatorIds.SUPERJET, from, to, date)
        if (board.freshness != eg.rafeeq.app.transit.liveseats.LiveFreshness.LIVE) return@readSource null
        val fresh = java.time.Duration.between(board.fetchedAt, java.time.Instant.now()).seconds in 0..120
        board.trips.map { trip -> Departure("سوبر جيت", trip.fromName.ifBlank { from }, trip.toName.ifBlank { to },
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
                val direct = op.id == BusOperatorIds.GOBUS || op.id == BusOperatorIds.HIGHJET
                rows += Departure(op.nameAr, trip.fromName, trip.toName, clock(trip.departAt),
                    trip.durationMin?.takeIf { it > 0 },
                    trip.fareEgp?.takeIf { direct && it.isFinite() && it > 0 },
                    trip.seatsLeft?.takeIf { it >= 0 && java.time.Duration.between(board.readAt, java.time.Instant.now()).seconds in 0..120 }, board.bookUrl,
                    board.readAt.atZone(cairoZone).toLocalDateTime().withNano(0).toString())
            }
        }
        if (incomplete && rows.isEmpty()) null else rows.distinct()
    } }
    val groups = listOf(rail.await(), superJet.await()) + buses.awaitAll()
    SearchResult(groups.filterNotNull().flatten(), groups.any { it == null })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnifiedDepartures(from: String, to: String, after: Int?) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    var day by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalDate.now(cairoZone).toString()) }
    val date = LocalDate.parse(day)
    var order by remember { mutableStateOf(0) }
    key(from, to, day, after) {
        var request by remember { mutableStateOf(0) }
        var busy by remember { mutableStateOf(false) }
        var result by remember { mutableStateOf<SearchResult?>(null) }
        var limit by remember { mutableStateOf(12) }
        LaunchedEffect(request) {
            if (request == 0) return@LaunchedEffect
            try {
                result = withContext(Dispatchers.IO) { searchDay(ctx.applicationContext, from, to, date) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { result = SearchResult(emptyList(), true) }
            finally { busy = false }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton(day, onClick = {
                android.app.DatePickerDialog(ctx, { _, y, m, d -> day = LocalDate.of(y, m + 1, d).toString() },
                    date.year, date.monthValue - 1, date.dayOfMonth).apply {
                    datePicker.minDate = System.currentTimeMillis() - 1000
                }.show()
            })
            if (busy) Muted(label("بنراجع الرحلات…"))
            else SmallButton(label("بحث"), onClick = {
                if (date >= LocalDate.now(cairoZone)) {
                    busy = true; result = null; limit = 12; request++
                } else day = LocalDate.now(cairoZone).toString()
            })
        }
        var now by remember { mutableStateOf(java.time.Instant.now()) }
        LaunchedEffect(result) {
            while (result != null) { now = java.time.Instant.now(); delay(1000L) }
        }
        result?.let { data ->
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
            if (rows.isEmpty()) Muted(label("مفيش نتائج مباشرة للتاريخ ده. راجع الشركة."))
            rows.take(limit).forEach { row ->
                Inner {
                    Bold(row.operator + " · " + row.time.ifEmpty { "—" }, 14)
                    Body(row.origin + " " + routeArrow() + " " + row.destination)
                    Muted(row.minutes?.let { TransitServicesChrome.tr("{minutes} دقيقة", mapOf("minutes" to it)) } ?: label("المدة غير متاحة"))
                    Body(row.price?.let { TransitServicesChrome.tr("من {price} ج.م", mapOf("price" to java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString())) } ?: label("الأجرة غير متاحة"))
                    val stillFresh = runCatching { java.time.Duration.between(java.time.LocalDateTime.parse(row.readAt).atZone(cairoZone).toInstant(), now).seconds in 0..120 }.getOrDefault(false)
                    Muted(row.seats?.takeIf { stillFresh }?.let { TransitServicesChrome.tr("المقاعد المتاحة وقت القراءة {n}", mapOf("n" to it)) }
                        ?: label("المقاعد مش متاحة"))
                    Muted(label("وقت القراءة") + " · " + row.readAt.replace('T', ' '))
                    if (row.link.startsWith("https://")) SmallButton(label("موقع الشركة والحجز"), onClick = {
                        runCatching { uri.openUri(row.link) }.onFailure {
                            android.widget.Toast.makeText(ctx, label("تعذر فتح الرابط"), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    })
                }
            }
            if (rows.size > limit) SmallButton(label("عرض المزيد"), onClick = { limit += 12 })
            Bold(label("دليل المسارات المسجّلة"), 14)
        }
    }
}
