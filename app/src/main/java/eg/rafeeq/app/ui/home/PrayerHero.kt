package eg.rafeeq.app.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.WorshipDateFormat
import eg.rafeeq.app.worship.WorshipHelpers

/**
 * Prayer card. Ahmed: mosque-photo background (kept), no «الجاية» filler word,
 * next prayer name + «بعد X» countdown + time at the side, thin occasion line
 * under. INTERIM background: no mosque photo asset exists in the tree
 * (binaries cannot ride snapshot-push; adding one needs a real checkout), so
 * the card wears the designed identity band — Nile→teal gradient + brass
 * dotted route, same language as the transport cards — until the photo lands.
 * Today-rows moved OUT to the home's «النهارده» mini-list; the rows params
 * stay for existing callers/tests that pass them explicitly.
 */
@Composable
fun PrayerHero(state: WorshipHelpers.DatedState?, place: String?, fastingTitle: String? = null, rows: TodayRows = TodayRows(), showPrayer: Boolean = true, onClick: () -> Unit = {}, onRow: (String) -> Unit = {}, dateLine: String? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(20.dp)
    val next = state?.next
    if (!showPrayer && !rows.any) return
    Column(Modifier.fillMaxWidth().shadow(1.dp, shape).clip(shape).background(Brush.horizontalGradient(listOf(p.nile, p.brand)))) {
      if (showPrayer) Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(listOfNotNull(place?.takeIf { it.isNotBlank() }, dateLine?.takeIf { it.isNotBlank() }).joinToString(" · "),
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = p.mint, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.lucide_chevron_left), null, tint = p.mint, modifier = Modifier.size(14.dp))
        }
        if (next != null) {
            val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
            Row(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.xs), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                if (narrow) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    Text(next.label, fontSize = RafeeqType.heading, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
                    next.minsLeft?.let { Text(WorshipDateFormat.remainingAr(it), fontSize = RafeeqType.caption, color = p.mint, maxLines = 1) }
                } else Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    Text(next.label, fontSize = RafeeqType.heading, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
                    next.minsLeft?.let { Text(WorshipDateFormat.remainingAr(it), fontSize = RafeeqType.caption, color = p.mint, maxLines = 1) }
                }
                val nextTime = PrayerCalendar.formatPrayerTime(next.time)
                if (nextTime != "—") Text(nextTime, fontSize = RafeeqType.heading, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
            }
            PrayerRouteDots(dotColor = p.brass, trackColor = p.mint.copy(alpha = .55f))
            val pr = state.progress
            if (pr != null) {
                val frac = (pr.pct.coerceIn(0, 100)) / 100f
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(p.mint.copy(alpha = .30f))
                    .semantics { contentDescription = "الوقت المنقضي حتى صلاة ${next.label}"; progressBarRangeInfo = ProgressBarRangeInfo(pr.pct.toFloat(), 0f..100f) }) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).clip(RoundedCornerShape(50)).background(p.brass))
                }
            }
            if (fastingTitle != null) Text(fastingTitle, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brass,
                modifier = Modifier.padding(top = RafeeqSpacing.sm), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Text("مواقيت الصلاة", fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(top = RafeeqSpacing.xs))
      }
      if (rows.any) TodayRowsList(rows, onRow, onBand = true)
    }
}

/** Brass dotted route with one travelling dot — internal motion only, same pattern as transport bands. */
@Composable
private fun PrayerRouteDots(dotColor: Color, trackColor: Color) {
    val transition = rememberInfiniteTransition(label = "prayer-route")
    val progress by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "prayer-route-progress")
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val y = size.height / 2f
        val step = 14.dp.toPx()
        var x = 4.dp.toPx()
        while (x < size.width - 2.dp.toPx()) {
            drawCircle(trackColor, radius = 2.dp.toPx(), center = Offset(x, y))
            x += step
        }
        val dotX = size.width - progress * size.width
        drawCircle(dotColor, radius = 5.dp.toPx(), center = Offset(dotX, y))
        drawCircle(Color.White, radius = 2.dp.toPx(), center = Offset(dotX, y))
    }
}

/** «النهارده» mini-list: vaccine/med/trip errands. On the home it sits under search, outside the prayer card. */
@Composable
fun TodayRowsList(rows: TodayRows, onRow: (String) -> Unit, onBand: Boolean = false) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (onBand) Color.White else if (dark) Color.White else p.ink
    val sub = if (onBand) p.mint else p.mutedText
    val brassInk = if (onBand || dark) p.brass else p.goldText
    val items = buildList<Triple<String, Int, Pair<Color, Pair<String, String?>>>> {
        rows.vaccine?.let { add(Triple("family", R.drawable.lucide_syringe, brassInk to ((if (it.monthsLeft <= 1) "تطعيم قرّب ميعاده" else "التطعيم القادم (بعد ${it.monthsLeft} شهور)") to it.member))) }
        rows.med?.let { add(Triple("family", R.drawable.lucide_pill, (if (onBand || dark) p.mint else p.brand) to ("ميعاد دوا" to "${it.name} (${it.dose})"))) }
        rows.trip?.let { add(Triple("services", R.drawable.lucide_file_text, brassInk to ("مشوار قادم" to it.name?.takeIf { n -> n.isNotEmpty() }))) }
    }
    Column(Modifier.fillMaxWidth().then(if (onBand) Modifier.background(p.nile.copy(alpha = .35f)) else Modifier)) {
        items.forEachIndexed { i, (target, icon, rest) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(if (onBand) p.mint.copy(alpha = .25f) else if (dark) p.nightLine else p.line))
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onRow(target) }.padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(icon), null, tint = rest.first, modifier = Modifier.size(14.dp))
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    append(rest.second.first)
                    rest.second.second?.let { extra -> append(" "); pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = RafeeqType.caption, fontWeight = FontWeight.Normal, color = sub)); append("· $extra"); pop() }
                }, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(painterResource(R.drawable.lucide_chevron_left), null, tint = sub, modifier = Modifier.size(13.dp))
            }
        }
    }
}

data class NextVaccine(val member: String, val monthsLeft: Int)
data class NextMed(val name: String, val dose: String)
data class NextTrip(val name: String?)
data class TodayRows(val vaccine: NextVaccine? = null, val med: NextMed? = null, val trip: NextTrip? = null) {
    val any get() = vaccine != null || med != null || trip != null
}
