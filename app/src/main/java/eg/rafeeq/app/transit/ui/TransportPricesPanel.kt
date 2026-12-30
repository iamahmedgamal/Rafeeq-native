package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.ui.theme.RafeeqType

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.transit.DateFormat
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.RoutePrice
import eg.rafeeq.app.transit.TransportPriceStore
import eg.rafeeq.app.transit.TransportPriceSource
import eg.rafeeq.app.transit.TransportPrices
import eg.rafeeq.app.transit.TransportPrices.cairoToday
import eg.rafeeq.app.ui.kit.ErrorStateCompact
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfDisclosure
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * Port of components/TransportPrices.jsx, mounted where legacy mounts it: the bottom of the trains tab (`kind=“train”`)
 * and of the intercity tab (`kind=“bus”`).
 *
 * The panel is a snapshot of one sampled travel day, so the day it covers is on the summary line itself, not only
 * inside a source disclosure: a user reading a price can see which day it was read without opening anything.
 *
 * `initiallyOpen`, `initialFrom` and `initialTo` are the render entry points (Paparazzi cannot tap), the same kind the
 * community card uses for its add form. `initialBusDate` is the same for the bus day picker: null means no day
 * picked, which is the first set, exactly like the live default.
 */
@Composable
fun TransportPricesPanel(
    kind: String,
    source: TransportPriceSource? = null,
    initiallyOpen: Boolean = false,
    initialFrom: String = "",
    initialTo: String = "",
    initialBusDate: String? = null
) {
    val ctx = LocalContext.current
    // The failure copy already said «جرّب تاني» with nothing to press, so the retry it promises is now real.
    var reload by remember { mutableStateOf(0) }
    val src = source ?: remember(ctx, reload) { TransportPriceStore.load(ctx) }
    // Production (no injected source): the index read/parse runs on IO via
    // produceState, never on Main at first entry. An injected source
    // (screenshot tests / fakes) stays synchronous so a shot renders the
    // panel itself, not a loading card. The reload pair keeps a retry
    // from showing the previous failure while it re-reads.
    val syncIndex = remember(src, kind, reload) {
        if (source == null) null else runCatching { src.index() }
    }
    val asyncIndexState by produceState<Pair<Int, Result<TransportPrices.Index>>?>(
        initialValue = null, src, kind, reload,
    ) {
        if (source == null) {
            value = reload to kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { src.index() }
            }
        }
    }
    val indexResult = if (source == null) {
        asyncIndexState?.takeIf { it.first == reload }?.second
    } else syncIndex
    if (indexResult == null) {
        RfCard { LoadingState(TransitServicesChrome.tr("بنجهّز الأسعار…")) }
        return
    }
    val index = indexResult.getOrNull()
    if (index == null) {
        // No snapshot to date the panel with, so there is no dated summary to show: the failure stands alone, with its retry.
        RfCard { ErrorStateCompact(TransitServicesChrome.tr(TransportPrices.INDEX_FAILED), onRetry = { reload++ }) }
        return
    }
    var selectedBusDate by rememberSaveable(kind, initialBusDate) { mutableStateOf(initialBusDate) }
    val dates = index.selectedDates(kind, selectedBusDate)
    Border {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
            // The title is dated by this kind's own set: the kept scalar pair is the first BUS set, so the trains
            // panel must never be labelled with it. `panelDatesFor` is that set, and for trains it prefers today when
            // the index publishes today complete — otherwise the two panels in one app showed two travel days.
            RfDisclosure(TransportPrices.title(kind, dates?.travelDate ?: selectedBusDate.orEmpty()), initiallyOpen = initiallyOpen) {
                TransportPricesBody(kind, index, src, initialFrom, initialTo, selectedBusDate, asyncRows = source == null,
                    onSelectedBusDate = { selectedBusDate = it })
            }
        }
    }
}

