package eg.rafeeq.app.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * Item 10 (2026-12-09): the home tile for the card of the day. Title + body only, clamped — no
 * source line, no link. The palette is a small accent bar, not a full-bleed colour.
 */
@Composable
fun DailyCardTile(card: DailyCard) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val accent = when (card.palette) {
        "sand" -> p.brass
        "sea" -> p.mint
        "night" -> if (dark) Color(0xFF94A3B8) else p.night
        else -> p.brand
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (dark) p.night2 else Color.White)
            .border(androidx.compose.foundation.BorderStroke(1.dp, if (dark) p.nightLine else p.line), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Spacer(Modifier.size(4.dp, 40.dp).clip(RoundedCornerShape(50)).background(accent))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("بطاقة اليوم", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFF94A3B8) else Color(0xFF475569))
            Text(card.title.take(24), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color.White else p.nile, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(card.body, fontSize = 12.sp, color = if (dark) Color(0xFFE2E8F0) else p.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
