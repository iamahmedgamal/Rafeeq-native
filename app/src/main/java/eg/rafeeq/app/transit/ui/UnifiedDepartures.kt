package eg.rafeeq.app.transit.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.bus.*
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.T
import eg.rafeeq.trains.EnrStations
import eg.rafeeq.trains.TrainsGraph
import eg.rafeeq.trains.TrainsUiState
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.ZoneId

private data class Departure(
    val operator: String, val origin: String, val destination: String, val time: String,
    val minutes: Int?, val price: Double?, val seats: Int?, val link: String, val readAt: String,
    val feeder: String? = null,
    /** The metro leg that reaches the station: its own minutes and its published fare, so a feeder row can show a
     *  total instead of an empty duration (main, 21 Dec). */
    val feederMinutes: Int? = null, val feederFare: Int? = null,
)
private data class SearchResult(val rows: List<Departure>, val partial: Boolean)
private val cairoZone = ZoneId.of("Africa/Cairo")
private fun label(key: String) = TransitServicesChrome.tr(key)
private fun clock(s: String?) = Regex("""(?<![0-9])(?:[01][0-9]|2[0-3]):[0-5][0-9]""")
    .find(s.orEmpty())?.value.orEmpty()

private fun CoroutineScope.readSource(block: suspend () -> List<Departure>?) = async {
    try { withTimeoutOrNull(20000L) { block() } }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { null }
}

