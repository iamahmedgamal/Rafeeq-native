package eg.rafeeq.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Prayer card on the licensed Al-Azhar night photograph
 * (drawable-nodpi/al_azhar_night.jpg; provenance in assets/licenses).
 * A dark Nile scrim protects text over dashboard photos. The spoken countdown
 * stays in the current language. The visual clock gets an independent line. A
 * one secondary line (date, occasion, Ramadan run-up) ellipsises instead of
 * growing the card. Aspect: the agreed photo crop is 1200x498 (2.41:1), but
 * the card's height is content-governed, so its ratio varies with width
 * (~2.58:1 at 361dp wide, taller on narrow screens) — forcing 2.41:1
 * would either clip the Ramadan line or re-crop the photograph, so the
 * crop stays BottomCenter and only sky is ever lost.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PrayerHero(state: WorshipHelpers.DatedState?, place: String?, fastingTitle: String? = null, rows: TodayRows = TodayRows(), showPrayer: Boolean = true, noTimesFailed: Boolean = false, onClick: () -> Unit = {}, onRow: (String) -> Unit = {}, dateLine: String? = null, footer: (@Composable () -> Unit)? = null, onRetry: () -> Unit = onClick, cacheWarning: String? = null) {
    val p = LocalRafeeq.current
    // One material for the whole card, and in the night theme it is the card surface, not p.night (main, 25 Dec,
    // from the «بعد» frames): the page behind is the night family, so a p.night card had no edge and the band under
    // the progress bar read as sitting on the page instead of inside the card. Light keeps p.night exactly as
    // approved; dark takes the card role, which is the same surface every other card on this screen uses.
    val cardBase = if (LocalIsDark.current) p.card else p.night
    val shape = RoundedCornerShape(FusionTokens.panelRadius)
    // The floating R is a fixed circle at the physical right (Ahmed: «الـR العائم ده عادي وثابت»), and at a
    // large text size the card grows tall enough to reach it (main, 25 Dec, from the 2.0x frame). From 1.5x up the
    // card's bottom strip reserves the circle's column instead of letting the date run under it.
    val fabGuard = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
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
    // Muse (brief 464) keeps her layout: the date sits UNDER the image. What broke in 465 was the strip's colour,
    // not the placement - a white band (cardFill in light) beside a #F4F7F6 page read as the page. So the strip is
    // now the card's own material: the same 0xFF07131B the card is drawn on, one clip for both, and
    // the card's own secondary-text treatment (white for the line, the same mint 85% the occasion already uses).
    // No shadow (Muse, 24 Dec, D4-05): the other three cards on this screen are flat, and a lifted hero beside
    // three flat ones read as a different material rather than a different importance. The card keeps its own
    // colour and its own clip, which is what separated it in the first place.
    // In the night theme the card's base is p.night and the page behind it is the same family, so the card had no
    // edge at all (main, 25 Dec, from the ten-shot review: «الكارت مش منفصل بصريًا»). The palette already carries
    // the hairline it uses on night surfaces, p.nightLine: one 1dp ring in the dark only, so the card is a card
    // again and the light theme keeps the flat, borderless material it was approved with.
    Column(
        Modifier.fillMaxWidth().clip(shape).background(cardBase)
            .then(if (LocalIsDark.current) Modifier.border(1.dp, p.nightLine, shape) else Modifier)
    ) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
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
      val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
      val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
      val wideText = fontScale >= 1.3f || maxWidth < 280.dp || noTimesFailed
      val photoSideReserve = if (wideText) 0.dp else maxWidth * 0.28f
      if (showPrayer) {
          // The photograph is the whole rectangular card's background, not a separate pane.
          // Center-crop equally from either edge only when necessary; never bias a subject to
          // one side or add photo-only height. The content below determines the card's size.
          val isDefaultPhoto = bgBitmap == null && (bgPreset == null || bgPreset == R.drawable.al_azhar_night)
          val photoLift = if (isDefaultPhoto) androidx.compose.ui.graphics.ColorFilter.colorMatrix(
              androidx.compose.ui.graphics.ColorMatrix().apply {
                  setToScale(1.65f, 1.65f, 1.65f, 1f)
                  this[0, 4] = 18f
                  this[1, 4] = 18f
                  this[2, 4] = 18f
              }
          ) else null
          if (bgBitmap != null) {
              Image(bitmap = bgBitmap, contentDescription = null, contentScale = ContentScale.Crop,
                  alignment = Alignment.Center, modifier = Modifier.matchParentSize())
          } else {
              Image(painter = painterResource(bgPreset ?: R.drawable.al_azhar_night),
                  contentDescription = null, contentScale = ContentScale.Crop,
                  alignment = Alignment.Center, colorFilter = photoLift, modifier = Modifier.matchParentSize())
          }
          // Arabic text reads from the physical right, and English from the left. Only that
          // reading zone is darkened; the opposite side retains the architecture. A large
          // font / narrow card uses the full-width high-contrast variant, without text shrink.
          val ink = Color(0xFF041C22)
          Box(Modifier.matchParentSize().background(
              when {
                  wideText -> Brush.horizontalGradient(listOf(ink.copy(alpha = 0.84f), ink.copy(alpha = 0.90f)))
                  rtl -> Brush.horizontalGradient(0f to ink.copy(alpha = 0.10f),
                      0.28f to ink.copy(alpha = 0.82f), 1f to ink.copy(alpha = 0.92f))
                  else -> Brush.horizontalGradient(0f to ink.copy(alpha = 0.92f),
                      0.72f to ink.copy(alpha = 0.82f), 1f to ink.copy(alpha = 0.10f))
              }
          ))
          Box(Modifier.matchParentSize().background(
              Brush.verticalGradient(0f to Color.Transparent, 0.70f to Color.Transparent,
                  1f to ink.copy(alpha = 0.42f))
          ))
      }
      Column(Modifier.fillMaxWidth()) {
      if (showPrayer)
        Column(Modifier.fillMaxWidth().heightIn(min = 108.dp).clickable(enabled = !noTimesFailed, onClick = onClick).padding(horizontal = 20.dp)
            .padding(end = photoSideReserve)) {
        Spacer(Modifier.height(12.dp))
        if (next != null) {
            val nowMs = homeClock(1000L) { System.currentTimeMillis() }
            val target = next.at.toEpochMilli()
            val timer = HomeCountdown.words(nowMs, target)
            val nextTime = PrayerCalendar.formatPrayerTime(next.time, key = next.key).let { raw ->
                if (raw != "—" && state != null && next.dateKey != state.todayKey)
                    HomeProfileChrome.tr("بكرة {it}", mapOf("it" to raw)) else raw
            }
            val name: @Composable () -> Unit = {
                // Through the dictionary (main, 28 Dec 2026): the name was drawn raw, so English mode showed
                // «الفجر» while HomeProfileChrome.en had carried "Fajr" all along. A translation the code never
                // asks for is the same defect as a missing one.
                Text(HomeProfileChrome.tr(next.label), fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display),
                    fontWeight = FontWeight.Bold, color = Color.White)
            }
            // 13sp/600 (Muse, 24 Dec): the appointment is a label beside the prayer's name, not a second heading -
            // at title size it competed with «الفجر» and its gold sat far from the column that names it.
            val appointment: @Composable () -> Unit = {
                if (nextTime != "—") Text(nextTime, fontSize = RafeeqType.label,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFFFD78A))
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) { name(); appointment() }
            // A label over the timer (Ahmed, 24 Dec, D4-07): a bare 08:10:29 under the prayer name is a number
            // nobody asked for - the eye cannot tell whether it counts up or down, or what it is counting to.
            Text(
                HomeProfileChrome.tr("فاضل على الأذان"),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = FontWeight.Medium, color = p.mint.copy(alpha = 0.85f),
            )
            // Animate the value only when the displayed minutes actually change,
            // not on every 1-second clock tick; a small optical settle, not a loop.
            val countdownWords = HomeTime.countdownWords(nowMs, target)
            val environment = eg.rafeeq.app.ui.kit.rememberMotionEnvironment()
            val suppressMotion = eg.rafeeq.app.ui.kit.RafeeqMotion.reduced() ||
                !environment.resumed || environment.powerSave || environment.touchExploration
            val previousWords = remember { androidx.compose.runtime.mutableStateOf(countdownWords) }
            val settle = remember { androidx.compose.animation.core.Animatable(1f) }
            val settleSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.smoothSpec<Float>(160)
            androidx.compose.runtime.LaunchedEffect(countdownWords, suppressMotion) {
                val changed = eg.rafeeq.app.ui.kit.MotionPolicy.timeIndicatorChanged(
                    previousWords.value, countdownWords, suppressMotion,
                )
                previousWords.value = countdownWords
                settle.snapTo(if (changed) 0f else 1f)
                if (changed) settle.animateTo(1f, settleSpec)
            }
            Text(
                // In words, not a stopwatch (main, 25 Dec): «5 س 56 د». The full hh:mm:ss stays in the
                // accessibility description below, where it costs nobody a second of decoding.
                countdownWords,
                fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading),
                fontWeight = FontWeight.SemiBold, color = p.mint,
                // No forced LTR here any more: the line is Arabic words with numbers in it («5 س 56 د»), and a
                // left-to-right direction reorders it. The accessibility description keeps the full stopwatch.
                modifier = Modifier.graphicsLayer {
                    // No measure/layout changes, no motion of the target or hero.
                    translationY = 2.dp.toPx() * (1f - settle.value)
                }.clearAndSetSemantics {
                    contentDescription = HomeProfileChrome.tr("فاضل على صلاة {next_label} {timer}", mapOf("next_label" to next.label, "timer" to timer))
                },
            )
            // A cached countdown remains useful offline, but must not read as
            // the selected city/method when the cache belongs to another request.
            if (cacheWarning != null) Text(
                cacheWarning, fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                color = Color.White, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
        } else {
            // First run, cache still empty: the home is fetching the default place (Cairo unless one was
            // picked) with no location permission, so the card says that instead of asking for a city.
            Text(HomeProfileChrome.tr("مواقيت الصلاة"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                if (noTimesFailed) HomeProfileChrome.tr("المواقيت مش متاحة دلوقتي. اتأكد من النت وحاول تاني.")
                else HomeProfileChrome.tr("بنجهّز مواقيت {place}…", mapOf("place" to (place?.takeIf { it.isNotBlank() } ?: HomeProfileChrome.tr("القاهرة")))),
                color = Color.White, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.body)
            // Explicit retry, not a whole-card tap the text has to explain:
            // a 48dp-minimum button with its own label, separate from the fasting
            // line below it.
            if (noTimesFailed) Box(
                Modifier.padding(top = 10.dp).heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(Color.White.copy(alpha = .16f))
                    .clickable(onClick = onRetry)
                    .semantics(mergeDescendants = true) { role = androidx.compose.ui.semantics.Role.Button }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(HomeProfileChrome.tr("حاول تاني"), color = Color.White, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            ramadanLine?.let { ramadan ->
                // The Ramadan run-up wraps instead of ellipsising (Ahmed, 24 Dec, 200% on 390dp): «فاضل 46 يوم على
                // رمضان» was cut to «فاضل 46 يوم على رم…» at a large text size.
                Text(ramadan, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Bold,
                    color = p.mint, maxLines = 2,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            Spacer(Modifier.height(20.dp))
        }
        // The bar takes the card's width, edge to edge, under the whole text block (main, 25 Dec, from the
        // independent review, item 2): it used to live inside the text column, which carries a 140dp reserve for
        // the photograph, so it measured 49% of the card and read as cut rather than as a design. It is outside
        // that reserve now - 20dp from each card edge, the card's own padding, and nothing else.
        state?.next?.let { barNext ->
            val barFraction = HomeTime.remaining(
                homeClock(1000L) { System.currentTimeMillis() },
                state?.previousAt?.toEpochMilli(),
                barNext.at.toEpochMilli(),
            )
            if (barFraction != null) {
                PrayerProgressBar(
                    elapsedFraction = 1f - barFraction,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onPhoto = true,
                    description = HomeProfileChrome.tr("الوقت اللي عدى من الصلاة اللي فاتت لحد صلاة {next_label}", mapOf("next_label" to (barNext.label))),
                )
            }
        }
      }
      run {
          val today = java.time.LocalDate.now(PrayerCalendar.EGYPT).dayOfWeek
          val occasion = HomePrayerText.liveLine(fastingTitle, today)
          // One secondary line only (P3 item 2, 22 Dec): date, occasion and the Ramadan run-up join the
          // same band instead of stacking up to three lines under the progress bar. The Ramadan part joins
          // only when the prayer itself is showing; on first run (next == null) it keeps its own line above.
          val ramadanPart = ramadanLine?.takeIf { showPrayer && next != null }
          if (dateLine != null || occasion != null || ramadanPart != null) {
              // Two rows, not one sentence (main, 23 Dec, from Ahmed's words in the video: «الزحمه دي كلها ليه
              // مش مترتبه»). The date, the occasion and the Ramadan run-up used to be joined with « · » into a
              // single line that had to be shrunk to fit and still ellipsized at 320dp. The date and the Ramadan
              // count now share the first row, the occasion takes a line of its own under it, and nothing has to
              // be fitted down to stay inside the band. The clip above still protects the card's corners if the
              // band grows.
              Column(
                  Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(bottomStart = FusionTokens.panelRadius, bottomEnd = FusionTokens.panelRadius))
                      // The date and Friday occasion remain over the same image, not on a separate opaque strip.
                      .then(if (showPrayer) Modifier else Modifier.background(cardBase))
                      // The floating R is a fixed circle at the physical right (Ahmed: «الـR العائم ده عادي
                      // وثابت»), and at a large text size the card grows tall enough to reach it: at 2.0x on 320dp
                      // the circle sat over the right end of «الجمعة · 16 رجب 1448» (main, 25 Dec, from the frame).
                      // The strip keeps its 16dp inset but reserves the circle's column from 1.5x up - the 44dp
                      // circle plus 12dp of air - so the date, the Ramadan pill and the occasion never run under it.
                      .padding(start = if (fabGuard) 56.dp else 20.dp, end = 20.dp + photoSideReserve, top = 8.dp, bottom = 10.dp),
              ) {
                  // The band stacks at a large text size (Ahmed, 24 Dec, measured at 200% on 390dp): the date and
                  // the Ramadan pill shared one row, and the pill — squeezed into what the date left — drew
                  // «فاضل 46 يوم على رمض..» with its own 8dp padding collapsed. A row of two things that both grew
                  // was never going to hold; stacked, each keeps its own width and the pill keeps its padding.
                  val stackBand = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
                  val dateText: @Composable () -> Unit = {
                      if (dateLine != null) Text(
                          dateLine, Modifier,
                          fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp),
                          fontWeight = FontWeight.SemiBold, color = Color.White,
                          maxLines = 2,
                      )
                  }
                  val ramadanPill: @Composable () -> Unit = {
                      if (ramadanPart != null) Text(
                          ramadanPart,
                          Modifier
                              .clip(RoundedCornerShape(50))
                              // A stronger wash in the dark theme (main, 25 Dec): mint on an 18% mint pill was
                              // grey on grey at night, and the Ramadan run-up is the one line on the card that
                              // asks the person to prepare for something.
                              .background(p.mint.copy(alpha = if (LocalIsDark.current) 0.30f else 0.18f))
                              .padding(horizontal = 8.dp, vertical = 2.dp),
                          fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp),
                          fontWeight = FontWeight.Bold, color = p.mint,
                          // Two lines, no ellipsis: the pill grows with the text instead of eating «رمضان».
                          maxLines = 2,
                      )
                  }
                  if (dateLine != null || ramadanPart != null) {
                      if (stackBand) {
                          Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                              dateText(); ramadanPill()
                          }
                      } else {
                          // A row of two things that both grow cannot hold at every width (Ahmed's screenshot,
                          // 24 Dec, 320dp at 1.3): the date sat on weight(1f) beside the pill, the pill took its
                          // own width first, and what was left of the date was narrower than «الخميس» - Compose
                          // broke the word («الخ» / «مي») and its last letter ran past the band. The 1.5 stacking
                          // threshold below was a hand-picked number that answered a different case. FlowRow asks
                          // the width instead of the scale: the date takes what it needs, the pill keeps its own
                          // width and drops to the next line when the row is full. Nothing is squeezed, ever.
                          FlowRow(
                              Modifier.fillMaxWidth(),
                              horizontalArrangement = Arrangement.spacedBy(8.dp),
                              verticalArrangement = Arrangement.spacedBy(4.dp),
                          ) { dateText(); ramadanPill() }
                      }
                  }
                  if (occasion != null) Text(
                      occasion,
                      Modifier.padding(top = 2.dp),
                      fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp),
                      fontWeight = FontWeight.SemiBold, color = p.brass,
                      // No cap and no ellipsis (main, 25 Dec): «جمعة مباركة · متتنساش سورة الكهف» was cut to an
                      // ellipsis at a large text size, and a sentence that ends in «…» reads as broken, not short.
                  )
              }
          }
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
                // In dark the strip's fill IS the screen colour, so the weather and dollar line floated with
                // no edge at all (21 Dec, Ahmed's video). One hairline, the same token the cards use.
                .border(
                    BorderStroke(1.dp, if (LocalIsDark.current) p.nightLine else p.line),
                    RoundedCornerShape(FusionTokens.panelRadius),
                )
                // One inset only (Ahmed, 22 Dec: the frame read too big). The footer content brings its own
                // spacing, so the box adds a hairline of breathing room instead of a second full inset.
                .padding(horizontal = RafeeqSpacing.md, vertical = 6.dp),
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
        rows.trip?.let { add(Triple("services", R.drawable.rf_services_file_text, calmInk to (HomeProfileChrome.tr("مشوار قادم") to it.name?.takeIf { n -> n.isNotEmpty() }))) }
        rows.expiring?.let { (kind, days) ->
            val label = if (days == 0L) HomeProfileChrome.tr("{kind} بتنتهي النهارده", mapOf("kind" to kind))
            else HomeProfileChrome.tr("{kind} هتنتهي بعد {n} يوم", mapOf("kind" to kind, "n" to days))
            // One ink for every row (the rows can sit on the hero band, where a warning colour would not read).
            add(Triple("vault", R.drawable.rf_services_shield_check, calmInk to (label to HomeProfileChrome.tr("جدّدها بدري"))))
        }
        rows.yesterday?.let { add(Triple("expenses", R.drawable.rf_account_wallet, calmInk to (HomeProfileChrome.tr("مصاريف امبارح") to it))) }
    }
    Column(Modifier.fillMaxWidth().then(if (onBand) Modifier.background(p.nile.copy(alpha = .35f)) else Modifier)) {
        items.forEachIndexed { i, (target, icon, rest) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(if (onBand) p.mint.copy(alpha = .25f) else if (dark) p.nightLine else p.line))
            if (!onBand) {
                // «الأفق» (30 Dec): a full row with an icon tile, the line at body size and its detail under it.
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable { onRow(target) }.padding(horizontal = RafeeqSpacing.lg, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(eg.rafeeq.app.ui.kit.Hz.surface2), contentAlignment = Alignment.Center) {
                        Icon(painterResource(icon), null, tint = eg.rafeeq.app.ui.kit.Hz.iconInk, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(rest.second.first, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                            fontWeight = FontWeight.SemiBold, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        rest.second.second?.let { extra -> Text(extra, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                            color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Icon(painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right), null, tint = sub, modifier = Modifier.size(16.dp))
                }
            } else
            Row(Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget).clickable { onRow(target) }.padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(icon), null, tint = rest.first, modifier = Modifier.size(16.dp))
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    append(rest.second.first)
                    rest.second.second?.let { extra -> append(" "); pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = RafeeqType.caption, fontWeight = FontWeight.Normal, color = sub)); append("· $extra"); pop() }
                }, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(painterResource(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right), null, tint = sub, modifier = Modifier.size(12.dp))
            }
        }
    }
}

data class NextTrip(val name: String?)
/**
 * «رفيق النهارده» (30 Dec 2026): the lines under the prayer hero. Local only, no network, no AI: the next errand, the
 * vault document closest to running out (kind and days, never its title), and yesterday's spending in the morning.
 */
data class TodayRows(
    val trip: NextTrip? = null,
    /** Kind of the vault document and the days left, 0..30. */
    val expiring: Pair<String, Long>? = null,
    /** Yesterday's spending, already formatted («230 ج.م»); null when nothing was spent or it is past noon. */
    val yesterday: String? = null,
) {
    val any get() = trip != null || expiring != null || yesterday != null
}
