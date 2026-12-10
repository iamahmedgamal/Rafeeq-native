package eg.rafeeq.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.fx.ExchangeDisplay
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

data class WeatherNow(val city: String, val tempC: Int, val label: String)

/**
 * HomeHub.jsx:250-261, dec10 shape (.rf-thin-line): ONE thin line under the
 * prayer card — no fill, no border, no shadow, 34dp tall. The place + temperature
 * sit at one end, the dollar rate at the far end; each end is a button (place
 * opens prayer times, dollar opens travel/money). The labels shorten first and
 * the numbers are never cut: the place label ellipsises, the rate keeps its
 * full figure. When the place is not drawn, the rate still sits at the far end
 * (margin-inline-start: auto), never stranded at the start.
 *
 * Shown only when the abroad section is active AND a USD rate exists;
 * otherwise nothing is drawn. Item 3 (2026-12-09): both sides are tappable.
 */
@Composable
fun WeatherFxStrip(weather: WeatherNow?, usdRate: Double?, abroadActive: Boolean, onFx: () -> Unit = {}, onPlace: () -> Unit = {}) {
    if (!abroadActive || usdRate == null || !usdRate.isFinite() || usdRate <= 0) return
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val wide = LocalConfiguration.current.screenWidthDp >= 400 // min-[400px]
    val ink = if (dark) LocalRafeeq.current.paper else p.ink
    Row(
        Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (weather != null) Row(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPlace).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(R.drawable.lucide_cloud_sun), null, tint = p.brand, modifier = Modifier.size(14.dp))
            Text(weather.city + ": \u2066" + weather.tempC + "°C\u2069" + (if (wide) " · " + weather.label else ""), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Spacer(Modifier.weight(1f))
        val fxLabel = ExchangeDisplay.rateLabel(usdRate)
        // No usable rate: the rate end is left out entirely rather than showing an empty or placeholder figure.
        if (fxLabel.isNotEmpty()) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onFx).padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(painterResource(R.drawable.lucide_dollar_sign), null, tint = if (dark) p.mint else p.brand, modifier = Modifier.size(11.dp))
                Text("1 USD = $fxLabel ج.م", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand, maxLines = 1, softWrap = false)
            }
        }
    }
}
