package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard

private fun JMap.s(k: String) = T.strOr(this[k])
private fun money(v: Any?) = java.text.DecimalFormat("#,##0.###", java.text.DecimalFormatSymbols(java.util.Locale.ENGLISH)).format(T.number(v))

/** Port of EnrDatedSamples.jsx (dated ENR observations). */
@Composable fun EnrDatedSamples(repo: TransitRepo) {
    val ev = T.jmap(repo.extra["ENR_DATED_READS"])
    val datesMap: Map<String, Map<String, List<JMap>>> = T.jmap(ev["dates"]).mapValues { (_, v) ->
        T.jmap(v).mapValues { (_, rows) -> T.jmaps(rows) }
    }
    val stations = T.jmap(ev["stations"])
    val stopLists: Map<String, JMap> = T.jmap(ev["stopLists23"]).mapValues { (_, v) -> T.jmap(v) }
    val dates = datesMap.keys.toList()
    if (dates.isEmpty()) return
    var date by remember { mutableStateOf(dates.first()) }; var route by remember { mutableStateOf("CAIRO->ALEXANDRIA") }
    var search by remember { mutableStateOf("") }; var visible by remember { mutableStateOf(15) }
    val groups = datesMap[date] ?: datesMap.values.first(); val routes = groups.keys.toList()
    if (routes.isEmpty()) return
    val selected = if (groups.containsKey(route)) route else routes.first()
    val arrow = routeArrow()
    fun label(k: String) = k.split("->").joinToString(" " + arrow + " ") { TransitServicesChrome.tr(T.strOr(stations[it]).ifEmpty { it }) }
    val rows = (groups[selected] ?: emptyList()).filter { row ->
        search.isEmpty() || Catalog.searchKey((listOf(row["no"]) + T.jrows(row["fares"]).map { it.getOrNull(0) }).joinToString(" ") { T.str(it) }).contains(Catalog.searchKey(search))
    }
    val uri = LocalUriHandler.current
    RfCard {
        Bold(TransitServicesChrome.tr("مواعيد وأسعار بعينات مؤرخة من الحجز الرسمي"), 16)
        // The two pickers share one row, each over its own label: stacked, with a paragraph
        // between them and the rows, the first result row landed under the fold on a 390dp
        // phone (Muse, 2026-12-19: «نتيجة القطارات مدفونة تحت الطية»). Same controls, same
        // words, one row instead of two blocks — and the explanation moves under the results.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Bold(TransitServicesChrome.tr("تاريخ الرحلة في العينة"), 12)
                SelectField(dates, date, { date = it; visible = 15 }, { DateFormat.dmy(it) }, Modifier.semantics { contentDescription = TransitServicesChrome.tr("تاريخ عينة القطار") })
            }
            Column(Modifier.weight(1f)) {
                Bold(TransitServicesChrome.tr("اتجاه الرحلة"), 12)
                SelectField(routes, selected, { route = it; visible = 15 }, { label(it) }, Modifier.semantics { contentDescription = TransitServicesChrome.tr("اتجاه عينة القطار") })
            }
        }
        SearchField(search, { search = it; visible = 15 }, TransitServicesChrome.tr("رقم القطار أو كود الدرجة، مثل 965 أو AC 2"), Modifier.semantics { contentDescription = TransitServicesChrome.tr("رقم القطار أو كود الدرجة في العينة") })
        Muted(TransitServicesChrome.tr("عرض {shown} من {total} نتيجة لهذا الاتجاه والتاريخ.", mapOf("shown" to (minOf(visible, rows.size)), "total" to (rows.size))))
        if (rows.isEmpty()) Amber(TransitServicesChrome.tr("مفيش تطابق في العينة دي. ده مش دليل إن القطار مش بيشتغل، راجع الحجز لتاريخ سفرك."))
        rows.take(visible).forEach { row -> key(row.s("no") + row.s("dep")) { Inner {
            Bold(TransitServicesChrome.tr("قطار {no} · {label}", mapOf("no" to row.s("no"), "label" to label(selected))), 12)
            val dep = row.s("dep"); val arr = row.s("arr")
            if (dep.length >= 16) Body(TransitServicesChrome.tr("قيام {time} يوم {date}", mapOf("time" to (dep.substring(11, 16)), "date" to (DateFormat.dmy(dep.substring(0, 10))))))
            if (arr.length >= 16) Body(TransitServicesChrome.tr("وصول {time} يوم {date}", mapOf("time" to (arr.substring(11, 16)), "date" to (DateFormat.dmy(arr.substring(0, 10))))))
            Bold(T.jrows(row["fares"]).filter { it.size >= 2 }.joinToString(" · ") { TransitServicesChrome.tr("{label}: {price} ج.م", mapOf("label" to (T.str(it[0])), "price" to (money(it[1])))) }, 12)
            val cand = stopLists["${row.s("no")}|$selected"]
            if (cand != null && cand["fromDate"] == row["dep"]) {
                var open by remember(dep, selected) { mutableStateOf(false) }
                SmallButton(if (open) TransitServicesChrome.tr("المحطات المقروءة لنفس الاتجاه والتاريخ ▲") else TransitServicesChrome.tr("المحطات المقروءة لنفس الاتجاه والتاريخ ▼"), { open = !open })
                if (open) { Body(T.jlist(cand["route"]).joinToString(" → ") { T.str(it) })
                    Muted(TransitServicesChrome.tr("الأسماء زي المصدر. مفيش مواعيد وصول وقيام لكل محطة في القراءة دي. «UPPER EGYPT» اسم مصدر، ومش هنحوّله لموقع تخميني.")) }
            }
        } } }
        Body(TransitServicesChrome.tr("نتائج بحث مسجلة للتاريخين دول بس — مش سعر حالي ولا تأكيد مقاعد. الأسعار بالجنيه لاتجاه واحد."))
        if (visible < rows.size) SmallButton(TransitServicesChrome.tr("عرض نتائج أكتر من العينة ({n})", mapOf("n" to (rows.size - visible))), { visible += 15 }, filled = true)
        if (ev.s("source").startsWith("https://")) SmallButton(TransitServicesChrome.tr("راجع التاريخ والدرجة والسعر النهائي في موقع الحجز الرسمي"), { runCatching { uri.openUri(ev.s("source")) } })
    }
}
