package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.fx.ExchangeDisplay
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.weather.WeatherLatin
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

data class WeatherNow(val city: String, val tempC: Int, val label: String, val stale: Boolean = false)

/**
 * Ahmed's thin line under the prayer card — no card, no fill, no border:
 * weather at the right end («الجيزة 15° غائم جزئياً» — the prayer city, HomeRoute resolves it), the dollar at the far
 * left end («الدولار = 53.89 ج.م»), no timestamp. Place opens prayer times;
 * the dollar opens سفر وفلوس. The city ellipsises first; the rate figure is
 * never cut. The dollar is for guests too: HomeRoute asks for the rate with
 * no token when signed out, and the strip shows it as soon as a real rate
 * loads. Until then (loading, offline, empty cache) its place stays
 * reserved with «الدولار = … ج.م» instead of vanishing silently.
 * Incomplete weather (blank city/label) is hidden, never a fake reading.
 */
@Composable
fun WeatherFxStrip(weather: WeatherNow?, usdRate: Double?, abroadActive: Boolean, usdStale: Boolean = false, usdUpdatedAt: Long? = null, usdLoading: Boolean = false, onFx: () -> Unit = {}, onPlace: () -> Unit = {}, worshipActive: Boolean = true) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val fxColor = if (dark) p.mint else p.brand
    val entry = weather?.takeIf { it.city.isNotBlank() && it.label.isNotBlank() }
    val city = entry?.city?.substringAfterLast('·')?.trim()?.takeIf { it.isNotBlank() }
    val english = Strings.lang == "en"
    val fxLabel = ExchangeDisplay.rateLabel(usdRate)
    val rate = dollarLine(fxLabel, usdUpdatedAt, usdLoading)
    val weatherCell: @Composable (Modifier) -> Unit = { cell ->
        if (entry != null && city != null) {
            Row(cell.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.small)).clickable(enabled = worshipActive, onClick = onPlace),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(painterResource(R.drawable.rf_cloud_sun), null, tint = p.brandText, modifier = Modifier.size(16.dp))
                val place = WeatherLatin.display(city, english) { HomeProfileChrome.tr(it) }
                val condition = WeatherLatin.display(entry.label, english) { HomeProfileChrome.tr(it) }
                // One line, always (Ahmed, 24 Dec, D5-08): at 320 the strip stacked into two rows and the taller
                // card pushed «مصروفات» and «الخزنة» off the first screen. What changed (main, 25 Dec, from the
                // 320dp 1.5x frame) is HOW the row stays one line: it drops the least important part instead of
                // cutting a word. The condition goes first, then the place and its temperature; the dollar rate -
                // the figure that changes and that people open the strip for - is what always survives.
                val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val weatherText = (when {
                    fontScale >= 1.5f && abroadActive -> ""                    // the rate alone
                    fontScale >= 1.3f -> "$place ${entry.tempC}°"                // city + temperature
                    else -> "$place ${entry.tempC}° $condition"
                } + if (entry.stale) HomeProfileChrome.tr(" · آخر قراءة") else "")
                if (weatherText.isNotEmpty()) Text(weatherText,
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    fontWeight = FontWeight.Medium, color = ink,
                    // Clip, not Ellipsis: the content is chosen to fit at each scale, so the glyph that says «there
                    // is more» would mark a cut that is not there.
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Clip)
            }
        }
    }
    val fxCell: @Composable () -> Unit = {
        Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.small)).clickable(onClick = onFx)
            .padding(horizontal = RafeeqSpacing.xs), contentAlignment = Alignment.Center) {
            Text(rate, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = FontWeight.SemiBold, color = if (fxLabel.isNotEmpty()) fxColor else ink.copy(alpha = .80f))
        }
    }
    // One row at every width (Ahmed, 24 Dec, D5-08): the narrow branch stacked the two cells into two rows, which
    // made the strip twice as tall on a 320 screen and pushed the cards under it out of the first view. The weather
    // line takes the space it is given and truncates; the rate keeps its own width.
    Row(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
        if (entry != null && city != null && (!abroadActive || androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.5f)) weatherCell(Modifier.weight(1f))
        else Spacer(Modifier.weight(1f))
        if (abroadActive) fxCell()
    }
}

