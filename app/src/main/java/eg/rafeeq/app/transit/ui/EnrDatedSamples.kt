package eg.rafeeq.app.transit.ui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    fun label(k: String) = k.split("->").joinToString(" ← ") { T.strOr(stations[it]).ifEmpty { it } }
    val rows = (groups[selected] ?: emptyList()).filter { row ->
        search.isEmpty() || Catalog.searchKey((listOf(row["no"]) + T.jrows(row["fares"]).map { it.getOrNull(0) }).joinToString(" ") { T.str(it) }).contains(Catalog.searchKey(search))
    }
    val uri = LocalUriHandler.current
    RfCard {
        Bold("مواعيد وأسعار بعينات مؤرخة من الحجز الرسمي", 16)
        Body("نتائج بحث مسجلة للتاريخين دول بس — مش سعر حالي ولا تأكيد مقاعد. الأسعار بالجنيه لاتجاه واحد.")
        Bold("تاريخ الرحلة في العينة", 12)
        SelectField(dates, date, { date = it; visible = 15 }, { DateFormat.dmy(it) }, Modifier.semantics { contentDescription = "تاريخ عينة القطار" })
        Bold("اتجاه الرحلة", 12)
        SelectField(routes, selected, { route = it; visible = 15 }, { label(it) }, Modifier.semantics { contentDescription = "اتجاه عينة القطار" })
        SearchField(search, { search = it; visible = 15 }, "رقم القطار أو كود الدرجة، مثل 965 أو AC 2", Modifier.semantics { contentDescription = "رقم القطار أو كود الدرجة في العينة" })
        Muted("عرض ${minOf(visible, rows.size)} من ${rows.size} نتيجة لهذا الاتجاه والتاريخ.")
        if (rows.isEmpty()) Amber("مفيش تطابق في العينة دي. ده مش دليل إن القطار مش بيشتغل، راجع الحجز لتاريخ سفرك.")
        rows.take(visible).forEach { row -> Inner {
            Bold("قطار ${row.s("no")} · ${label(selected)}", 12)
            val dep = row.s("dep"); val arr = row.s("arr")
            if (dep.length >= 16) Body("قيام ${dep.substring(11, 16)} يوم ${DateFormat.dmy(dep.substring(0, 10))}")
            if (arr.length >= 16) Body("وصول ${arr.substring(11, 16)} يوم ${DateFormat.dmy(arr.substring(0, 10))}")
            Bold(T.jrows(row["fares"]).filter { it.size >= 2 }.joinToString(" · ") { "${T.str(it[0])}: ${money(it[1])} ج.م" }, 12)
            val cand = stopLists["${row.s("no")}|$selected"]
            if (cand != null && cand["fromDate"] == row["dep"]) {
                var open by remember(dep, selected) { mutableStateOf(false) }
                SmallButton(if (open) "المحطات المقروءة لنفس الاتجاه والتاريخ ▲" else "المحطات المقروءة لنفس الاتجاه والتاريخ ▼", { open = !open })
                if (open) { Body(T.jlist(cand["route"]).joinToString(" → ") { T.str(it) })
                    Muted("الأسماء زي المصدر. مفيش مواعيد وصول وقيام لكل محطة في القراءة دي. «UPPER EGYPT» اسم مصدر، ومش هنحوّله لموقع تخميني.") }
            }
        } }
        if (visible < rows.size) SmallButton("عرض نتائج أكتر من العينة (${rows.size - visible})", { visible += 15 }, filled = true)
        SmallButton("راجع التاريخ والدرجة والسعر النهائي في موقع الحجز الرسمي", { uri.openUri(ev.s("source")) })
    }
}
