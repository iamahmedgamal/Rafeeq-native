package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.Catalog
import eg.rafeeq.app.transit.LocalLegPlanner
import eg.rafeeq.app.transit.PublicTransitLogic
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.T
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfField
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Optional, offline first/last-mile recorded lines. Exact place names are explicitly selected by the user.
 * Never silently equate a station and city/square, infer a transfer time, or promise a whole itinerary.
 */
@Composable
internal fun LocalAccessLegs() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            RfButtonSecondary(
                text = if (expanded) TransitServicesChrome.tr("اخفي مواصلات داخل المدينة")
                    else TransitServicesChrome.tr("مواصلات داخل المدينة — قبل وبعد السفر"),
                onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth(),
            )
            if (expanded) {
                LocalLegNote(TransitServicesChrome.tr("خطوط مسجلة من الدليل المحلي. اختار أسماء المواقف بالضبط؛ مفيش وقت تبديل أو وقت وصول مؤكد."))
                val ctx = LocalContext.current.applicationContext
                var loadAttempt by remember { mutableStateOf(0) }
                val state by produceState<Result<TransitRepo>?>(null, ctx, loadAttempt) {
                    value = null
                    value = withContext(Dispatchers.IO) {
                        try { Result.success(TransitRepo.load(ctx)) }
                        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (failure: Exception) { Result.failure(failure) }
                    }
                }
                val repo = state?.getOrNull()
                when {
                    state == null -> LocalLegNote(TransitServicesChrome.tr("بنجهّز دليل المواصلات المحلية…"))
                    repo == null -> {
                        LocalLegNote(TransitServicesChrome.tr("مقدرناش نقرأ دليل المواصلات المحلية."))
                        RfButtonSecondary(TransitServicesChrome.tr("جرّب تاني"), onClick = { loadAttempt++ })
                    }
                    else -> {
                        val rows = repo.publicBuses
                        val places = remember(repo) { PublicTransitLogic.finderPlaces(rows) }
                        LocalLegForm(TransitServicesChrome.tr("قبل السفر"), rows, places)
                        LocalLegForm(TransitServicesChrome.tr("بعد الوصول"), rows, places)
                        LocalLegNote(TransitServicesChrome.tr("المواعيد والسعر والمقاعد في نتائج السفر تخص الرحلة بين المحطات فقط، مش تكلفة أو مدة المشوار كله."))
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalLegNote(text: String) {
    Text(text, color = LocalRafeeq.current.mutedText, fontSize = RafeeqType.caption,
        lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
}

@Composable
private fun LocalLegForm(title: String, rows: List<eg.rafeeq.app.transit.JMap>, places: List<String>) {
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var submitted by remember { mutableStateOf<Pair<String, String>?>(null) }
    val result by produceState<List<LocalLegPlanner.Option>?>(null, submitted, rows) {
        val input = submitted
        value = null
        value = if (input != null) withContext(Dispatchers.Default) {
            LocalLegPlanner.options(rows, input.first, input.second)
        } else null
    }
    Text(title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold)
    LocalLegPlace(TransitServicesChrome.tr("منين؟"), from, places) { submitted = null; from = it }
    LocalLegPlace(TransitServicesChrome.tr("رايح فين؟"), to, places) { submitted = null; to = it }
    RfButtonSecondary(
        text = TransitServicesChrome.tr("اعرض الخطوط المحلية"),
        onClick = { submitted = Pair(from, to) },
        enabled = from.isNotBlank() && to.isNotBlank() && Catalog.searchKey(from) != Catalog.searchKey(to),
        modifier = Modifier.fillMaxWidth(),
    )
    if (submitted != null && result == null) {
        LocalLegNote(TransitServicesChrome.tr("بنبحث في الدليل المحلي…"))
    }
    result?.takeIf { submitted != null }?.let { options ->
        if (options.isEmpty()) {
            LocalLegNote(TransitServicesChrome.tr("مفيش مسار مسجل بالاسم والاتجاه ده. جرّب أقرب موقف معروف في الاختيارات."))
        } else options.forEach { choice ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (choice.legs.size == 1) TransitServicesChrome.tr("خط مباشر")
                    else TransitServicesChrome.tr("خطين — تبديل غير مؤكد"),
                    fontSize = RafeeqType.label, fontWeight = FontWeight.Bold,
                )
                choice.legs.forEach { leg ->
                    Text(
                        TransitServicesChrome.tr("خط {number}: {from} ← {to}",
                            mapOf("number" to T.strOr(leg.row["no"]), "from" to leg.board, "to" to leg.alight)),
                        fontSize = RafeeqType.body,
                    )
                    LocalLegNote(if (leg.row["currentOperationConfirmed"] == true)
                        TransitServicesChrome.tr("تشغيل مسجل في المصدر — مش تتبع حي")
                    else TransitServicesChrome.tr("التشغيل الحالي غير مؤكد"))
                    val source = T.strOr(leg.row["source"])
                    val date = T.strOr(leg.row["reviewedAt"]).ifBlank { T.strOr(leg.row["sourceDocumentDate"]) }
                    if (date.isNotBlank()) LocalLegNote(TransitServicesChrome.tr("تاريخ المصدر أو المراجعة: {date}", mapOf("date" to date)))
                    val uri = LocalUriHandler.current
                    if (source.startsWith("https://") || source.startsWith("http://")) {
                        RfButtonSecondary(TransitServicesChrome.tr("المصدر"), { runCatching { uri.openUri(source) }; Unit })
                    }
                }
                if (choice.legs.size > 1) LocalLegNote(TransitServicesChrome.tr("التبديل حسب اسم الموقف فقط؛ اتأكد من مكان النزول والمشي قبل ما تعتمد عليه."))
            }
        }
    }
}

@Composable
private fun LocalLegPlace(label: String, value: String, places: List<String>, change: (String) -> Unit) {
    RfField(value, change, label = label, modifier = Modifier.fillMaxWidth())
    val key = Catalog.searchKey(value)
    val matches = remember(places, key) {
        if (key.length < 2 || places.any { Catalog.searchKey(it) == key }) emptyList()
        else places.filter { Catalog.searchKey(it).startsWith(key) }.take(6)
    }
    matches.forEach { place ->
        Text(place, Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { change(place) }
            .padding(8.dp), fontSize = RafeeqType.body)
    }
}