private suspend fun searchDay(ctx: Context, catalog: TransitRepo, from: String, to: String, date: LocalDate) = coroutineScope {
    val rail = readSource {
        fun railStop(value: String) = EnrStations.findByName(value)?.takeIf {
            val key = EnrStations.normalise(value)
            key == EnrStations.normalise(it.ar) || value.equals(it.en, true) ||
                (value == "رمسيس" && it.code == "108")
        }
        val b = railStop(to) ?: return@readSource emptyList<Departure>()
        val direct = railStop(from)
        val station = catalog.metroStations.firstOrNull { T.strOr(it["name"]) == from }
        val access = if (direct == null && station != null && from != "الشهداء")
            catalog.data.solveMetroRoute(from, "الشهداء") else null
        val a = direct ?: if (access != null || from == "الشهداء")
            EnrStations.findByName("رمسيس")?.takeIf { it.code == "108" } ?: return@readSource emptyList<Departure>()
        else return@readSource emptyList<Departure>()
        val feeder = access?.let { leg ->
            (listOf(leg.from) + leg.interchanges.map { it.station } + leg.to).joinToString(" ← ")
        }
        if (a.id == b.id) return@readSource emptyList<Departure>()
        val state = TrainsGraph.repository(ctx).dayBoard(a, b, date)
        if (state is TrainsUiState.Empty) return@readSource emptyList<Departure>()
        val live = state as? TrainsUiState.Live ?: return@readSource null
        val board = live.board
        if (board.date != date || board.from.id != a.id || board.to.id != b.id) return@readSource null
        (board.onSale + board.timetableOnly).filter { it.date == date }.map { t ->
            val current = live.cachedNote == null && t.onSale && t in board.onSale
            // A feeder row used to blank the duration AND the fare, so the row said nothing about time at all.
            // The train's own minutes stay the train's; the metro leg's minutes and fare are carried beside them so
            // the row can show a total, and the line under it says which part is which.
            val trainMinutes = t.durationMin.takeIf { it > 0 }
            val trainFare = if (current) t.classes.filter { !it.soldOutFlag && it.seatsRemaining > 0 }
                .mapNotNull { it.fareEgp }.filter { it.isFinite() && it > 0 }.minOrNull() else null
            val feederMinutes = if (feeder != null) access?.minutes else null
            val feederFare = if (feeder != null) access?.fare else null
            Departure("ENR · " + t.number, a.ar, b.ar, clock(t.departIso),
                listOfNotNull(trainMinutes, feederMinutes).takeIf { it.isNotEmpty() }?.sum(),
                trainFare?.takeIf { feeder == null },
                t.totalSeats.takeIf { current && it >= 0 && t.classes.isNotEmpty() },
                "https://obs.enr.gov.eg/", board.readAt.atZone(cairoZone).toLocalDateTime().withNano(0).toString(),
                feeder, feederMinutes, feederFare)
        }
    }
    val repo = BusWiring.repository(ctx)
    val buses = BusOperators.live().map { provider -> readSource {
        val op = provider.descriptor
        val places = (repo.places(op.id) as? BusPlacesResult.Ok)?.places ?: return@readSource null
        val cities = mergeBusPlaces(mapOf(op.id to places))
        fun resolve(s: String): UnifiedBusPlace? {
            val matching = cities.filter { normaliseBusPlaceName(it.displayName) == normaliseBusPlaceName(s) ||
                it.nameEn?.equals(s, true) == true }
            return matching.singleOrNull() ?: matching.singleOrNull { it.isCity }
        }
        val a = resolve(from) ?: return@readSource emptyList<Departure>()
        val b = resolve(to) ?: return@readSource emptyList<Departure>()
        if (a.key == b.key) return@readSource emptyList<Departure>()
        val rows = mutableListOf<Departure>()
        var incomplete = false
        for ((origin, dest) in busPlacePairs(a, b, op.id)) {
            val board = repo.board(op.id, origin, dest, date) as? BusBoardState.Live
            if (board == null) { incomplete = true; continue }
            for (trip in board.trips) {
                if (trip.originKind != BusTripOrigin.LIVE) continue
                val direct = op.id == BusOperatorIds.GOBUS || op.id == BusOperatorIds.HIGHJET
                rows += Departure(op.nameAr, trip.fromName, trip.toName, clock(trip.departAt),
                    trip.durationMin?.takeIf { it > 0 },
                    trip.fareEgp?.takeIf { direct && it.isFinite() && it > 0 },
                    trip.seatsLeft?.takeIf { it >= 0 }, board.bookUrl,
                    board.readAt.atZone(cairoZone).toLocalDateTime().withNano(0).toString())
            }
        }
        if (incomplete && rows.isEmpty()) null else rows.distinct()
    } }
    val groups = listOf(rail.await()) + buses.awaitAll()
    SearchResult(groups.filterNotNull().flatten(), groups.any { it == null })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnifiedDepartures(catalog: TransitRepo, from: String, to: String, after: Int?) {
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
                result = withContext(Dispatchers.IO) { searchDay(ctx.applicationContext, catalog, from, to, date) }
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
                data.rows.filter { after == null || departure(it) >= after }.sortedWith(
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
                    row.feeder?.let {
                        Body(label("المترو") + " · " + it)
                        // The total above includes the metro leg; this line says which part is which instead of
                        // promising a number the row does not carry.
                        val parts = listOfNotNull(
                            row.feederMinutes?.let { m -> TransitServicesChrome.tr("{minutes} دقيقة بالمترو", mapOf("minutes" to m)) },
                            row.feederFare?.let { f -> TransitServicesChrome.tr("{price} ج.م للمترو", mapOf("price" to f)) },
                        )
                        Muted(
                            (if (parts.isEmpty()) label("بدّل في رمسيس.") else label("بدّل في رمسيس.") + " " + parts.joinToString(" · ")) +
                                " " + label("سعر القطار نفسه بيتأكد عند الشركة.")
                        )
                    }
                    Body(row.origin + " " + routeArrow() + " " + row.destination)
                    row.minutes?.let { Muted(TransitServicesChrome.tr("{minutes} دقيقة", mapOf("minutes" to it))) }
                    row.price?.let { Body(TransitServicesChrome.tr("من {price} ج.م", mapOf("price" to java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString()))) }
                    Muted(row.seats?.let { TransitServicesChrome.tr("المقاعد المتاحة وقت القراءة {n}", mapOf("n" to it)) }
                        ?: label("راجع التوافر عند الشركة"))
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
