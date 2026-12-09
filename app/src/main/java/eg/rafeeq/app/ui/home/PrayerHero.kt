package eg.rafeeq.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.worship.WorshipHelpers
import eg.rafeeq.app.worship.WorshipDateFormat
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/** HomeHub.jsx:201-226 "النهارده" card, prayer row. bg nile, rounded 20, px 16 / py 12. */
@Composable
fun PrayerHero(state: WorshipHelpers.DatedState?, place: String?, fastingTitle: String? = null, rows: TodayRows = TodayRows(), showPrayer: Boolean = true, onClick: () -> Unit = {}, onRow: (String) -> Unit = {}) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(20.dp)
    val brass = p.brass
    val next = state?.next
    // The card sits on the palette's teal wash, not on the nile paint: it is a card like every other card on
    // this screen, and the paint made it the loudest thing on the page. Text flips to ink on the light wash.
    val wash = if (dark) p.brand.copy(alpha = .15f) else p.mintWash
    val onWash = if (dark) Color.White else p.ink
    val onWashSub = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
    val brassInk = if (dark) p.brass else Color(0xFF8A6A2B)
    val divider = if (dark) p.nightLine else p.line
    if (!showPrayer && !rows.any) return
    Column(Modifier.fillMaxWidth().shadow(1.dp, shape).clip(shape).background(wash)) {
      if (showPrayer) Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text((if (next != null) "الصلاة الجاية" else "مواقيت الصلاة") + (if (!place.isNullOrBlank()) " · $place" else ""), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = onWashSub)
            Icon(painterResource(R.drawable.lucide_chevron_left), null, tint = onWashSub, modifier = Modifier.size(14.dp))
        }
        if (next != null) {
            val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360 // min-[360px] breakpoint
            val nameSp = if (narrow) 19.sp else 21.sp
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                if (narrow) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(next.label, fontSize = nameSp, fontWeight = FontWeight.ExtraBold, color = onWash, maxLines = 1)
                    next.minsLeft?.let { Text(WorshipDateFormat.remainingAr(it), fontSize = 12.sp, color = onWashSub, maxLines = 1) }
                } else Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(next.label, fontSize = nameSp, fontWeight = FontWeight.ExtraBold, color = onWash, maxLines = 1)
                    next.minsLeft?.let { Text(WorshipDateFormat.remainingAr(it), fontSize = 12.sp, color = onWashSub, maxLines = 1) }
                }
                // An unparsable cached time is unknown, not a dash: the hero simply does not print one.
                val nextTime = PrayerCalendar.formatPrayerTime(next.time)
                if (nextTime != "\u2014") Text(nextTime, fontSize = nameSp, fontWeight = FontWeight.ExtraBold, color = onWash, maxLines = 1)
            }
            val pr = state.progress
            if (pr != null) {
                val frac = (pr.pct.coerceIn(0, 100)) / 100f
                Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background((if (dark) p.brand.copy(alpha = .35f) else p.brand.copy(alpha = .18f)))
                    .semantics { contentDescription = "الوقت المنقضي حتى صلاة ${next.label}"; progressBarRangeInfo = ProgressBarRangeInfo(pr.pct.toFloat(), 0f..100f) }) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).clip(RoundedCornerShape(50)).background(brass))
                }
            }
            // Item 5 (2026-12-09): what is next after the prayer — tomorrow's fast, Ramadan, the white days —
            // reads on its own line under the progress bar, not as a chip in the header.
            if (fastingTitle != null) Text(fastingTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = brassInk, modifier = Modifier.padding(top = 8.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        } else Text("اضغط لعرض مواقيت الصلاة", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = onWash, modifier = Modifier.padding(top = 4.dp))
      }
      if (rows.any) Column(Modifier.fillMaxWidth().background(if (dark) p.night.copy(alpha = .35f) else Color.White.copy(alpha = .55f))) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
        val items = buildList<Triple<String, Int, Pair<Color, Pair<String, String?>>>> {
            rows.vaccine?.let { add(Triple("family", R.drawable.lucide_syringe, brassInk to ((if (it.monthsLeft <= 1) "تطعيم قرّب ميعاده" else "التطعيم القادم (بعد ${it.monthsLeft} شهور)") to it.member))) }
            rows.med?.let { add(Triple("family", R.drawable.lucide_pill, (if (dark) p.mint else p.brand) to ("ميعاد دوا" to "${it.name} (${it.dose})"))) }
            rows.trip?.let { add(Triple("services", R.drawable.lucide_file_text, brassInk to ("مشوار قادم" to it.name?.takeIf { n -> n.isNotEmpty() }))) }
        }
        items.forEachIndexed { i, (target, icon, rest) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
            Row(Modifier.fillMaxWidth().clickable { onRow(target) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(icon), null, tint = rest.first, modifier = Modifier.size(14.dp))
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    append(rest.second.first)
                    rest.second.second?.let { extra -> append(" "); pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = onWashSub)); append("· $extra"); pop() }
                }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onWash, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(painterResource(R.drawable.lucide_chevron_left), null, tint = onWashSub, modifier = Modifier.size(13.dp))
            }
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

/** utils/wirdResume.js wirdResumeLabel: cleanText(surahName, 40), and the audio ayah only when the resume audio is on this page. */
fun wirdResumeLabel(page: Int, surahName: String?, audioAyah: Int? = null, audioPage: Int? = null): String {
    if (page <= 0) return ""
    val surah = (surahName ?: "").replace(Regex("\\s+"), " ").trim().take(40)
    return (if (surah.isNotEmpty()) "صفحة $page · سورة $surah" else "صفحة $page") +
        (if (audioAyah != null && audioPage == page) " · آخر تلاوة آية $audioAyah" else "")
}

/** HomeHub.jsx:264-268 «كمّل وردك» row. Label is wirdResumeLabel (+ audio ayah when same page). */
@Composable
fun WirdResumeCard(page: Int, surahName: String?, audioAyah: Int? = null, audioPage: Int? = null, onClick: () -> Unit = {}) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(16.dp)
    val label = wirdResumeLabel(page, surahName, audioAyah, audioPage)
    Row(Modifier.fillMaxWidth().clip(shape).background(if (dark) p.night2 else Color.White).border(androidx.compose.foundation.BorderStroke(1.dp, if (dark) p.nightLine else p.line), shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text("كمّل وردك", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color.White else p.nile)
            Text(label, fontSize = 12.sp, color = if (dark) Color(0xFF94A3B8) else Color(0xFF475569), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Icon(painterResource(R.drawable.lucide_chevron_left), null, tint = if (dark) p.mint else p.brand, modifier = Modifier.size(16.dp))
    }
}
