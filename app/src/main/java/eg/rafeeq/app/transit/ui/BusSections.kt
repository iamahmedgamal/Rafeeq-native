package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.busdata.BusKind
import eg.rafeeq.app.transit.busdata.BusLine
import eg.rafeeq.app.transit.busdata.BusPack
import eg.rafeeq.app.transit.busdata.BusStop
import eg.rafeeq.app.transit.busdata.MicrobusFareSuggestion
import eg.rafeeq.app.transit.busdata.OperatorLogoRegistry
import eg.rafeeq.app.transit.busdata.fareLabelAr
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard

/**
 * Transport batch 2 sections: buses + public transport, microbuses,
 * stands + suggest. Mounted in Ahmed's order behind SectionGuard by
 * TransitScreen; each section renders from the bundled bus pack
 * (data/bus-data.json) and degrades alone — an empty pack is an honest
 * empty state, never invented lines, fares or stops.
 *
 * Rules carried: microbus NO price (only an approved user suggestion,
 * labelled unofficial); public-bus fare always with source/official
 * flag; gap flags shown as missing, never filled; stop coordinates
 * labelled approximate; real operator logo in the section header only,
 * rows clean text, absence acceptable. Western digits.
 */

/** Pure row lines for one bus line; unit-tested without Compose. */
fun busLineRowAr(pack: BusPack, line: BusLine): List<String> {
    val out = mutableListOf<String>()
    val title = listOfNotNull(line.lineLabel, line.line).distinct().joinToString(" · ")
    out += title
    line.routeAr?.takeIf { it.isNotBlank() }?.let(out::add)
        ?: out.add(TransitServicesChrome.tr("نص المسار مش متاح للخط ده"))
    if (!line.gaps.hasStops) out += TransitServicesChrome.tr("مواقف الخط مش متاحة")
    else line.stopCount?.let { out += TransitServicesChrome.tr("{count} موقف", mapOf("count" to (it))) }
    line.fareLabelAr(pack.sourceName(line.fare?.sourceId))?.let(out::add)
    return out
}

/** Pure row lines for one stop; coordinates always approximate-labelled. */
fun busStopRowAr(stop: BusStop): List<String> {
    val out = mutableListOf(stop.name)
    if (stop.officialCtaLines.isNotEmpty()) {
        out += TransitServicesChrome.tr("خطوط: ") + stop.officialCtaLines.joinToString(TransitServicesChrome.tr("، "))
    }
    stop.coordsLabelAr()?.let(out::add)
    return out
}

/**
 * Section header: verified real logo once beside the title, else title
 * alone in the same layout. Missing asset file falls back to text only;
 * no placeholder, no substitute mark, no reserved empty box.
 */
@Composable
fun OperatorSectionHeader(operatorKey: String, titleAr: String) {
    val ctx = LocalContext.current
    val asset = OperatorLogoRegistry.headerLogo(operatorKey)
    // Decode on IO: remember{} ran it on the main thread at first composition.
    val bitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, asset) {
        value = asset?.let {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { ctx.assets.open(it).use { s -> BitmapFactory.decodeStream(s) } }.getOrNull()
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = null, Modifier.height(28.dp))
        }
        MutedText(titleAr, size = 16)
    }
}

/** Buses + public transport (CTA/green lines) from the pack. */
@Composable
fun BusLinesSection(pack: BusPack, query: String = "") {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // No official CTA logo exists: header runs text-only by decision.
        OperatorSectionHeader("cta", TransitServicesChrome.tr("الأتوبيسات والنقل العام"))
        pack.emptyLabelAr()?.let { MutedText(it); return@Column }
        val lines = pack.lines.filter {
            it.kind == BusKind.CTA &&
                (query.isBlank() || it.line.contains(query) ||
                    it.routeAr?.contains(query) == true)
        }
        if (lines.isEmpty()) MutedText(TransitServicesChrome.tr("مفيش خطوط مطابقة لبحثك."))
        lines.forEach { line ->
            RfCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    busLineRowAr(pack, line).forEachIndexed { i, row ->
                        MutedText(row, size = if (i == 0) 14 else 13)
                    }
                }
            }
        }
    }
}

/**
 * Microbuses: NO price anywhere. The only fare shown is an approved
 * user suggestion (labelled unofficial with review date); the suggest
 * entry point is always present and the caller enforces sign-in +
 * review queue via MicrobusFareSuggest.validate.
 */
@Composable
fun MicrobusSection(
    pack: BusPack,
    approvedFares: Map<String, MicrobusFareSuggestion> = emptyMap(),
    ownSuggestions: List<MicrobusFareSuggestion> = emptyList(),
    onSuggestFare: ((BusLine) -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MutedText(TransitServicesChrome.tr("الميكروباصات"), size = 16)
        pack.emptyLabelAr()?.let { MutedText(it); return@Column }
        ownSuggestions.forEach { MutedText(it.ownStateLabelAr(), size = 13) }
        val lines = pack.lines.filter {
            it.kind == BusKind.COLLECTIVE_MINIBUS || it.kind == BusKind.SERVIS
        }
        if (lines.isEmpty()) MutedText(TransitServicesChrome.tr("بيانات خطوط الميكروباص لسه بتتجمع."))
        lines.forEach { line ->
            RfCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MutedText(line.line, size = 14)
                    line.routeAr?.takeIf { it.isNotBlank() }?.let { MutedText(it, size = 13) }
                    approvedFares[line.id]?.publicLabelAr()?.let { MutedText(it, size = 13) }
                    // No dead button: shown only when a caller actually wires it.
                    onSuggestFare?.let { suggest -> RfButtonSecondary(TransitServicesChrome.tr("اقترح أجرة"), onClick = { suggest(line) }) }
                }
            }
        }
    }
}

/** Stands list + suggest-a-line entry; coordinates approximate-labelled. */
@Composable
fun StandsSection(
    pack: BusPack,
    query: String = "",
    onSuggestLine: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MutedText(TransitServicesChrome.tr("المواقف واقتراح الخطوط"), size = 16)
        onSuggestLine?.let { suggest -> RfButtonSecondary(TransitServicesChrome.tr("اقترح خط"), onClick = suggest) }
        pack.emptyLabelAr()?.let { MutedText(it); return@Column }
        val stops = pack.stops.filter {
            query.isBlank() || it.name.contains(query)
        }
        if (stops.isEmpty()) MutedText(TransitServicesChrome.tr("مفيش مواقف مطابقة لبحثك."))
        stops.forEach { stop ->
            RfCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    busStopRowAr(stop).forEachIndexed { i, row ->
                        MutedText(row, size = if (i == 0) 14 else 13)
                    }
                }
            }
        }
    }
}
