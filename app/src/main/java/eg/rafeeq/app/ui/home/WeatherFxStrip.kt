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
@Composable
fun WeatherFxStrip(weather: WeatherNow?, usdRate: Double?, abroadActive: Boolean, usdStale: Boolean = false, onFx: () -> Unit = {}, onPlace: () -> Unit = {}) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val fxColor = if (dark) p.mint else p.brand
    Row(
        Modifier.fillMaxWidth().height(34.dp).padding(horizontal = RafeeqSpacing.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // No real reading, no weather end: a blank city/label is missing data,
        // not a place to print next to a degree figure. The local val also
        // smart-casts for the row below (a delegated state prop would not).
        val shownWeather = weather?.takeIf { it.city.isNotBlank() && it.label.isNotBlank() }
        // The weather and the rate used to size themselves intrinsically and split the row, so a normal
        // reading lost its tail to an ellipsis («سماء صافـ..» on the home screen, 17 Dec). The weather now
        // takes the width left after the rate, which is the side that can afford to be short.
        if (shownWeather != null) Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPlace).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(R.drawable.lucide_cloud_sun), null, tint = p.brand, modifier = Modifier.size(14.dp))
            Text("${shownWeather.city} ${shownWeather.tempC}° ${shownWeather.label}" + if (shownWeather.stale) HomeProfileChrome.tr(" · آخر قراءة") else "", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Spacer(Modifier.weight(1f))
        val fxLabel = ExchangeDisplay.rateLabel(usdRate)
        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onFx).padding(horizontal = RafeeqSpacing.sm, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Icon(painterResource(R.drawable.lucide_dollar_sign), null, tint = fxColor, modifier = Modifier.size(11.dp))
            Text(if (fxLabel.isNotEmpty()) HomeProfileChrome.tr("1 دولار = {fxLabel} جنيه", mapOf("fxLabel" to (fxLabel))) + if (usdStale) HomeProfileChrome.tr(" · آخر سعر") else "" else HomeProfileChrome.tr("1 دولار = … جنيه"),
                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (fxLabel.isNotEmpty()) fxColor else ink.copy(alpha = 0.55f), maxLines = 1, softWrap = false)
        }
    }
}
