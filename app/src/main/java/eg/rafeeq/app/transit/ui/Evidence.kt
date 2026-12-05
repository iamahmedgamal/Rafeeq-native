package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.transit.CatalogEvidence
import eg.rafeeq.app.transit.DateFormat
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.T
import eg.rafeeq.app.transit.Validation
import eg.rafeeq.app.ui.kit.RfDisclosure
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * Port of components/ui/CatalogEvidence.jsx: one line that says whether a record carries a review, its date and its
 * source, and nothing else. It never upgrades a record: an unconfirmed or undated one reads as unknown.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EvidenceLine(record: JMap?, nowMs: Long = System.currentTimeMillis()) {
    val r = CatalogEvidence.of(record, nowMs)
    val uri = LocalUriHandler.current
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Muted(CatalogEvidence.label(r.state))
        if (r.date.isNotEmpty()) Muted("· " + DateFormat.dmy(r.date))
        if (r.source.isNotEmpty()) Text(
            "· المصدر",
            Modifier.clickable { uri.openUri(r.source) },
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = LocalRafeeq.current.brand,
            textDecoration = TextDecoration.Underline
        )
    }
}

/**
 * The legacy manual-entry line: a record edited by hand and not confirmed since. The old source is not treated as
 * approval for the edit, so the wording says so rather than showing a review date.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ManualEntryNote(record: JMap?, lead: String, tail: String) {
    @Suppress("UNCHECKED_CAST") val edit = record?.get("contentEdit") as? JMap ?: return
    val uri = LocalUriHandler.current
    val date = T.strOr(edit["sourceDate"])
    val source = T.strOr(edit["sourceUrl"])
    val line = lead + " · " + (if (date.isNotEmpty()) DateFormat.dmy(date) + " · " else "")
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Amber(line)
        if (Validation.isValidHttpsUrl(source)) Text(
            "مصدر التعديل",
            Modifier.clickable { uri.openUri(source) },
            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LocalRafeeq.current.brand,
            textDecoration = TextDecoration.Underline
        )
        Amber("." + tail)
    }
}

/**
 * The legacy «المصدر والتفاصيل» disclosure at the end of a tab: the evidence line for the tab's data source and the
 * source paragraph under it. Closed by default, like the legacy <details>.
 */
@Composable
fun SourceDetails(title: String, source: JMap?, paragraph: String, nowMs: Long = System.currentTimeMillis()) {
    RfDisclosure(title) {
        EvidenceLine(source, nowMs)
        Muted(paragraph, Modifier.padding(top = 4.dp))
    }
}
