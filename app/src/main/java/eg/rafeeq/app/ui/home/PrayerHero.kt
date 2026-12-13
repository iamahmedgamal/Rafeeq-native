package eg.rafeeq.app.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.WorshipHelpers

/**
 * Prayer card on the licensed Al-Azhar night photograph
 * (drawable-nodpi/al_azhar_night.jpg; provenance in assets/licenses).
 * Darkening is Nile #123F46 at 20% top to 55% bottom so the white timer
 * and live line keep their margin over the lit minarets. Card is 150dp:
 * 20 + 52 row + 14 + 4 bar + 12 + 32 live line + 16 = 150.
 */
@Composable
fun PrayerHero(state: WorshipHelpers.DatedState?, place: String?, fastingTitle: String? = null, rows: TodayRows = TodayRows(), showPrayer: Boolean = true, onClick: () -> Unit = {}, onRow: (String) -> Unit = {}, dateLine: String? = null, emptyText: String = "اضغط لعرض مواقيت الصلاة") {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(24.dp)
    val next = state?.next
    if (!showPrayer && !rows.any) return
    Box(Modifier.fillMaxWidth().shadow(1.dp, shape).clip(shape).background(p.nile)) {
      Image(
          painter = painterResource(R.drawable.al_azhar_night),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize(),
      )
      Box(
          Modifier.matchParentSize().background(
              Brush.verticalGradient(
                  listOf(
                      Color(0xFF123F46).copy(alpha = 0.20f),
                      Color(0xFF123F46).copy(alpha = 0.55f),
                  )
              )
          )
      )
      Column(Modifier.fillMaxWidth()) {
      if (showPrayer) Column(Modifier.fillMaxWidth().height(150.dp).clickable(onClick = onClick).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(20.dp))
        if (next != null) {
            var nowMs by remember(next.at) { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(next.at) {
                while (true) {
                    nowMs = System.currentTimeMillis()
                    kotlinx.coroutines.delay(1000L)
                }
            }
            val leftSec = ((next.at.toEpochMilli() - nowMs) / 1000L).coerceAtLeast(0L)
            val timer = "%02d:%02d:%02d".format(java.util.Locale.US, leftSec / 3600, (leftSec % 3600) / 60, leftSec % 60)
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(next.label, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
                    val nextTime = PrayerCalendar.formatPrayerTime(next.time)
                    if (nextTime != "—") Box(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFF4B942)).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(nextTime, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF123F46), maxLines = 1)
                    }
                }
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Text(timer, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1,
                        modifier = Modifier.semantics { contentDescription = "فاضل على صلاة ${next.label} $timer" })
                }
            }
            val pr = state?.progress
            if (pr != null) {
                val frac by animateFloatAsState(
                    targetValue = (pr.pct.coerceIn(0, 100)) / 100f,
                    animationSpec = tween(durationMillis = 1000, easing = LinearEasing),
                    label = "prayerProgress",
                )
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = .25f))
                    .semantics { contentDescription = "الوقت المنقضي حتى صلاة ${next.label}"; progressBarRangeInfo = ProgressBarRangeInfo(pr.pct.toFloat(), 0f..100f) }) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).clip(RoundedCornerShape(50)).background(Color(0xFFF4B942)))
                }
            } else {
                // Keep the 150dp sum when progress is absent: 14 + 4 of air.
                Spacer(Modifier.height(18.dp))
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.CenterStart) {
                if (fastingTitle != null) {
                    val parts = fastingTitle.split(" · ", limit = 2)
                    Text(androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFF4B942))); append(parts[0]); pop()
                        if (parts.size > 1) { append(" · "); pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.White)); append(parts[1]); pop() }
                    }, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(16.dp))
        } else {
            // Never a bare title on the first card: while the home fetch runs
            // (or if it fails) the card says what is happening and stays tappable.
            Text("مواقيت الصلاة", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
            Spacer(Modifier.height(14.dp))
            Text(emptyText, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF4B942), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(place?.takeIf { it.isNotBlank() }, dateLine?.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(sub, fontSize = 14.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
      }
      if (rows.any) TodayRowsList(rows, onRow, onBand = true)
      }
    }
}

/** «النهارده» mini-list: the trip line. On the home it sits under search, outside the prayer card. */
@Composable
fun TodayRowsList(rows: TodayRows, onRow: (String) -> Unit, onBand: Boolean = false) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (onBand) Color.White else if (dark) Color.White else p.ink
    val sub = if (onBand) p.mint else p.mutedText
    val brassInk = if (onBand || dark) p.brass else p.goldText
    val items = buildList<Triple<String, Int, Pair<Color, Pair<String, String?>>>> {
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

data class NextTrip(val name: String?)
data class TodayRows(val trip: NextTrip? = null) {
    val any get() = trip != null
}
