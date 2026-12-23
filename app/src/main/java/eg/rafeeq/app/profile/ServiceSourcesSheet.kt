package eg.rafeeq.app.profile

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ServiceCatalog
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.services.ServiceSourceEntry
import eg.rafeeq.app.services.ServiceSourceMap
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius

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


/** Bidi-isolate a Latin host/URL inside Arabic text so punctuation never jumps sides. */
private fun isolate(text: String): String = "\u2066" + text + "\u2069"

@Composable
private fun SourceLink(text: String, url: String, color: androidx.compose.ui.graphics.Color, openUrl: (String) -> Unit) {
    Row(
        Modifier.clickable { openUrl(url) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            isolate(text), Modifier.weight(1f, fill = false),
            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
            color = color, textDecoration = TextDecoration.Underline,
            style = TextStyle(textDirection = TextDirection.ContentOrLtr)
        )
        Icon(painterResource(R.drawable.rf_external_link), null, Modifier.size(12.dp), tint = color)
    }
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
        if (rows == null) {
            Text(HomeProfileChrome.tr("بنجهّز المصادر…"), fontSize = RafeeqType.caption, color = muted)
        } else {
            val bodyPages = rows.count { it.page != null && ServiceSourceMap.catalogueName(ServiceSourceMap.hostOf(it.page!!.url)).isEmpty() }
            val cataloguePages = rows.count { it.page != null && ServiceSourceMap.catalogueName(ServiceSourceMap.hostOf(it.page!!.url)).isNotEmpty() }
            val lineCount = rows.sumOf { it.lines.size }
            val feeCount = rows.sumOf { row -> row.service.fees.count { it.sourceUrl.isNotBlank() || it.sourceDate != null || feeState(it) != null } }
            Text(
                HomeProfileChrome.tr("الخدمات الحكومية: {bodyPages} خدمة ليها صفحة على موقع الجهة · {cataloguePages} صفحتها على بوابة أو دليل بس · {lineCount} سطر موثّق · {feeCount} رسم ليه صفحة أو تاريخ", mapOf("bodyPages" to (bodyPages), "cataloguePages" to (cataloguePages), "lineCount" to (lineCount), "feeCount" to (feeCount))),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted
            )
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text(HomeProfileChrome.tr("دوّر على خدمة، موقع، أو سطر"), fontSize = RafeeqType.caption) },
                singleLine = true, modifier = Modifier.fillMaxWidth(), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            Text(HomeProfileChrome.tr("الرابط مش تأكيد إن الرسم ساري."), fontSize = RafeeqType.caption, color = muted)
            val term = query.trim().lowercase()
            val shown = if (term.isEmpty()) rows else rows.filter { it.haystack().contains(term) }
            if (shown.isEmpty()) Text(HomeProfileChrome.tr("مفيش حاجة بالبحث ده."), fontSize = RafeeqType.caption, color = muted)
            shown.forEach { row ->
                val expanded = expandedId == row.service.id
                Surface(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    border = BorderStroke(1.dp, pfLine())
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable { expandedId = if (expanded) null else row.service.id },
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(row.service.name, Modifier.weight(1f).padding(end = 8.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink)
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                Text(
                                    row.page?.let { isolate(ServiceSourceMap.hostOf(it.url)) } ?: HomeProfileChrome.tr("مفيش صفحة"),
                                    fontSize = RafeeqType.caption, color = muted, style = TextStyle(textDirection = TextDirection.ContentOrLtr)
                                )
                                row.page?.let { page ->
                                    Text(
                                        if (ServiceSourceMap.isDate(page.readDate)) HomeProfileChrome.tr("اتقرأت ") + ServiceSourceMap.arDate(page.readDate) else HomeProfileChrome.tr("مفيش تاريخ قراءة"),
                                        fontSize = RafeeqType.caption, color = muted
                                    )
                                }
                            }
                            Icon(
                                painterResource(if (expanded) R.drawable.rf_chevron_up else R.drawable.rf_chevron_down),
                                null, Modifier.size(16.dp), tint = muted
                            )
                        }
                        if (expanded) {
                            HorizontalDivider(color = pfLine())
                            val page = row.page
                            if (page != null) {
                                val host = ServiceSourceMap.hostOf(page.url)
                                val catalogue = ServiceSourceMap.catalogueName(host)
                                SourceLink(page.title.ifBlank { host }, page.url, link, openUrl)
                                Text(
                                    (if (catalogue.isNotEmpty()) "$catalogue (${isolate(host)})" else isolate(host)) + " · " +
                                        if (ServiceSourceMap.isDate(page.readDate)) HomeProfileChrome.tr("اتقرأت ") + ServiceSourceMap.arDate(page.readDate) else HomeProfileChrome.tr("مفيش تاريخ قراءة"),
                                    fontSize = RafeeqType.caption, color = muted
                                )
                            } else {
                                Text(
                                    if (row.sourced) HomeProfileChrome.tr("مفيش صفحة منشورة بتشرح الخدمة دي. كل رقم تحت معاه الصفحة اللي اتقرأ منها.")
                                    else HomeProfileChrome.tr("مفيش صفحة منشورة للخدمة دي، ومفيش مصدر تاني في السجل."),
                                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted
                                )
                            }
                            if (row.note.isNotBlank()) Text(row.note, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted)
                            if (row.lines.isNotEmpty()) {
                                Text(HomeProfileChrome.tr("سطور الأوراق والصفحة اللي بتنشرها ({row_lines_size})", mapOf("row_lines_size" to (row.lines.size))), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                                row.lines.forEachIndexed { lineIndex, line ->
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .background(if (dark) p.night else p.paper, RoundedCornerShape(RafeeqRadius.small))
                                            .padding(8.dp)
                                    ) {
                                        if (lineIndex > 0) HorizontalDivider(color = pfLine(), modifier = Modifier.padding(bottom = 8.dp))
                                        Text(line.text, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = ink)
                                        if (line.sources.isNotEmpty()) {
                                            line.sources.forEach { src ->
                                                SourceLink(ServiceSourceMap.hostOf(src.url), src.url, link, openUrl)
                                            }
                                        } else {
                                            Text(HomeProfileChrome.tr("مفيش صفحة مسجلة للسطر ده"), fontSize = RafeeqType.caption, color = muted)
                                        }
                                    }
                                }
                            }
                            val fees = row.service.fees.filter { it.sourceUrl.isNotBlank() || it.sourceDate != null || feeState(it) != null }
                            if (fees.isNotEmpty()) {
                                Text(HomeProfileChrome.tr("الرسوم ومنين اتقرأت ({fees_size})", mapOf("fees_size" to (fees.size))), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                                // One page, one sentence: a repeated state explanation prints once (web feeSources).
                                val said = mutableSetOf<String>()
                                fees.forEachIndexed { feeIndex, fee ->
                                    val state = feeState(fee)?.takeIf { (badge, line) ->
                                        said.add(listOf(fee.sourceUrl, badge, line).joinToString("|"))
                                    }
                                    Column {
                                        if (feeIndex > 0) HorizontalDivider(color = pfLine(), modifier = Modifier.padding(vertical = 4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(fee.label.ifBlank { HomeProfileChrome.tr("رسم") }, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                                            if (fee.sourceUrl.isNotBlank()) SourceLink(ServiceSourceMap.hostOf(fee.sourceUrl), fee.sourceUrl, link, openUrl) else Text(HomeProfileChrome.tr("مفيش صفحة"), fontSize = RafeeqType.caption, color = muted)
                                            Text(
                                                fee.sourceDate?.takeIf { ServiceSourceMap.isDate(it) }
                                                    ?.let { HomeProfileChrome.tr("مُراجع ") + ServiceSourceMap.arDate(it) } ?: HomeProfileChrome.tr("مفيش تاريخ"),
                                                fontSize = RafeeqType.caption, color = muted
                                            )
                                        }
                                        state?.let { (badge, line) ->
                                            Text("$badge — $line", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted)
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
            Modifier.fillMaxWidth().background(p.brand, RoundedCornerShape(RafeeqRadius.control))
                .clickable(onClick = onClose).padding(vertical = 8.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) { Text(HomeProfileChrome.tr("رجوع لحسابي"), fontSize = RafeeqType.label, color = androidx.compose.ui.graphics.Color.White) }
    }
}
