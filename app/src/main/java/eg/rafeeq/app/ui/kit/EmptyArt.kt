package eg.rafeeq.app.ui.kit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.rafeeqCard

/**
 * The small drawing an empty screen gets instead of words alone (Ahmed, 30 Dec 2026). One drawing for all of them, so
 * they read as one family: a soft wash, a blank card with two faint lines, the brass dot from the logo's destination,
 * and a brand-green badge carrying the one glyph that says which kind of empty this is. Drawn from the palette, so it
 * follows the theme and dark mode with no second set of pictures.
 */
enum class EmptyArt(@DrawableRes val glyph: Int) {
    BOX(R.drawable.rf_community_inbox),
    SEARCH(R.drawable.rf_search),
    ROUTE(R.drawable.rf_transport_route),
    WALLET(R.drawable.rf_account_wallet),
    CHAT(R.drawable.rf_community_message_circle),
    PLACE(R.drawable.rf_transport_map_pin),
}

@Composable
fun EmptyIllustration(art: EmptyArt, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val wash = if (dark) p.brandLight.copy(alpha = 0.12f) else p.mintWash
    val card = rafeeqCard()
    val edge = if (dark) p.nightLine else p.line
    val faint = (if (dark) Color.White else p.nile).copy(alpha = if (dark) 0.18f else 0.14f)
    val badge = if (dark) p.brandLight else p.brand
    Box(modifier.size(width = 120.dp, height = 88.dp).clearAndSetSemantics {}) {
        Canvas(Modifier.size(width = 120.dp, height = 88.dp)) {
            val u = size.width / 120f
            drawCircle(wash, radius = 38f * u, center = Offset(60f * u, 46f * u))
            val tl = Offset(30f * u, 20f * u)
            val sz = Size(60f * u, 48f * u)
            drawRoundRect(card, tl, sz, CornerRadius(10f * u))
            drawRoundRect(edge, tl, sz, CornerRadius(10f * u), style = Stroke(1.5f * u))
            drawLine(faint, Offset(40f * u, 36f * u), Offset(76f * u, 36f * u), 4f * u, StrokeCap.Round)
            drawLine(faint, Offset(40f * u, 46f * u), Offset(64f * u, 46f * u), 4f * u, StrokeCap.Round)
            drawCircle(p.brass, radius = 4f * u, center = Offset(28f * u, 16f * u))
            drawCircle(badge, radius = 15f * u, center = Offset(86f * u, 64f * u))
        }
        // The glyph sits on the badge: centre (86, 64) of the 120 x 88 frame, 16dp icon. Absolute, because the Canvas
        // does not mirror in RTL and the glyph must stay on its badge.
        Icon(
            painterResource(art.glyph), null,
            tint = if (dark) p.night else Color.White,
            modifier = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x = 78.dp, y = 56.dp).size(16.dp),
        )
    }
}