/**
 * The dollar end of the strip, in three states told apart by the rate's own date.
 *
 * A number without its date is a guess. The CBE publishes Sunday to Thursday, so every Saturday the newest
 * published rate is already more than 48 hours old: printed bare it reads as today's, and printed as «…» it reads as
 * a bug. Between 48 and 96 hours the rate is still shown — with the day it was published on the same line — and past
 * 96 hours, or with no rate at all, the strip says it is not published and stays visible.
 */
@Composable
private fun dollarLine(fxLabel: String, updatedAt: Long?, loading: Boolean = false): String {
    // "Not published" while the request is still in flight was a lie (21 Dec): the strip now says it is
    // loading, and only says "not published" once the load has finished without a rate.
    // A rate with no publication date is a number without a source date: it is hidden the same way an
    // unpublished one is, never printed bare as if it were today's.
    if (fxLabel.isEmpty() || updatedAt == null) {
        return if (loading) HomeProfileChrome.tr("بنجيب سعر الدولار…")
        else HomeProfileChrome.tr("سعر الدولار مش متاح دلوقتي")
    }
    val hours = (System.currentTimeMillis() - updatedAt) / 3_600_000.0
    // Ahmed, 19 Dec: «أنا مش عايز أعرف آخر سعر، عايز أعرف الجنيه بكام دولار… حاجة مختصرة جدا ما لهاش أي تفسيرات، لو
    // حد داس عليها يظهر له كل الحاجات». One short chip: the rate and nothing else. The date and the words that
    // explained it live in the sheet behind the tap, where they are wanted. A rate nobody has published for four days
    // is the one exception — that is not a short chip, it is an answer we do not have.
    return if (hours < 96) HomeProfileChrome.tr("الدولار = {rate} ج.م", mapOf("rate" to fxLabel))
    else HomeProfileChrome.tr("سعر الدولار مش متاح دلوقتي")
}

/**
 * What the dollar chip opens (Ahmed, 19 Dec): the rate, when it was published, where it came from, and the way into
 * «سفر وفلوس». The strip itself carries one short line and no explanations; the explanations are here, where he asked
 * for them. Gold is not duplicated on this sheet: it lives behind the button, in «سفر وفلوس», from Daleelak's feed.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FxDetailsSheet(usdRate: Double?, updatedAt: Long?, onClose: () -> Unit, onOpenAbroad: () -> Unit) {
    val p = LocalRafeeq.current
    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        containerColor = p.cardSurface,
        contentColor = p.onCardText,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(RafeeqSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
            Text(
                HomeProfileChrome.tr("الدولار"),
                fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading),
                fontWeight = FontWeight.Bold, color = p.onCardText,
            )
            val rate = ExchangeDisplay.rateLabel(usdRate)
            // No publication date, no number: the same rule the strip keeps.
            val showRate = rate.isNotEmpty() && updatedAt != null
            Text(
                if (!showRate) HomeProfileChrome.tr("سعر الدولار مش متاح دلوقتي")
                else HomeProfileChrome.tr("الدولار = {rate} ج.م", mapOf("rate" to rate)),
                fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display),
                fontWeight = FontWeight.Bold, color = if (!showRate) p.mutedText else p.brandText,
            )
            if (showRate && updatedAt != null) {
                val at = java.time.Instant.ofEpochMilli(updatedAt).atZone(java.time.ZoneId.of("Africa/Cairo"))
                Text(
                    HomeProfileChrome.tr("آخر تحديث: {date}", mapOf(
                        "date" to eg.rafeeq.app.transit.DateFormat.travelDayShort(at.toLocalDate()) +
                            " · " + at.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.US))
                    )),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.mutedText,
                )
                Text(
                    HomeProfileChrome.tr("جنيه، أسعار العملات") + " · geneh.app",
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.mutedText,
                )
            }
            eg.rafeeq.app.ui.kit.RfButton(
                text = HomeProfileChrome.tr("سفر وفلوس"),
                onClick = { onClose(); onOpenAbroad() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
