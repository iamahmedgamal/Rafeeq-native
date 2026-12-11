package eg.rafeeq.app.ui.home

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

data class WeatherNow(val city: String, val tempC: Int, val label: String)

/**
 * Ahmed's thin line under the prayer card — no card, no fill, no border:
 * «الجيزة 25° صافي» at one end, «1 دولار = 54.33 جنيه» at the far end, no
 * timestamp. Place opens prayer times; dollar opens سفر وفلوس. The city
 * ellipsises first; the rate figure is never cut. Weather shows whenever it
 * exists (it used to vanish with the abroad section); the dollar end shows
 * only when abroad is active and a usable rate exists.
 */
@Composable
fun WeatherFxStrip(weather: WeatherNow?, usdRate: Double?, abroadActive: Boolean, onFx: () -> Unit = {}, onPlace: () -> Unit = {}) {
    val showFx = abroadActive && usdRate != null && usdRate.isFinite() && usdRate > 0
    if (weather == null && !showFx) return
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val fxColor = if (dark) p.mint else p.brand
    Row(
        Modifier.fillMaxWidth().height(34.dp).padding(horizontal = RafeeqSpacing.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (weather != null) Row(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPlace).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(R.drawable.lucide_cloud_sun), null, tint = p.brand, modifier = Modifier.size(14.dp))
            Text("${weather.city} ${weather.tempC}° ${weather.label}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Spacer(Modifier.weight(1f))
        if (showFx) {
            val fxLabel = ExchangeDisplay.rateLabel(usdRate!!)
            if (fxLabel.isNotEmpty()) Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onFx).padding(horizontal = RafeeqSpacing.sm, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                Icon(painterResource(R.drawable.lucide_dollar_sign), null, tint = fxColor, modifier = Modifier.size(11.dp))
                Text("1 دولار = $fxLabel جنيه", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = fxColor, maxLines = 1, softWrap = false)
            }
        }
    }
}
