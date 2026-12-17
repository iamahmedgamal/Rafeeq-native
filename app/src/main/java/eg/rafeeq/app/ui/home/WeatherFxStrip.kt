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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WeatherFxStrip(weather: WeatherNow?, usdRate: Double?, abroadActive: Boolean, usdStale: Boolean = false, onFx: () -> Unit = {}, onPlace: () -> Unit = {}) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val fxColor = if (dark) p.mint else p.brand
    // FlowRow, not Row: in English the rate reads «1 US dollar = 54.22 Egyptian pounds» and takes
    // 710px of the 1074px strip, which squeezed the weather to 217px and clipped it to «...12 القاهرة»
    // (60b-home-en, run 50162683892). Wrapping lets the rate drop to its own line when it does not
    // fit beside the weather, instead of eating the weather's width. Arabic still fits on one line.
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = RafeeqSpacing.xs),
        verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.SpaceBetween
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
        // Muse's ruling (18 Dec 2026): the English line translates the city too. The governorate table carries the
        // English name, the chrome dictionary carries the cities it knows, and anything else stays as it came.
        val cityShort = shownWeather?.city?.substringAfterLast('·')?.trim()?.takeIf { it.isNotBlank() }
        // The city is stored in Arabic (PrayerCityTables), so English mode printed «القاهرة 12°» in an
        // otherwise English strip. Two sources, in order: the governorate table's own English name,
        // then the chrome dictionary (HomeProfileChrome.tr) for cities it knows. Merge of both branches.
        val cityLabel = cityShort?.let { name ->
            if (eg.rafeeq.app.i18n.Strings.lang == "en") {
                eg.rafeeq.app.worship.PrayerCityTables.CITIES.firstOrNull { it.second == name }?.first
                    ?: HomeProfileChrome.tr(name)
            } else name
        }
        if (shownWeather != null && cityLabel != null) Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onPlace).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(painterResource(R.drawable.lucide_cloud_sun), null, tint = p.brand, modifier = Modifier.size(14.dp))
            Text("$cityLabel ${shownWeather.tempC}° ${shownWeather.label}" + if (shownWeather.stale) HomeProfileChrome.tr(" · آخر قراءة") else "", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Spacer(Modifier)
        val fxLabel = ExchangeDisplay.rateLabel(usdRate)
        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onFx).padding(horizontal = RafeeqSpacing.xs, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Icon(painterResource(R.drawable.lucide_dollar_sign), null, tint = fxColor, modifier = Modifier.size(11.dp))
            Text(if (fxLabel.isNotEmpty()) HomeProfileChrome.tr("1 دولار = {fxLabel} جنيه", mapOf("fxLabel" to (fxLabel))) + if (usdStale) HomeProfileChrome.tr(" · آخر سعر") else "" else HomeProfileChrome.tr("1 دولار = … جنيه"),
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (fxLabel.isNotEmpty()) fxColor else ink.copy(alpha = 0.55f), maxLines = 1, softWrap = false)
        }
    }
}
