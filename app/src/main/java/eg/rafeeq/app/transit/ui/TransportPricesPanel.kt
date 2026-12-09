package eg.rafeeq.app.transit.ui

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import eg.rafeeq.app.transit.TransportPriceAssets
import eg.rafeeq.app.transit.TransportPriceSource
import eg.rafeeq.app.transit.TransportPrices
import eg.rafeeq.app.ui.kit.ErrorStateCompact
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
 * community card uses for its add form.
 */
@Composable
fun TransportPricesPanel(
    kind: String,
    source: TransportPriceSource? = null,
    initiallyOpen: Boolean = false,
    initialFrom: String = "",
    initialTo: String = ""
) {
    val ctx = LocalContext.current
    // The failure copy already said «جرّب تاني» with nothing to press, so the retry it promises is now real.
    var reload by remember { mutableStateOf(0) }
    val src = source ?: remember(ctx, reload) { TransportPriceAssets.load(ctx) }
    val index = remember(src, kind, reload) { runCatching { src.index() }.getOrNull() }
    if (index == null) {
        // No snapshot to date the panel with, so there is no dated summary to show: the failure stands alone, with its retry.
        RfCard { ErrorStateCompact(TransportPrices.INDEX_FAILED, onRetry = { reload++ }) }
        return
    }
    Border {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            RfDisclosure(TransportPrices.title(kind, index.travelDate), initiallyOpen = initiallyOpen) {
                TransportPricesBody(kind, index, src, initialFrom, initialTo)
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
    initialTo: String = ""
) {
    val mode = TransportPrices.modeOf(kind)
    var from by remember(mode, initialFrom) { mutableStateOf(initialFrom) }
    var to by remember(mode, initialTo) { mutableStateOf(initialTo) }
    var limit by remember(mode) { mutableStateOf(TransportPrices.PAGE) }
    val entry = index.origins(mode).firstOrNull { it.origin == from }
    var rowsReload by remember { mutableStateOf(0) }
    val loaded = remember(mode, from, source, rowsReload) {
        if (entry == null) null else runCatching { source.rows(mode, entry.file) }
    }
    TransportPricesView(
        kind, index, from, to,
        rows = loaded?.getOrNull(),
        rowsFailed = loaded?.isFailure == true,
        onRetry = { rowsReload++ },
        limit = limit,
        onFrom = { from = it; to = ""; limit = TransportPrices.PAGE },
        onTo = { to = it; limit = TransportPrices.PAGE },
        onMore = { limit += TransportPrices.PAGE }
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
    onMore: () -> Unit = {}
) {
    val mode = TransportPrices.modeOf(kind)
    val origins = index.origins(mode)
    val entry = origins.firstOrNull { it.origin == from }
    val shown = TransportPrices.shown(rows, to, mode)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Item 13 (2026-12-09): no source links on this panel — sources live only in «مصادر المعلومات».
        // The sample note (freshness warning) stays.
        Amber(TransportPrices.sampleNote(kind, index.travelDate, index.fetchedAt))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectField(
                origins.map { it.origin }, from, onFrom,
                { if (it.isEmpty()) TransportPrices.FROM else it }, Modifier.weight(1f)
            )
            // Legacy renders the destination picker disabled until an origin is picked; a disabled dropdown in this
            // kit would still open, so it appears once there is something to choose from.
            if (from.isNotEmpty()) SelectField(
                entry?.destinations ?: emptyList(), to, onTo,
                { if (it.isEmpty()) TransportPrices.TO else it }, Modifier.weight(1f)
            )
        }
        if (entry != null && rowsFailed) ErrorStateCompact(TransportPrices.ROWS_FAILED, onRetry)
        if (from.isNotEmpty() && to.isNotEmpty() && rows != null && shown.isEmpty()) Muted(TransportPrices.EMPTY)
        shown.take(limit).forEach { r -> TransportPriceRow(mode, r) }
        if (shown.size > limit) SmallButton(TransportPrices.more(shown.size - limit), onMore)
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
                        line, Modifier.fillMaxWidth(), fontSize = 12.sp, color = mutedColor(),
                        textAlign = TextAlign.End
                    )
                }
            }
            val priceLabel = RoutePrice.routePriceLabel(r)
            if (priceLabel.isNotEmpty()) {
                Amber(priceLabel)
                // Instinct 2026-12-09, answer 4: the SOURCE date under the price, plus our reading
                // date. The snapshot carries no operator-stated fare date, so the source date is
                // «غير مذكور» — never guessed. The read date is the row's own priceFetchedAt, the
                // same date the label above already states; the panel note repeats both dates too.
                Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy((r["priceFetchedAt"] as? String).orEmpty()))
            }
        }
    }
}
