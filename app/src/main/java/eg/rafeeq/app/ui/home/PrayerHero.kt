package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome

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
import androidx.compose.ui.graphics.asImageBitmap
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
import eg.rafeeq.app.ui.kit.PrayerProgressBar
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.RamadanCountdown
import eg.rafeeq.app.worship.WorshipHelpers

/**
 * Prayer card on the licensed Al-Azhar night photograph
 * (drawable-nodpi/al_azhar_night.jpg; provenance in assets/licenses).
 * Darkening is Nile #123F46 at 20% top to 68% bottom so the white timer
 * and live line keep their margin over the lit minarets. The time capsule
 * is white with Nile text. The progress bar is two solid segments, never a
 * thin line with a dot: Afternoon Sun #F4B942 fills with the time already gone (it grows from
 * the start edge) and Mint #BDE5D9 is the time still left, split by
 * a 3dp gap so both parts read at a glance over the photograph. Card is
 * 154dp at one live-line: 24 + 52 row + 12 + 6 bar + 12 + 32 live line + 16;
 * a two-line live line grows the card instead of truncating. The top inset
 * is 24, not an exact-fit 20: at the old exact 150dp sum the card's top
 * read as clipped under the header (Ahmed's video, 2026-12-14).
 */
@Composable
fun PrayerHero(state: WorshipHelpers.DatedState?, place: String?, fastingTitle: String? = null, rows: TodayRows = TodayRows(), showPrayer: Boolean = true, noTimesFailed: Boolean = false, onClick: () -> Unit = {}, onRow: (String) -> Unit = {}, dateLine: String? = null) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(24.dp)
    val next = state?.next
    val ramadanLine = RamadanCountdown.labelFor(
        java.time.LocalDate.now(PrayerCalendar.EGYPT),
        eg.rafeeq.app.i18n.Strings.lang == "en",
    )
    if (!showPrayer && !rows.any) return
    Box(Modifier.fillMaxWidth().shadow(1.dp, shape).clip(shape).background(Color(0xFF07131B))) {
      // The dashboard-chosen background, from the same stored choice the widget
      // draws (PrayerCardBackground.sync) — card and widget never disagree.
      val bgContext = androidx.compose.ui.platform.LocalContext.current
      val bgStored = eg.rafeeq.app.widget.PrayerCardBackground.stored(bgContext)
      val bgPreset = eg.rafeeq.app.widget.PrayerCardBackground.presetDrawable(bgStored)
      val bgFile = if (bgStored.startsWith("file:")) bgStored.removePrefix("file:") else ""
      val bgBitmap = androidx.compose.runtime.remember(bgFile) {
          if (bgFile.isEmpty()) null else runCatching {
              android.graphics.BitmapFactory.decodeFile(bgFile)?.asImageBitmap()
          }.getOrNull()
      }
      if (bgBitmap != null) {
          Image(
              bitmap = bgBitmap,
              contentDescription = null,
              contentScale = ContentScale.FillHeight,
              alignment = Alignment.CenterStart,
              modifier = Modifier.matchParentSize(),
          )
      } else Image(
          painter = painterResource(bgPreset ?: R.drawable.al_azhar_night),
          contentDescription = null,
          // Muse, 16 Dec: the agreed 1200x498 crop is never re-cropped. Full height, building
          // edge kept; a wider card extends the empty sky, a narrower one loses sky only.
          contentScale = ContentScale.FillHeight,
          alignment = Alignment.CenterStart,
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
        Column(Modifier.fillMaxWidth().heightIn(min = 154.dp).clickable(onClick = onClick).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(24.dp))
        if (next != null) {
            val nowMs = homeClock(1000L) { System.currentTimeMillis() }
            val target = next.at.toEpochMilli()
            val timer = HomeTime.countdown(nowMs, target)
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stack = maxWidth.value < 330f * scale
                val title: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(next.label, fontSize = 28.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        // After Isha the next prayer is tomorrow's Fajr, a minute
                        // later than today's row on the worship screen (05:11 vs
                        // 05:10 in the sweep) — say «بكرة» so the two never read
                        // as a disagreement about the same prayer.
                        val nextTime = PrayerCalendar.formatPrayerTime(next.time).let { raw ->
                            // Muse, 16 Dec: الظهر reads «ظهرًا», not «ص» — 11:51 is before noon but the
                            // prayer is named, and «11:51 ص» reads as a different time of day.
                            val it = if (next.label.contains("ظهر")) raw.replace(" ص", " ظهرًا") else raw
                            if (it != "—" && state != null && next.dateKey != state.todayKey) HomeProfileChrome.tr("بكرة {it}", mapOf("it" to (it))) else it
                        }
                        if (nextTime != "—") Text(nextTime, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFF123F46), modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFF4B942)).padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                }
                val clock: @Composable () -> Unit = {
                    // The bare digits read as a clock, not a countdown:
                    // name what they count down to, above the timer. The
                    // timer itself never carries a leading zero (HomeTime).
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            HomeProfileChrome.tr("متبقي على {next_label}", mapOf("next_label" to (next.label))),
                            fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFFBDE5D9), maxLines = 1,
                        )
                        Text(timer, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum", textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                            modifier = Modifier.semantics { contentDescription = HomeProfileChrome.tr("فاضل على صلاة {next_label} {timer}", mapOf("next_label" to (next.label), "timer" to (timer))) })
                    }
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
            Spacer(Modifier.height(12.dp))
            if (fraction != null) {
                // The shared bar: gold elapsed, Mint remaining — the same
                // component and meaning as the worship screen.
                PrayerProgressBar(
                    elapsedFraction = 1f - fraction,
                    description = HomeProfileChrome.tr("الوقت اللي عدى من الصلاة اللي فاتت لصلاة {next_label}", mapOf("next_label" to (next.label))),
                )
            } else Spacer(Modifier.height(6.dp))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().heightIn(min = 32.dp), contentAlignment = Alignment.CenterStart) {
                val today = java.time.LocalDate.now(PrayerCalendar.EGYPT).dayOfWeek
                val line = HomePrayerText.liveLine(fastingTitle, today) ?: dateLine ?: place
                if (line != null) {
                    val parts = line.split(" · ", limit = 2)
                    Text(androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFF4B942))); append(parts[0]); pop()
                        if (parts.size > 1) { append(" · "); pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.White)); append(parts[1]); pop() }
                    }, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                }
            }
            // Ramadan run-up (Ahmed, 2026-12-18): appears on its own within
            // 60 days of 1 Ramadan, hides in the month, returns yearly. The
            // card grows by this one line instead of squeezing the live line.
            ramadanLine?.let { ramadan ->
                Text(ramadan, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                    color = Color(0xFFBDE5D9), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            }
            Spacer(Modifier.height(16.dp))
        } else {
            // First run, cache still empty: the home is fetching the default place (Cairo unless one was
            // picked) with no location permission, so the card says that instead of asking for a city.
            Text(HomeProfileChrome.tr("مواقيت الصلاة"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                if (noTimesFailed) HomeProfileChrome.tr("المواقيت محتاجة نت أول مرة، وبعدها من المحفوظ.")
                else HomeProfileChrome.tr("بنجهّز مواقيت {place}…", mapOf("place" to (place?.takeIf { it.isNotBlank() } ?: HomeProfileChrome.tr("القاهرة")))),
                color = Color.White, fontSize = 15.sp)
            // Explicit retry, not a whole-card tap the text has to explain:
            // a 40dp button with its own label, separate from the fasting
            // line below it.
            if (noTimesFailed) Box(
                Modifier.padding(top = 10.dp).height(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = .16f))
                    .clickable(onClick = onClick)
                    .semantics { contentDescription = HomeProfileChrome.tr("حاول تاني") }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(HomeProfileChrome.tr("حاول تاني"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            val today = java.time.LocalDate.now(PrayerCalendar.EGYPT).dayOfWeek
            val line = HomePrayerText.liveLine(fastingTitle, today) ?: dateLine
            if (line != null) {
                val parts = line.split(" · ", limit = 2)
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFF4B942))); append(parts[0]); pop()
                    if (parts.size > 1) { append(" · "); pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.White)); append(parts[1]); pop() }
                }, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            ramadanLine?.let { ramadan ->
                Text(ramadan, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                    color = Color(0xFFBDE5D9), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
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
        rows.trip?.let { add(Triple("services", R.drawable.lucide_file_text, calmInk to (HomeProfileChrome.tr("مشوار قادم") to it.name?.takeIf { n -> n.isNotEmpty() }))) }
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
                Icon(painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.lucide_chevron_left else R.drawable.lucide_chevron_right), null, tint = sub, modifier = Modifier.size(13.dp))
            }
        }
    }
}

data class NextTrip(val name: String?)
data class TodayRows(val trip: NextTrip? = null) {
    val any get() = trip != null
}
