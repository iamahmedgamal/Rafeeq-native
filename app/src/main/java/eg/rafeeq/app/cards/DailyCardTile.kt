package eg.rafeeq.app.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * بطاقة اليوم بالتصميم المتفق عليه: خلفية غامقة، عنوان «حاجة واحدة»،
 * سطر المحتوى، وفوتر «نصيحة من رفيق، مش حديث ولا آية» مع اللوجو.
 * The footer is part of the card, not decoration: it keeps advice from
 * ever being read as a hadith or an ayah.
 */
@Composable
fun DailyCardTile(card: DailyCard, onClick: (() -> Unit)? = null) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(p.nile)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text("حاجة واحدة", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brass)
        Spacer(Modifier.height(4.dp))
        // Full text, never truncated: a dua cut at 3 lines with an ellipsis is a
        // broken dua. The card grows; the footer below keeps its one-line guard.
        Text(card.title, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(card.body, fontSize = 14.sp, lineHeight = 24.sp, color = p.mint)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("نصيحة من رفيق، مش حديث ولا آية", fontSize = 11.sp, fontWeight = FontWeight.Medium,
                color = p.mint, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Image(painterResource(R.drawable.ic_rafeeq_logo), null,
                modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)))
        }
    }
}