/** Holds the picked origin, destination and page size; the drawing below is stateless so a shot can render any state. */
@Composable
fun TransportPricesBody(
    kind: String,
    index: TransportPrices.Index,
    source: TransportPriceSource,
    initialFrom: String = "",
    initialTo: String = "",
    initialBusDate: String? = null,
    asyncRows: Boolean = false,
    onSelectedBusDate: ((String?) -> Unit)? = null,
) {
    val mode = TransportPrices.modeOf(kind)
    // The bus travel day. Null means no day picked, which is the first set — the index's own order, like React.
    var localBusDate by rememberSaveable(mode, initialBusDate) { mutableStateOf(initialBusDate) }
    val busDate = if (onSelectedBusDate != null) initialBusDate else localBusDate
    val origins = index.origins(mode, busDate)
    var from by remember(mode, initialFrom) { mutableStateOf(initialFrom) }
    var to by remember(mode, initialTo) { mutableStateOf(initialTo) }
    var limit by remember(mode) { mutableStateOf(TransportPrices.PAGE) }
    val entry = origins.firstOrNull { it.origin == from }
    var rowsReload by remember { mutableStateOf(0) }
    // Chunk read/parse (the train prices are the big asset) on IO in
    // production; injected sources stay synchronous for screenshot tests.
    // Keyed by chunk file so switching origin never shows the old rows
    // while the new chunk loads — it shows the view's empty/loading rows.
    val syncLoaded = remember(mode, busDate, from, source, rowsReload) {
        if (asyncRows || entry == null) null else runCatching { source.rows(mode, entry.file) }
    }
    val asyncLoadedState by key(mode, busDate, from, source, rowsReload, entry?.file) {
        produceState<Result<List<JMap>>?>(initialValue = null) {
            if (asyncRows && entry != null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { source.rows(mode, entry.file) }
                }
            }
        }
    }
    val loaded = if (asyncRows) asyncLoadedState else syncLoaded
    TransportPricesView(
        kind, index, from, to,
        rows = loaded?.getOrNull(),
        rowsFailed = loaded?.isFailure == true,
        onRetry = { rowsReload++ },
        limit = limit,
        onFrom = { from = it; to = ""; limit = TransportPrices.PAGE },
        onTo = { to = it; limit = TransportPrices.PAGE },
        onMore = { limit += TransportPrices.PAGE },
        busDate = busDate,
        // A new day has other origins, so the picked origin/destination cannot carry over.
        onBusDate = { if (onSelectedBusDate != null) onSelectedBusDate(it) else localBusDate = it; from = ""; to = ""; limit = TransportPrices.PAGE }
    )
}

