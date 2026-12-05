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
    @Suppress("UNCHECKED_CAST") val ev = repo.extra["ENR_DATED_READS"] as JMap
    @Suppress("UNCHECKED_CAST") val datesMap = ev["dates"] as Map<String, Map<String, List<JMap>>>
    @Suppress("UNCHECKED_CAST") val stations = ev["stations"] as JMap
    @Suppress("UNCHECKED_CAST") val stopLists = ev["stopLists23"] as? Map<String, JMap> ?: emptyMap()
    val dates = datesMap.keys.toList()
    var date by remember { mutableStateOf(dates.first()) }; var route by remember { mutableStateOf("CAIRO->ALEXANDRIA") }
    var search by remember { mutableStateOf("") }; var visible by remember { mutableStateOf(15) }
    val groups = datesMap.getValue(date); val routes = groups.keys.toList()
    val selected = if (groups.containsKey(route)) route else routes.first()
    fun label(k: String) = k.split("->").joinToString(" ← ") { T.strOr(stations[it]).ifEmpty { it } }
    val rows = groups.getValue(selected).filter { row ->
        search.isEmpty() || Catalog.searchKey((listOf(row["no"]) + (row["fares"] as List<List<Any?>>).map { it[0] }).joinToString(" ") { T.str(it) }).contains(Catalog.searchKey(search))
    }
    val uri = LocalUriHandler.current
    RfCard {
        Bold("مواعيد وأسعار بعينات مؤرخة من الحجز الرسمي", 16)
        Body("اتقرت ${DateFormat.dmy(ev.s("readOn"))} لرحلات بالتاريخين الموجودين هنا فقط. دي نتائج بحث مسجلة، مش جدول دائم أو سعر حالي أو تأكيد مقاعد. اختلاف النتائج بين يومين أو غياب رقم مش دليل إن خدمة اتلغت. كل الأسعار بالجنيه، لاتجاه واحد وبدون الخدمات الإضافية.")
        Bold("تاريخ الرحلة في العينة", 12)
        SelectField(dates, date, { date = it; visible = 15 }, { DateFormat.dmy(it) }, Modifier.semantics { contentDescription = "تاريخ عينة القطار" })
        Bold("اتجاه الرحلة", 12)
        SelectField(routes, selected, { route = it; visible = 15 }, { label(it) }, Modifier.semantics { contentDescription = "اتجاه عينة القطار" })
        SearchField(search, { search = it; visible = 15 }, "رقم القطار أو كود الدرجة، مثل 965 أو AC 2", Modifier.semantics { contentDescription = "رقم القطار أو كود الدرجة في العينة" })
        Muted("عرض ${minOf(visible, rows.size)} من ${rows.size} نتيجة مسجلة لهذا الاتجاه والتاريخ. رموز الدرجات كما يعرضها المصدر.")
        if (rows.isEmpty()) Amber("مفيش تطابق في العينة دي. ده مش دليل إن القطار مش بيشتغل، راجع الحجز لتاريخ سفرك.")
        rows.take(visible).forEach { row -> Inner {
            Bold("قطار ${row.s("no")} · ${label(selected)}", 12)
            val dep = row.s("dep"); val arr = row.s("arr")
            Body("قيام ${dep.substring(11, 16)} يوم ${DateFormat.dmy(dep.substring(0, 10))}")
            Body("وصول ${arr.substring(11, 16)} يوم ${DateFormat.dmy(arr.substring(0, 10))}")
            @Suppress("UNCHECKED_CAST") Bold((row["fares"] as List<List<Any?>>).joinToString(" · ") { "${T.str(it[0])}: ${money(it[1])} ج.م" }, 12)
            val cand = stopLists["${row.s("no")}|$selected"]
            if (cand != null && cand["fromDate"] == row["dep"]) {
                var open by remember(dep, selected) { mutableStateOf(false) }
                SmallButton(if (open) "المحطات المقروءة لنفس الاتجاه والتاريخ ▲" else "المحطات المقروءة لنفس الاتجاه والتاريخ ▼", { open = !open })
                if (open) { @Suppress("UNCHECKED_CAST") Body((cand["route"] as List<Any?>).joinToString(" → ") { T.str(it) })
                    Muted("الأسماء زي المصدر. مفيش مواعيد وصول وقيام لكل محطة في القراءة دي. «UPPER EGYPT» اسم مصدر، ومش هنحوّله لموقع تخميني.") }
            }
        } }
        if (visible < rows.size) SmallButton("عرض نتائج أكتر من العينة (${rows.size - visible})", { visible += 15 }, filled = true)
        SmallButton("راجع التاريخ والدرجة والسعر النهائي في موقع الحجز الرسمي", { uri.openUri(ev.s("source")) })
    }
}
