package eg.rafeeq.app.worship.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.ui.kit.HorizonGauge
import eg.rafeeq.app.ui.kit.HorizonPhoto
import eg.rafeeq.app.ui.kit.HorizonScrim
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType

/**
 * «الأفق» on «صلاتك» (30 Dec 2026): the Muhammad Ali mosque at dusk behind a half-circle dial. The dial fills with the
 * time already gone since the last prayer, five dots mark the day's prayers (filled once prayed, from the log), and
 * the countdown sits in its bowl in large figures, with the adhan's own time under it.
 */
@Composable
internal fun PrayerDialHero(label: String, time: String, target: Long, elapsed: Float, prayed: Int,
                            hijri: String?, onElapsed: () -> Unit, clock: () -> Long) {
    val p = LocalRafeeq.current
    val now = eg.rafeeq.app.ui.home.homeClock(1_000L, clock)
    LaunchedEffect(target, now >= target) { if (now >= target) onElapsed() }
    val clockText = eg.rafeeq.app.ui.home.HomeTime.countdownMinutes(now, target)
    val words = eg.rafeeq.app.ui.home.HomeTime.countdown(now, target)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card)).background(p.night)) {
        HorizonPhoto(preset = R.drawable.prayer_bg_muhammad_ali)
        HorizonScrim(into = p.night)
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!hijri.isNullOrBlank()) Text(hijri, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center)
            HorizonGauge(
                fraction = elapsed, modifier = Modifier.padding(top = 10.dp), steps = 5, doneSteps = prayed,
                track = Color.White.copy(alpha = 0.22f), fill = p.brandLight, height = 150.dp, stroke = 9.dp,
            ) {
                Text(clockText, Modifier.clearAndSetSemantics {
                    contentDescription = WorshipChrome.tr("الوقت المتبقي حتى صلاة {label}", mapOf("label" to label)) + " " + words
                }, fontSize = 48.sp, lineHeight = RafeeqType.lineHeight(48.sp), fontWeight = FontWeight.Bold, color = Color.White,
                    style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr, fontFeatureSettings = "tnum"))
                Text(WorshipChrome.tr("فاضل على {label}", mapOf("label" to label)), fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold, color = p.brandLight)
            }
            if (time != "—") Text(WorshipChrome.tr("الأذان {time}", mapOf("time" to time)), Modifier.padding(top = 6.dp),
                fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.82f))
        }
    }
}