/** The panel body: sources, the dated sample note, the two pickers, the rows and the page button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportPricesView(
    kind: String,
    index: TransportPrices.Index,
    from: String,
    to: String,
    rows: List<JMap>?,
    rowsFailed: Boolean = false,
    onRetry: () -> Unit = {},
    limit: Int = TransportPrices.PAGE,
    onFrom: (String) -> Unit = {},
    onTo: (String) -> Unit = {},
    onMore: () -> Unit = {},
    busDate: String? = null,
    onBusDate: (String?) -> Unit = {}
) {
    val mode = TransportPrices.modeOf(kind)
    val origins = index.origins(mode, busDate)
    val entry = origins.firstOrNull { it.origin == from }
    val shown = TransportPrices.shown(rows, to, mode)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Item 13 (2026-12-09): no source links on this panel — sources live only in «مصادر المعلومات».
        // The sample note (freshness warning) stays.
        // Dated by this kind's own set, so a set read across two days prints its range, never one day.
        val dates = index.selectedDates(kind, busDate)
        if (dates != null) Amber(TransportPrices.sampleNote(kind, dates))
        // The publisher's own read stamp, warned about exactly as the site warns (main, 23 Dec): the app reads the
        // live index, so a person here must see what a person on the site sees. Silent when the index carries no
        // usable stamp - no warning and no claim that the numbers are fresh - and the line appears only past 26
        // hours, with the hours rounded down.
        TransportPrices.staleHours(System.currentTimeMillis(), index.readFinishedAtMs)?.let { hours ->
            Amber(
                TransitServicesChrome.tr(
                    "آخر مرة قرينا الأسعار دي كانت من {hours} ساعة، يعني الأرقام مش من النهارده. راجعها قبل ما تعتمد عليها.",
                    mapOf("hours" to hours),
                )
            )
        }
        // The bus day picker. Null (nothing picked) is the first set; trains carry one set, so they get no picker.
        val busDates = index.busDates()
        if (mode == "bus" && (busDates.size > 1 || (dates == null && busDates.isNotEmpty()))) {
            SelectField(
                busDates, dates?.travelDate ?: busDate.orEmpty(), { onBusDate(it) },
                { if (it.isEmpty()) TransitServicesChrome.tr("يوم السفر") else DateFormat.dmy(it) }, Modifier.fillMaxWidth()
            )
        }
        // The publisher's own `running` state, said in the app the way the site says it (main, 20 Dec): today's day
        // when it is not marked complete. Today's trips that already ran are off sale, so the numbers are lower than
        // the day will end up - without this line the drop reads as missing data.
        if (dates == null) {
            eg.rafeeq.app.ui.kit.EmptyState(TransitServicesChrome.tr("مفيش أسعار محفوظة لليوم ده."), TransitServicesChrome.tr("اختار اليوم"), art = eg.rafeeq.app.ui.kit.EmptyArt.ROUTE)
            return@Column
        }
        val shownDay = dates.travelDate
        // A past day says it is a past day (main, 22 Dec, wording by muse): the stored scalar used to hide this by
        // calling yesterday "today" until the 02:30 read landed. The date is the one actually on screen, and a person
        // in a hurry reading the numbers is told, in a line, that today's data has not arrived - not left to infer it
        // from a date they did not read.
        val cairoToday = index.cairoToday()
        if (shownDay.isNotEmpty() && shownDay < cairoToday) {
            Muted(
                TransitServicesChrome.tr(
                    "دي بيانات {date}، وبيانات النهاردة لسه موصلتش",
                    mapOf("date" to DateFormat.dmy(shownDay)),
                )
            )
        }
        // The day on screen is one the publisher has not finished reading (main, 25 Dec): the web says so in red,
        // and Ahmed's rule is that incomplete data never reads as the whole day. It sits beside the past-day line
        // and the partial-newest line rather than replacing either - they explain different things, and a day can
        // be both behind and unfinished. A day the file marks complete says nothing here.
        val shownComplete = if (mode == "train") {
            index.trainSets.firstOrNull { it.date == shownDay }?.complete
        } else {
            index.busSets.firstOrNull { it.date == shownDay }?.complete
        }
        if (shownDay.isNotEmpty() && shownComplete != true) {
            Muted(
                TransitServicesChrome.tr(
                    "داتا يوم {date} لسه ناقصة — مش كل الرحلات اتقرت",
                    mapOf("date" to DateFormat.dmy(shownDay)),
                )
            )
        }
        // The newest published day is partial and the section opened on an earlier whole one (main, 25 Dec): say
        // both days in one line, so nobody reads a 670-row day as if it were the 1424-row one it is not.
        index.partialNewestBus?.let { (newest, shown) ->
            Muted(
                TransitServicesChrome.tr(
                    "بيانات {new} لسه بتكمل — المعروض دلوقتي: {shown}",
                    mapOf("new" to DateFormat.dmy(newest), "shown" to DateFormat.dmy(shown)),
                )
            )
        }
        if (mode == "bus" && index.busDayRunning(shownDay)) {
            Muted(TransitServicesChrome.tr("رحلات النهاردة اللي قامت خلاص مش معروضة للبيع، فالأرقام بتقل مع ساعات اليوم."))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectField(
                origins.map { it.origin }, from, onFrom,
                { if (it.isEmpty()) TransitServicesChrome.tr(TransportPrices.FROM) else TransitServicesChrome.tr(it) }, Modifier.weight(1f)
            )
            // Legacy renders the destination picker disabled until an origin is picked; a disabled dropdown in this
            // kit would still open, so it appears once there is something to choose from.
            // The new index carries no per-origin destinations, so the list is derived from the loaded rows.
            if (from.isNotEmpty()) SelectField(
                TransportPrices.destinations(rows), to, onTo,
                { if (it.isEmpty()) TransitServicesChrome.tr(TransportPrices.TO) else TransitServicesChrome.tr(it) }, Modifier.weight(1f)
            )
        }
        if (entry != null && rowsFailed) ErrorStateCompact(TransitServicesChrome.tr(TransportPrices.ROWS_FAILED), onRetry)
        else if (entry != null && rows == null) LoadingState(TransitServicesChrome.tr("جارٍ تحميل أسعار الخط…"), skeletons = false)
        if (from.isNotEmpty() && to.isNotEmpty() && rows != null && shown.isEmpty()) Muted(TransitServicesChrome.tr(TransportPrices.EMPTY))
        shown.take(limit).forEach { r -> TransportPriceRow(mode, r) }
        if (shown.size > limit) SmallButton(TransitServicesChrome.tr("اعرض أكتر ({n})", mapOf("n" to (shown.size - limit))), onMore)
    }
}

@Composable
private fun TransportPriceRow(mode: String, r: JMap) {
    Border {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Bold(TransportPrices.headLine(mode, r), 12)
            Muted(TransportPrices.routeLine(mode, r))
            TransportPrices.stationEnLine(mode, r)?.let { line ->
                // The operator publishes these names in English only; legacy pins the line to ltr so the arrow reads.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        line, Modifier.fillMaxWidth(), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = mutedColor(),
                        textAlign = TextAlign.End
                    )
                }
            }
            val priceLabel = RoutePrice.routePriceLabel(r)
            // No seat number here at all (Ahmed, 22 Dec: «عايز كل حاجة لايف وقت البحث… مفيش حاجة اسمها رقم القراءة»).
            // These rows come from the nightly bundle, so a count would be yesterday's answer to today's question -
            // the very number that sent him to an operator site with no seats. The price stays; the seats are the
            // booking button's business.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (priceLabel.isNotEmpty()) Amber(priceLabel, Modifier.weight(1f, fill = false))
            }
        }
    }
}
