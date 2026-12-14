package eg.rafeeq.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.WorshipHelpers

/**
 * Prayer card on the licensed Al-Azhar night photograph
 * (drawable-nodpi/al_azhar_night.jpg; provenance in assets/licenses).
 * Darkening is Nile #123F46 at 20% top to 68% bottom so the white timer
 * and live line keep their margin over the lit minarets. The time capsule
 * is white with Nile text. Progress is two solid segments, never a pale
 * track with a gold dot: Afternoon Sun #F4B942 is the time still remaining
 * and Mint #BDE5D9 is the time already elapsed, split by a 3dp gap so both
 * sides stay readable over the photograph at any fraction. Card is
 * 150dp at one live-line: 20 + 52 row + 14 + 4 bar + 12 + 32 live line + 16;
 * a two-line live line grows the card instead of truncating.
 */
@Composable
fun PrayerHero(state: WorshipHelpers.DatedState?, place: String?, fastingTitle: String? = null, rows: TodayRows = TodayRows(), showPrayer: Boolean = true, onClick: () -> Unit = {}, onRow: (String) -> Unit = {}, dateLine: String? = null) {
    val p = LocalRafeeq.current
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
                      Color(0xFF123F46).copy(alpha = 0.68f),
                  )
              )
          )
      )
      Column(Modifier.fillMaxWidth()) {
      if (showPrayer) // 20dp horizontal inset (was 16): the live fasting line sat stuck to
        // the card image's edge over the lit minaret (sweep 01-home).
        Column(Modifier.fillMaxWidth().heightIn(min = 150.dp).clickable(onClick = onClick).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(20.dp))
        if (next != null) {
            val nowMs = homeClock(1000L) { System.currentTimeMillis() }
            val target = next.at.toEpochMilli()
            val timer = HomeTime.countdown(nowMs, target)
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stack = maxWidth.value < 330f * scale
                val title: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(next.label, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        val nextTime = PrayerCalendar.formatPrayerTime(next.time)
                        if (nextTime != "—") Text(nextTime, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFF123F46), modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                .background(Color.White).padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                }
                val clock: @Composable () -> Unit = {
                    Text(timer, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum", textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                        modifier = Modifier.semantics { contentDescription = "فاضل على صلاة ${next.label} $timer" })
                }
                if (stack) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    title()
                    clock()
                } else Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    title()
                    clock()
                }
            }
            val fraction = HomeTime.remaining(nowMs, state.previousAt?.toEpochMilli(), target)
            Spacer(Modifier.height(14.dp))
            if (fraction != null) {
                // Two explicit segments in RTL order: remaining (gold, from the
                // start edge) then elapsed (mint). A translucent track under a
                // shrinking gold fill read as a thin line with a dot in the
                // sweep once only a couple of minutes remained.
                Row(
                    Modifier.fillMaxWidth().height(4.dp)
                        .semantics { contentDescription = "الوقت المتبقي حتى صلاة ${next.label}"; progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (fraction > 0f) Box(
                        Modifier.weight(fraction).fillMaxHeight().clip(RoundedCornerShape(50))
                            .background(Color(0xFFF4B942))
                    )
                    if (fraction < 1f) Box(
                        Modifier.weight(1f - fraction).fillMaxHeight().clip(RoundedCornerShape(50))
                            .background(Color(0xFFBDE5D9))
                    )
                }
            } else Spacer(Modifier.height(4.dp))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().heightIn(min = 32.dp), contentAlignment = Alignment.CenterStart) {
                val today = java.time.LocalDate.now(PrayerCalendar.EGYPT).dayOfWeek
                val line = HomePrayerText.liveLine(fastingTitle, today) ?: dateLine ?: place
                if (line != null) {
                    val parts = line.split(" · ", limit = 2)
                    Text(androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFBDE5D9))); append(parts[0]); pop()
                        if (parts.size > 1) { append(" · "); pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.White)); append(parts[1]); pop() }
                    }, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.height(16.dp))
        } else {
            // First run, cache still empty: the home is fetching the default place (Cairo unless one was
            // picked) with no location permission, so the card says that instead of asking for a city.
            Text("مواقيت الصلاة", fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = Color.White)
            Text("بنجهّز مواقيت ${place?.takeIf { it.isNotBlank() } ?: "القاهرة"}…", color = Color.White, fontSize = 15.sp)
            val today = java.time.LocalDate.now(PrayerCalendar.EGYPT).dayOfWeek
            val line = HomePrayerText.liveLine(fastingTitle, today) ?: dateLine
            if (line != null) {
                val parts = line.split(" · ", limit = 2)
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFBDE5D9))); append(parts[0]); pop()
                    if (parts.size > 1) { append(" · "); pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.White)); append(parts[1]); pop() }
                }, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            Spacer(Modifier.height(20.dp))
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
    val calmInk = if (onBand || dark) p.mint else p.brandText
    val items = buildList<Triple<String, Int, Pair<Color, Pair<String, String?>>>> {
        rows.trip?.let { add(Triple("services", R.drawable.lucide_file_text, calmInk to ("مشوار قادم" to it.name?.takeIf { n -> n.isNotEmpty() }))) }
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
