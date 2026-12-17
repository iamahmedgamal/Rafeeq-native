package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ServiceCatalog
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.services.ServiceSourceEntry
import eg.rafeeq.app.services.ServiceSourceMap
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * «كل المصادر» — the government-services section of web `SourcesPage.jsx`, line by line:
 * every service, the page that explains it and the day it was read, every document line
 * with the page that prints it, and every fee with where it was read. A missing page is
 * printed as missing, never filled with something plausible. This sheet is the only
 * place a citation is printed; service screens carry no source line of their own.
 */
private data class SourceRow(
    val service: GovernmentService,
    val entry: ServiceSourceEntry?,
    val note: String
) {
    val page get() = entry?.page
    val lines get() = entry?.lines ?: emptyList()
    val sourced: Boolean
        get() = lines.any { it.sources.isNotEmpty() } || service.fees.any { it.sourceUrl.isNotBlank() }
    fun haystack(): String = listOf(
        service.name,
        page?.let { ServiceSourceMap.hostOf(it.url) } ?: "",
        lines.joinToString(" ") { it.text },
        service.fees.joinToString(" ") { it.label + " " + it.sourceUrl },
        note
    ).joinToString(" ").lowercase()
}

/** Web `feeState.js` badges/lines: five-plus states, each its own truth; verdictText wins. */
/** Getter, not a frozen val: tr() must re-run after a language switch. */
private val FEE_STATES get() = mapOf(
    "current" to (HomeProfileChrome.tr("سعر منشور") to HomeProfileChrome.tr("السعر ده منشور على صفحة الجهة نفسها، ومفيش تاريخ مسجل عندنا نعرضه معاه.")),
    "stale_read" to (HomeProfileChrome.tr("آخر قراءة") to HomeProfileChrome.tr("مقروء من صفحة الجهة، والتاريخ مش مسجل عندنا، فمش بنقدر نقول إنه سعره النهارده.")),
    "archived" to (HomeProfileChrome.tr("نسخة محفوظة") to HomeProfileChrome.tr("الرقم من نسخة محفوظة من صفحة الجهة، مش من الصفحة الحية.")),
    "not_published" to (HomeProfileChrome.tr("الجهة مش ناشرة") to HomeProfileChrome.tr("فتحنا صفحة الجهة، ومفيش عليها رسم للبند ده.")),
    "unreadable" to (HomeProfileChrome.tr("الصفحة مش بتفتح") to HomeProfileChrome.tr("مش قادرين نقرا صفحة الجهة دلوقتي، فمفيش رقم نعرضه.")),
    "reported" to (HomeProfileChrome.tr("منقول من تقرير") to HomeProfileChrome.tr("السعر ده مش منشور على صفحة رسمية؛ جايبينه من تقرير بتاريخه.")),
    "undated" to (HomeProfileChrome.tr("صفحة بلا تاريخ") to HomeProfileChrome.tr("الأرقام دي من صفحة الجهة نفسها، والصفحة مش منزّلة تاريخ تحديث، فمش بنقدر نقول إنها سارية النهارده.")),
    "conflict" to (HomeProfileChrome.tr("مصادر مختلفة") to HomeProfileChrome.tr("فيه أكتر من رقم من مصادر مختلفة، وكل رقم معروض بتاريخه؛ مفيش رقم واحد نختاره.")),
    "unconfirmed" to (HomeProfileChrome.tr("مصدر واحد") to HomeProfileChrome.tr("الرقم ده من مصدر واحد ولسه ما اتأكدش من مصدر تاني."))
)

private fun feeState(fee: ServiceFee): Pair<String, String>? {
    val state = FEE_STATES[fee.state] ?: return null
    return if (fee.verdictText.isNotBlank()) state.first to fee.verdictText else state
}

