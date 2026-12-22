package eg.rafeeq.app.cards

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.calmCard
import eg.rafeeq.app.ui.theme.calmCardAccent
import eg.rafeeq.app.ui.theme.calmCardMuted
import eg.rafeeq.app.ui.theme.calmCardText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * بطاقة اليوم: calm mint-wash card (Ahmed, 2026-12-14 — no yellow header over
 * the card, and no advice footer under a dua). The kind label and the attribution
 * follow the card's real kind via [DailyCardLabel]: a dua says «دعاء من السنة» with
 * its source, an ayah says «آية من القرآن» with surah:ayah, and only advice carries
 * «نصيحة من رفيق، مش حديث ولا آية». The dark-tile logo sits on the light wash in
 * both themes, per the brand rule — except on the ayah card, which carries no logo
 * (P3 item 5, 22 Dec); dua and advice keep it.
 *
 * [onShare], when given, adds the share affordance in the footer (the cards lane
 * shares the story image; format/save choices live under the card there).
 */
@Composable
fun DailyCardTile(card: DailyCard, onClick: (() -> Unit)? = null, onShare: (() -> Unit)? = null) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(RafeeqRadius.card)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(p.calmCard)
            .border(1.dp, p.dividerLine, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                DailyCardLabel.kindLabel(card), fontSize = RafeeqType.caption,
                fontWeight = FontWeight.Bold, color = p.calmCardAccent,
                modifier = Modifier.weight(1f),
            )
            // The logo lives up here, not in the footer: beside the
            // attribution it squeezed the source line until it wrapped with
            // a lone word on the second line. The ayah card (kind devotional)
            // carries no logo (P3 item 5, 22 Dec); dua and advice keep it.
            if (card.kind != "devotional") {
                Image(
                    painterResource(R.drawable.ic_rafeeq_logo), null,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(RafeeqRadius.small)),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        // Full text, never truncated: a dua cut at 3 lines with an ellipsis is a
        // broken dua. The card grows; the attribution below keeps its own lines.
        Text(card.title, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = p.calmCardText)
        Spacer(Modifier.height(4.dp))
        Text(card.body, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = p.calmCardText)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                DailyCardLabel.attribution(card), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = FontWeight.Medium, color = p.calmCardMuted,
                modifier = Modifier.weight(1f),
            )
            if (onShare != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(50))
                        .clickable(
                            onClickLabel = HomeProfileChrome.tr("مشاركة البطاقة كصورة"),
                            role = Role.Button,
                            onClick = onShare,
                        )
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.rf_share_2), null,
                        tint = p.calmCardAccent, modifier = Modifier.size(16.dp),
                    )
                    Text(HomeProfileChrome.tr("مشاركة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.calmCardAccent)
                }
            }
        }
    }
}
