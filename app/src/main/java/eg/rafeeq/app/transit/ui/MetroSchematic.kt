package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.ui.theme.RafeeqType

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.T
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The metro as a schematic, not a map (Muse, 20 Dec): one horizontal strip per line, a dot per station, the
 * interchanges marked, and the line's own colour running behind the dots. No geography and no paid map service -
 * a printed-metro-diagram shape, which is what tells a rider the order of the stations and where the lines meet.
 *
 * The order comes from `METRO_LINES[line].stations`, the source's own running order. A station the source lists
 * with no coordinates is drawn the same as any other: a schematic needs no coordinates, which is exactly why the
 * four stations of the 2024 extension can appear here before their positions are confirmed.
 *
 * Line 4 is under construction, so it is drawn only when the screen has already offered it ([includeLine4]) and
 * it always carries the word the source uses for it.
 */
@Composable
fun MetroSchematic(
    repo: TransitRepo,
    includeLine4: Boolean,
    modifier: Modifier = Modifier,
    onPick: ((String) -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    val lines = remember(repo) { repo.metroLines }
    val ordered = listOf("line1", "line2", "line3", "line4").filter { lines.containsKey(it) }
        .filter { it != "line4" || includeLine4 }
    // Which DISPLAYED lines a station sits on, for the interchange ring. Muse, 20 Dec: the ring marks a working
    // interchange the person can see, so it is counted over the lines on screen, not over the file. Line 4 is
    // still under construction and hidden by default, and its two interchanges — الجيزة and الملك الصالح — would
    // otherwise wear a ring for a line that is not drawn. Derived here, never stored: the moment line 4 is shown,
    // both are interchanges again.
    val onLines: Map<String, List<String>> = remember(repo, includeLine4) {
        val map = mutableMapOf<String, MutableList<String>>()
        for (id in ordered) {
            val stations = T.jlist((lines[id] as? Map<*, *>)?.get("stations"))
            for (s in stations) {
                val name = s as? String ?: continue
                map.getOrPut(name) { mutableListOf() }.add(id)
            }
        }
        map
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        ordered.forEach { id ->
            val line = lines[id] as? Map<*, *> ?: return@forEach
            val name = T.strOr(line["name"])
            val colour = parseLineColor(T.strOr(line["color"]), fallback = p.brand)
            val stations = T.jlist(line["stations"]).mapNotNull { it as? String }
            if (stations.isEmpty()) return@forEach

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                // Review, 20 Dec (item 5): a two-line title left the dot centred between the two lines, so
                // «الخط الثالث (عدلي منصور - روض الفرج / جامعة القاهرة)» carried a dot hanging in the gap. The
                // dot is pinned to the FIRST line: 3dp down plus its own 5dp radius centres it on the 16sp
                // line box's middle, and it stays there however far the title wraps.
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 3.dp).size(10.dp).clip(CircleShape).background(colour))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        name,
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        fontWeight = FontWeight.Bold,
                        color = p.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(RafeeqRadius.control))
                        .background(p.mintWash),
                ) {
                    // Review, 20 Dec (items 1 and 2): the bar was padded 24dp on each side and sized to the
                    // station count, so it ended 24dp short of the block at one end and sat flush at the
                    // other, and the 4dp bar never met the dots' centres — every station hung below the line.
                    // The bar is now the block's own width, drawn outside the scroll, and the dots sit in a
                    // fixed 16dp slot so a 10dp dot and the interchange ring share one centre line at 8dp.
                    Box(
                        Modifier.fillMaxWidth()
                            .padding(vertical = RafeeqSpacing.sm)
                            .padding(top = 6.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .background(colour),
                    )
                    // A metro line is wider than a 320dp frame by nature; the strip is the content, and
                    // scrolling it end to end is how a rider reads a line. Every station is reachable.
                    // FrameEdgeGateTest reads the line holding the scroll call or the line right above it, so
                    // the allowance rides on the call's own line — moving the call into Row( on 20 Dec left the
                    // comment two lines away and the gate went red. The word for the call is not spelled out
                    // here: the gate scans every line for it, and a comment naming it counts as an offender.
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState()) // edge-gate: allow a metro line is wider than any frame; every station is reachable
                            .padding(vertical = RafeeqSpacing.sm),
                    ) {
                        stations.forEach { station ->
                            val interchange = (onLines[station]?.size ?: 1) > 1
                            StationStop(
                                name = station,
                                colour = colour,
                                interchange = interchange,
                                onClick = onPick?.let { { it(station) } },
                            )
                        }
                    }
                }
            }
        }
        Text(
            TransitServicesChrome.tr("النقط الكبيرة محطات تبادلية — اضغط على أي محطة لاختيارها."),
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = p.mutedText,
        )
    }
}

private const val STATION_WIDTH_DP = 84

@Composable
private fun StationStop(name: String, colour: Color, interchange: Boolean, onClick: (() -> Unit)?) {
    val p = LocalRafeeq.current
    Column(
        Modifier.width(STATION_WIDTH_DP.dp)
            .then(if (onClick != null) Modifier.heightIn(min = 48.dp).clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Interchange: a ring with a paper centre, so two lines meeting read as one station rather than two
        // dots side by side. Review, 20 Dec (item 3): the ring was 16dp against the dots' 10dp with its centre
        // 4dp lower, and it was the line's red while the name was the brand's green — two signals for one
        // state. The ring is the dots' own size on the same centre line, and ring and name share one colour,
        // so the station says one thing: this is where two lines meet.
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(10.dp)
                    .clip(CircleShape)
                    .background(if (interchange) p.paper else colour)
                    .border(width = if (interchange) 2.5.dp else 0.dp, color = colour, shape = CircleShape),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            name,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            textAlign = TextAlign.Center,
            // Muse, 20 Dec: the ring carries «interchange», one meaning in one colour — the brand green that used
            // to mark interchange names is gone. The NAME stays in the standard ink, though, because the line
            // colours do not carry text: measured against the mint wash (#E8F4F1) line 1 is 4.59:1, line 2
            // 4.29:1, line 3 3.73:1 and line 4 2.83:1, so three of the four fail 4.5:1 at this 12sp bold size.
            // The ring keeps the line's colour and passes on the bar; the label stays readable.
            color = if (eg.rafeeq.app.ui.theme.LocalIsDark.current) p.paper else p.nile,
            fontWeight = if (interchange) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `#2563EB` from the source, or the brand when the field is missing or malformed. */
internal fun parseLineColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return fallback
    val v = clean.toLongOrNull(16) ?: return fallback
    return Color(0xFF000000 or v)
}
