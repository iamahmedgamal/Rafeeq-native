package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.CatalogEvidence
import eg.rafeeq.app.transit.DateFormat
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.T
import eg.rafeeq.app.ui.kit.RfDisclosure

/**
 * Port of components/ui/CatalogEvidence.jsx: one line that says whether a record carries a review and its date,
 * and nothing else. It never upgrades a record: an unconfirmed or undated one reads as unknown.
 * Item 13 (2026-12-09): the source link is gone — sources live only in «مصادر المعلومات» in «حسابي».
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EvidenceLine(record: JMap?, nowMs: Long = System.currentTimeMillis()) {
    val r = CatalogEvidence.of(record, nowMs)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Muted(CatalogEvidence.label(r.state))
        if (r.date.isNotEmpty()) Muted("· " + DateFormat.dmy(r.date))
    }
}

/**
 * The legacy manual-entry line: a record edited by hand and not confirmed since. The old source is not treated as
 * approval for the edit, so the wording says so rather than showing a review date.
 * Item 13 (2026-12-09): the edit's source link is gone; the warning and its date stay.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ManualEntryNote(record: JMap?, lead: String, tail: String) {
    @Suppress("UNCHECKED_CAST") val edit = record?.get("contentEdit") as? JMap ?: return
    val date = T.strOr(edit["sourceDate"])
    val line = lead + " · " + (if (date.isNotEmpty()) DateFormat.dmy(date) + " · " else "")
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Amber(line)
        Amber("." + tail)
    }
}

/**
 * The legacy «المصدر والتفاصيل» disclosure at the end of a tab: the verification line for the tab's data and the
 * freshness paragraph under it. Closed by default, like the legacy <details>.
 * Item 13 (2026-12-09): no source name or link here — the paragraph keeps only the freshness warning.
 */
@Composable
fun SourceDetails(title: String, source: JMap?, paragraph: String, nowMs: Long = System.currentTimeMillis()) {
    RfDisclosure(title) {
        EvidenceLine(source, nowMs)
        Muted(paragraph, Modifier.padding(top = 4.dp))
    }
}
