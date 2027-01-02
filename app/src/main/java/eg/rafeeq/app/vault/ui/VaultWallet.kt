package eg.rafeeq.app.vault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.VaultChrome
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType

/** Days from today to an ISO expiry date, or null when there is none or it does not parse. Pure, for tests. */
internal fun vaultDaysLeft(expiryIso: String?, today: java.time.LocalDate = java.time.LocalDate.now()): Long? =
    expiryIso?.takeIf { it.isNotBlank() }?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
        ?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }

/**
 * «الأفق» (30 Dec 2026): a document in the vault is drawn as the card it is, in a wallet - a deep surface per kind,
 * the kind on top, the title large at the foot, and the expiry said in days when it is close. Nothing of the
 * document's content is drawn here; the photos stay behind «عرض».
 */
@Composable
fun VaultWalletFace(title: String, cat: String, photos: Int, expiryIso: String?, expiryText: String?) {
    val p = LocalRafeeq.current
    // One family per kind, all from the palette's own greens and night, so no kind looks like a warning.
    val tones = listOf(p.nile to p.brand, p.night to lerp(p.nile, p.brand, 0.35f), lerp(p.brand, p.night, 0.15f) to lerp(p.brand, p.brandLight, 0.55f), lerp(p.night, p.nile, 0.35f) to lerp(p.nile, p.night, 0.6f))
    val (from, to) = tones[(cat.hashCode() and 0x7fffffff) % tones.size]
    val days = vaultDaysLeft(expiryIso)
    Box(Modifier.fillMaxWidth().heightIn(min = 124.dp).clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
        .background(Brush.linearGradient(listOf(to, from)))) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(VaultChrome.tr(cat), Modifier.weight(1f), fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                    fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(painterResource(R.drawable.rf_account_lock), null, tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.heightIn(min = 18.dp))
            Text(title, fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.Bold,
                color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(VaultChrome.tr("{count} صورة", mapOf("count" to photos)), fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = Color.White.copy(alpha = 0.72f))
                when {
                    days != null && days in 0..30 -> Text(
                        if (days == 0L) VaultChrome.tr("بينتهي النهارده") else VaultChrome.tr("باقي {n} يوم", mapOf("n" to days)),
                        Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFB4A8)).padding(horizontal = 8.dp, vertical = 1.dp),
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
                        color = Color(0xFF5C1209))
                    days != null && days < 0 -> Text(VaultChrome.tr("منتهي"),
                        Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFB4A8)).padding(horizontal = 8.dp, vertical = 1.dp),
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
                        color = Color(0xFF5C1209))
                    !expiryText.isNullOrBlank() -> Text(VaultChrome.tr("ينتهي {date}", mapOf("date" to expiryText)), fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = Color.White.copy(alpha = 0.72f))
                }
            }
        }
    }
}