@Composable
fun AllSourcesSheetBody(onClose: () -> Unit, openUrl: (String) -> Unit) {
    val context = LocalContext.current
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = pfInk(); val muted = pfMuted()
    val link = if (dark) p.mint else p.brand
    // Catalogue (558KB) + source map (263KB): parse on IO, never on Main.
    val rowsState by produceState<List<SourceRow>?>(initialValue = null, context) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val map = ServiceSourceMap.load(context.applicationContext)
            ServiceCatalog.load(context.applicationContext).map { service ->
                val entry = map[service.id]
                SourceRow(service, entry, service.sourceNote.ifBlank { entry?.screenKept ?: "" })
            }
        }
    }
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val rows = rowsState
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(16.dp), color = if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash.copy(alpha = 0.6f)) {
            Text(
                HomeProfileChrome.tr("كل مصدر وراء كل سطر، في مكان واحد."),
                Modifier.fillMaxWidth().padding(12.dp),
                fontSize = 12.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold,
                color = if (dark) p.mint else p.nile
            )
        }
        if (rows == null) {
            Text(HomeProfileChrome.tr("بنجهّز المصادر…"), fontSize = 12.sp, color = muted)
        } else {
            val bodyPages = rows.count { it.page != null && ServiceSourceMap.catalogueName(ServiceSourceMap.hostOf(it.page!!.url)).isEmpty() }
            val cataloguePages = rows.count { it.page != null && ServiceSourceMap.catalogueName(ServiceSourceMap.hostOf(it.page!!.url)).isNotEmpty() }
            val lineCount = rows.sumOf { it.lines.size }
            val feeCount = rows.sumOf { row -> row.service.fees.count { it.sourceUrl.isNotBlank() || it.sourceDate != null || feeState(it) != null } }
            Text(
                HomeProfileChrome.tr("الخدمات الحكومية: {bodyPages} خدمة ليها صفحة على موقع الجهة · {cataloguePages} صفحتها على بوابة أو دليل بس · {lineCount} سطر موثّق · {feeCount} رسم ليه صفحة أو تاريخ", mapOf("bodyPages" to (bodyPages), "cataloguePages" to (cataloguePages), "lineCount" to (lineCount), "feeCount" to (feeCount))),
                fontSize = 12.sp, lineHeight = 24.sp, color = muted
            )
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text(HomeProfileChrome.tr("دوّر على خدمة، موقع، أو سطر"), fontSize = 12.sp) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Text(HomeProfileChrome.tr("الرابط مش تأكيد إن الرسم ساري."), fontSize = 12.sp, color = muted)
            val term = query.trim().lowercase()
            val shown = if (term.isEmpty()) rows else rows.filter { it.haystack().contains(term) }
            if (shown.isEmpty()) Text(HomeProfileChrome.tr("مفيش حاجة بالبحث ده."), fontSize = 12.sp, color = muted)
            shown.forEach { row ->
                val expanded = expandedId == row.service.id
                Surface(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    border = BorderStroke(1.dp, pfLine())
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable { expandedId = if (expanded) null else row.service.id },
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(row.service.name, Modifier.weight(1f).padding(end = 8.dp), fontSize = 12.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = ink)
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                Text(
                                    row.page?.let { ServiceSourceMap.hostOf(it.url) } ?: HomeProfileChrome.tr("مفيش صفحة"),
                                    fontSize = 12.sp, color = muted
                                )
                                row.page?.let { page ->
                                    Text(
                                        if (ServiceSourceMap.isDate(page.readDate)) HomeProfileChrome.tr("اتقرأت ") + ServiceSourceMap.arDate(page.readDate) else HomeProfileChrome.tr("مفيش تاريخ قراءة"),
                                        fontSize = 12.sp, color = muted
                                    )
                                }
                            }
                        }
                        if (expanded) {
                            val page = row.page
                            if (page != null) {
                                val host = ServiceSourceMap.hostOf(page.url)
                                val catalogue = ServiceSourceMap.catalogueName(host)
                                Text(
                                    page.title.ifBlank { host },
                                    Modifier.clickable { openUrl(page.url) }.padding(vertical = 4.dp),
                                    fontSize = 12.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
                                    color = link, textDecoration = TextDecoration.Underline
                                )
                                Text(
                                    (if (catalogue.isNotEmpty()) "$catalogue ($host)" else host) + " · " +
                                        if (ServiceSourceMap.isDate(page.readDate)) HomeProfileChrome.tr("اتقرأت ") + ServiceSourceMap.arDate(page.readDate) else HomeProfileChrome.tr("مفيش تاريخ قراءة"),
                                    fontSize = 12.sp, color = muted
                                )
                            } else {
                                Text(
                                    if (row.sourced) HomeProfileChrome.tr("مفيش صفحة منشورة بتشرح الخدمة دي. كل رقم تحت معاه الصفحة اللي اتقرأ منها.")
                                    else HomeProfileChrome.tr("مفيش صفحة منشورة للخدمة دي، ومفيش مصدر تاني في السجل."),
                                    fontSize = 12.sp, lineHeight = 24.sp, color = muted
                                )
                            }
                            if (row.note.isNotBlank()) Text(row.note, fontSize = 12.sp, lineHeight = 24.sp, color = muted)
                            if (row.lines.isNotEmpty()) {
                                Text(HomeProfileChrome.tr("سطور الأوراق والصفحة اللي بتنشرها ({row_lines_size})", mapOf("row_lines_size" to (row.lines.size))), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
                                row.lines.forEach { line ->
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .background(if (dark) p.night else p.paper, RoundedCornerShape(8.dp))
                                            .padding(8.dp)
                                    ) {
                                        Text(line.text, fontSize = 12.sp, lineHeight = 24.sp, color = ink)
                                        if (line.sources.isNotEmpty()) {
                                            line.sources.forEach { src ->
                                                Text(
                                                    ServiceSourceMap.hostOf(src.url),
                                                    Modifier.clickable { openUrl(src.url) }.padding(vertical = 4.dp),
                                                    fontSize = 12.sp, color = link, textDecoration = TextDecoration.Underline
                                                )
                                            }
                                        } else {
                                            Text(HomeProfileChrome.tr("مفيش صفحة مسجلة للسطر ده"), fontSize = 12.sp, color = muted)
                                        }
                                    }
                                }
                            }
                            val fees = row.service.fees.filter { it.sourceUrl.isNotBlank() || it.sourceDate != null || feeState(it) != null }
                            if (fees.isNotEmpty()) {
                                Text(HomeProfileChrome.tr("الرسوم ومنين اتقرأت ({fees_size})", mapOf("fees_size" to (fees.size))), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
                                // One page, one sentence: a repeated state explanation prints once (web feeSources).
                                val said = mutableSetOf<String>()
                                fees.forEach { fee ->
                                    val state = feeState(fee)?.takeIf { (badge, line) ->
                                        said.add(listOf(fee.sourceUrl, badge, line).joinToString("|"))
                                    }
                                    Column {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(fee.label.ifBlank { HomeProfileChrome.tr("رسم") }, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
                                            if (fee.sourceUrl.isNotBlank()) Text(
                                                ServiceSourceMap.hostOf(fee.sourceUrl),
                                                Modifier.clickable { openUrl(fee.sourceUrl) }.padding(vertical = 2.dp),
                                                fontSize = 12.sp, color = link, textDecoration = TextDecoration.Underline
                                            ) else Text(HomeProfileChrome.tr("مفيش صفحة"), fontSize = 12.sp, color = muted)
                                            Text(
                                                fee.sourceDate?.takeIf { ServiceSourceMap.isDate(it) }
                                                    ?.let { HomeProfileChrome.tr("مُراجع ") + ServiceSourceMap.arDate(it) } ?: HomeProfileChrome.tr("مفيش تاريخ"),
                                                fontSize = 12.sp, color = muted
                                            )
                                        }
                                        state?.let { (badge, line) ->
                                            Text("$badge — $line", fontSize = 12.sp, lineHeight = 24.sp, color = muted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().background(p.brand, RoundedCornerShape(12.dp))
                .clickable(onClick = onClose).padding(vertical = 8.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) { Text(HomeProfileChrome.tr("رجوع لحسابي"), fontSize = 14.sp, color = androidx.compose.ui.graphics.Color.White) }
    }
}
