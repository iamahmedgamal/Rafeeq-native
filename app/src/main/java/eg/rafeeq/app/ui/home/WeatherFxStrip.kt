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
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType

data class WeatherNow(val city: String, val tempC: Int, val label: String, val stale: Boolean = false)

/**
 * Ahmed's thin line under the prayer card — no card, no fill, no border:
 * weather at the right end («الجيزة 15° غائم جزئياً» — the prayer city, HomeRoute resolves it), the dollar at the far
 * left end («1 دولار = 47.85 جنيه»), no timestamp. Place opens prayer times;
 * the dollar opens سفر وفلوس. The city ellipsises first; the rate figure is
 * never cut. The dollar is for guests too: HomeRoute asks for the rate with
 * no token when signed out, and the strip shows it as soon as a real rate
 * loads. Until then (loading, offline, empty cache) its place stays
 * reserved with «1 دولار = … جنيه» instead of vanishing silently.
 * Incomplete weather (blank city/label) is hidden, never a fake reading.
 */
@Composable
fun WeatherFxStrip(weather: WeatherNow?, usdRate: Double?, abroadActive: Boolean, usdStale: Boolean = false, usdUpdatedAt: Long? = null, onFx: () -> Unit = {}, onPlace: () -> Unit = {}) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val fxColor = if (dark) p.mint else p.brand
    // 48dp, not 34 (Muse, 2026-12-19: «شريط طقس/دولار ~40dp رغم أن الدولار يفتح سفر وفلوس»): the strip is the
    // only door to the Abroad screen and to the prayer place, and both its ends were 34dp tall — under the
    // grid's 48dp target. The row takes the target height and each end fills it, so the two doors are the size
    // of a door; the type inside is unchanged.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = RafeeqSpacing.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // No real reading, no weather end: a blank city/label is missing data,
        // not a place to print next to a degree figure. The local val also
        // smart-casts for the row below (a delegated state prop would not).
        val shownWeather = weather?.takeIf { it.city.isNotBlank() && it.label.isNotBlank() }
        // The strip shows the city alone, not «مصر · القاهرة»: with the country
        // prefix the weather end ran out of room on a 390dp screen and the
        // condition ellipsised («سماء صافـ..», 2026-12-17 screenshot). The
        // country is already known to the person reading their own city, and
        // dropping it frees ~45dp so «القاهرة 15° سماء صافية» and the dollar
        // rate both fit whole. Ellipsis stays only as a last resort for very
        // long city names / enlarged fonts.
        // City and condition go through the dictionary: the weather source
        // stores Arabic («القاهرة» / «سماء صافية») and the English strip
        // showed them raw and clipped (2026-12-17). A name outside the
        // dictionary no longer stays as-is — WeatherLatin falls back to a
        // known English name or Latin transliteration, so no governorate
        // or city can print Arabic in English (2026-12-18). The dollar
        // line is short in English ($1 = … EGP) so both ends fit whole
        // even at 320dp.
        val cityShort = shownWeather?.city?.substringAfterLast('·')?.trim()?.takeIf { it.isNotBlank() }
        val english = Strings.lang == "en"
        if (shownWeather != null && cityShort != null) Row(Modifier.weight(1f, fill = false).heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPlace).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(painterResource(R.drawable.lucide_cloud_sun), null, tint = p.brand, modifier = Modifier.size(14.dp))
            Text("${WeatherLatin.display(cityShort, english) { HomeProfileChrome.tr(it) }} ${shownWeather.tempC}° ${WeatherLatin.display(shownWeather.label, english) { HomeProfileChrome.tr(it) }}" + if (shownWeather.stale) HomeProfileChrome.tr(" · آخر قراءة") else "", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Spacer(Modifier.weight(1f))
        val fxLabel = ExchangeDisplay.rateLabel(usdRate)
        Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onFx).padding(horizontal = RafeeqSpacing.xs, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Text(dollarLine(fxLabel, usdUpdatedAt),
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (fxLabel.isNotEmpty()) fxColor else ink.copy(alpha = 0.55f), maxLines = 1, softWrap = false)
        }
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
private fun dollarLine(fxLabel: String, updatedAt: Long?): String {
    if (fxLabel.isEmpty()) return HomeProfileChrome.tr("سعر الدولار مش منشور")
    val hours = updatedAt?.let { (System.currentTimeMillis() - it) / 3_600_000.0 }
    return when {
        hours == null || hours < 48 -> HomeProfileChrome.tr("الدولار النهارده = {rate}", mapOf("rate" to fxLabel))
        hours < 96 -> {
            val day = java.time.Instant.ofEpochMilli(updatedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            // Short on purpose: this line shares one row with the city and the weather, and the long form pushed the
            // weather off the strip entirely (shot 60-home, 19 Dec). The date is what says the rate is not today's;
            // the words «منشور =» and the year add width and no information, and the currency is named once by the
            // «الدولار» in the row itself.
            HomeProfileChrome.tr(
                "آخر سعر {rate} · {date}",
                mapOf("rate" to fxLabel, "date" to eg.rafeeq.app.transit.DateFormat.travelDayShort(day)),
            )
        }
        else -> HomeProfileChrome.tr("سعر الدولار مش منشور")
    }
}
