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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.PrayerProgressBar
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.cardSurface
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
 * a 3dp gap so both parts read at a glance over the photograph. Content
 * sums to ~130dp at one live line (16 + 52 row + 8 + 6 bar + 8 + 28 live
 * line + 12); the 140dp minimum keeps a small breathing margin instead
 * of the old 154dp floor that left a ~24dp void under the live line. A
 * two-line live line and the Ramadan line grow the card instead of
 * truncating. Aspect: the agreed photo crop is 1200x498 (2.41:1), but
 * the card's height is content-governed, so its ratio varies with width
 * (~2.58:1 at 361dp wide, taller on narrow screens) — forcing 2.41:1
 * would either clip the Ramadan line or re-crop the photograph, so the
 * crop stays BottomCenter and only sky is ever lost.
 */
@Composable
fun PrayerHero(state: WorshipHelpers.DatedState?, place: String?, fastingTitle: String? = null, rows: TodayRows = TodayRows(), showPrayer: Boolean = true, noTimesFailed: Boolean = false, onClick: () -> Unit = {}, onRow: (String) -> Unit = {}, dateLine: String? = null, footer: (@Composable () -> Unit)? = null) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(FusionTokens.panelRadius)
    val next = state?.next
    val ramadanLine = RamadanCountdown.labelFor(
        java.time.LocalDate.now(PrayerCalendar.EGYPT),
        eg.rafeeq.app.i18n.Strings.lang == "en",
    )
    if (!showPrayer && !rows.any) return
    // The strip (weather + dollar) is OUTSIDE the prayer card, on its own surface (Ahmed, 7 Dec and again 19 Dec:
    // «الشريط تحت الكارت مش جواه»). The card keeps the prayer and today's rows; the strip is a separate surface
    // with a clear gap above and below it, so it never reads as part of the prayer.
    Column(Modifier.fillMaxWidth()) {
    Box(Modifier.fillMaxWidth().shadow(1.dp, shape).clip(shape).background(Color(0xFF07131B))) {
      // The dashboard-chosen background, from the same stored choice the widget
      // draws (PrayerCardBackground.sync) — card and widget never disagree.
      val bgContext = androidx.compose.ui.platform.LocalContext.current
      val bgStored = eg.rafeeq.app.widget.PrayerCardBackground.stored(bgContext)
      val bgPreset = eg.rafeeq.app.widget.PrayerCardBackground.presetDrawable(bgStored)
      val bgFile = if (bgStored.startsWith("file:")) bgStored.removePrefix("file:") else ""
      // Decoded on IO, downsampled to card width: decodeFile on the main
      // thread janked the home scroll, and a full-size dashboard photo
      // (several megapixels) decoded whole is memory the card never shows.
      val bgBitmapState = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
          initialValue = null, bgFile,
      ) {
          value = if (bgFile.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
              runCatching {
                  val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                  android.graphics.BitmapFactory.decodeFile(bgFile, bounds)
                  var sample = 1
                  while (bounds.outWidth / (sample * 2) >= 1200) sample *= 2
                  val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                  android.graphics.BitmapFactory.decodeFile(bgFile, opts)?.asImageBitmap()
              }.getOrNull()
          }
      }
      val bgBitmap = bgBitmapState.value
      if (bgBitmap != null) {
          Image(
              bitmap = bgBitmap,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              alignment = Alignment.BottomCenter,
              modifier = Modifier.matchParentSize(),
          )
      } else Image(
          painter = painterResource(bgPreset ?: R.drawable.al_azhar_night),
          contentDescription = null,
          // Muse, 16 Dec: the agreed 1200x498 crop is never re-cropped. Full height, building
          // edge kept; a wider card extends the empty sky, a narrower one loses sky only.
          contentScale = ContentScale.Crop,
          alignment = Alignment.BottomCenter,
          modifier = Modifier.matchParentSize(),
      )
      Box(
          Modifier.matchParentSize().background(
              Brush.verticalGradient(
                  listOf(
                      // 20% -> 68%, as documented above: 8% -> 42% left
                      // the white timer washing out over lit minarets.
                      Color(0xFF123F46).copy(alpha = 0.20f),
                      Color(0xFF123F46).copy(alpha = 0.68f),
                  )
              )
          )
      )
      Column(Modifier.fillMaxWidth()) {
      if (showPrayer) // 20dp horizontal inset (was 16): the live fasting line sat stuck to
        // the card image's edge over the lit minaret (sweep 01-home).
        // One target only: when the retry button is showing it is the
        // target, and the whole-card tap steps aside instead of nesting
        // a second button with the same action inside the first.
        Column(Modifier.fillMaxWidth().heightIn(min = 140.dp).clickable(enabled = !noTimesFailed, onClick = onClick).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        if (next != null) {
            val nowMs = homeClock(1000L) { System.currentTimeMillis() }
            val target = next.at.toEpochMilli()
            val timer = HomeCountdown.words(nowMs, target)
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stack = maxWidth.value < 300f * scale
                val title: @Composable () -> Unit = {
                    // One live line (Muse, 2026-12-19): the name, its time and the time left sit on one
                    // baseline instead of three competing centres of attention.
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(next.label, fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        // After Isha the next prayer is tomorrow's Fajr, a minute
                        // later than today's row on the worship screen (05:11 vs
                        // 05:10 in the sweep) — say «بكرة» so the two never read
                        // as a disagreement about the same prayer.
                        val nextTime = PrayerCalendar.formatPrayerTime(next.time, key = next.key).let { raw ->
                            val it = raw
                            if (it != "—" && state != null && next.dateKey != state.todayKey) HomeProfileChrome.tr("بكرة {it}", mapOf("it" to (it))) else it
                        }
                        if (nextTime != "—") Text(nextTime, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            color = Color(0xFF123F46), modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFF4B942)).padding(horizontal = 10.dp, vertical = 3.dp))
                        Text(
                            timer,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBDE5D9),
                            // The countdown is the last thing in the row: without its own share of the width it ran
                            // past the card's edge instead of wrapping or shortening (19 Dec screenshot).
                            // Two lines, not one (shot 60-home, 19 Dec): «6 ساعات و25 دقيقة» came out «6 ساعات و25 دقي…»
                            // beside the «بكرة 5:13 ص» chip. A countdown cut mid-word is worse than one that wraps.
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).semantics {
                                contentDescription = HomeProfileChrome.tr("فاضل على صلاة {next_label} {timer}", mapOf("next_label" to (next.label), "timer" to (timer)))
                            },
                        )
                    }
                }
                if (stack) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    title()
                } else Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start) {
                    title()
                }
            }
            val fraction = HomeTime.remaining(nowMs, state.previousAt?.toEpochMilli(), target)
            Spacer(Modifier.height(8.dp))
            if (fraction != null) {
                // The shared bar: gold elapsed, Mint remaining — the same
                // component and meaning as the worship screen.
                PrayerProgressBar(
                    onPhoto = true,
                    elapsedFraction = 1f - fraction,
                    description = HomeProfileChrome.tr("الوقت اللي عدى من الصلاة اللي فاتت لصلاة {next_label}", mapOf("next_label" to (next.label))),
                )
            } else Spacer(Modifier.height(6.dp))
            Spacer(Modifier.height(8.dp))
            val today = java.time.LocalDate.now(PrayerCalendar.EGYPT).dayOfWeek
            val occasion = HomePrayerText.liveLine(fastingTitle, today)
            Box(Modifier.fillMaxWidth().heightIn(min = 28.dp), contentAlignment = Alignment.CenterStart) {
                // The date keeps its slot (Muse, 2026-12-19: the card named a prayer and a countdown but never
                // said the weekday or the Hijri day). A fast or occasion line used to replace it here, so on
                // those days the card showed no date at all; the occasion now sits on the line underneath, at
                // the size it always had, instead of taking the date's place.
                val line = dateLine ?: occasion ?: place
                if (line != null) {
                    val parts = line.split(" · ", limit = 2)
                    Text(androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFF4B942))); append(parts[0]); pop()
                        if (parts.size > 1) { append(" · "); pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.White)); append(parts[1]); pop() }
                    }, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                }
            }
            if (dateLine != null && occasion != null) {
                // Muse, 2026-12-19 (design decisions, item 1): the occasion line copies the Ramadan line's style
                // exactly — size, weight, COLOUR and line height — instead of inventing a degree of its own. The
                // gold/white split it used to carry made it a second headline next to the date.
                Text(occasion, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal,
                    color = Color(0xFFBDE5D9).copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            }
            // Ramadan run-up (Ahmed, 2026-12-18): appears on its own within
            // 60 days of 1 Ramadan, hides in the month, returns yearly. The
            // card grows by this one line instead of squeezing the live line.
            ramadanLine?.let { ramadan ->
                // The Ramadan run-up stays (Ahmed approved it) but as a quiet second line: bold 13sp beside a
                // bold live line read as a second headline competing with it.
                Text(ramadan, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal,
                    color = Color(0xFFBDE5D9).copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            }
            Spacer(Modifier.height(12.dp))
        } else {
            // First run, cache still empty: the home is fetching the default place (Cairo unless one was
            // picked) with no location permission, so the card says that instead of asking for a city.
            Text(HomeProfileChrome.tr("مواقيت الصلاة"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                if (noTimesFailed) HomeProfileChrome.tr("المواقيت محتاجة نت أول مرة، وبعدها من المحفوظ.")
                else HomeProfileChrome.tr("بنجهّز مواقيت {place}…", mapOf("place" to (place?.takeIf { it.isNotBlank() } ?: HomeProfileChrome.tr("القاهرة")))),
                color = Color.White, fontSize = 15.sp)
            // Explicit retry, not a whole-card tap the text has to explain:
            // a 48dp-minimum button with its own label, separate from the fasting
            // line below it.
            if (noTimesFailed) Box(
                Modifier.padding(top = 10.dp).heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = .16f))
                    .clickable(onClick = onClick)
                    .semantics(mergeDescendants = true) { role = androidx.compose.ui.semantics.Role.Button }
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
    if (footer != null) {
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(FusionTokens.panelRadius))
                .background(if (LocalIsDark.current) p.night else p.cardSurface)
                .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
        ) { footer() }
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
            Row(Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget).clickable { onRow(target) }.padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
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
