package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.i18n.ProTravelChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.pro.ProCopy
import eg.rafeeq.app.pro.ProPolicy
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/*
 * Ports of ProLimitCard.jsx, ProGate.jsx, ProUpsell.jsx (dialog, lock icon, banner).
 * `gold` in the legacy classes (border-gold/40, bg-gold/10, text-gold) has no definition in the repo files I have
 * (no tailwind config), so I used --rf-gold / --c-brass #F4B942 from index.css. PLACEHOLDER until the real token is confirmed.
 */
private val GOLD = Color(0xFFF4B942)
private val BRASS = Color(0xFFF4B942)

@Composable private fun ink() = if (LocalIsDark.current) Color(0xFFE5E7EB) else LocalRafeeq.current.ink
@Composable private fun slate600() = if (LocalIsDark.current) Color(0xFFC4D6D2) else Color(0xFF40565B)

/** ProLimitCard: shown inline when a Free limit is reached. Never blocks anything. */
@Composable
fun ProLimitCard(text: String, health: Boolean, onSeePro: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(16.dp)
    Surface(modifier.fillMaxWidth(), color = GOLD.copy(alpha = 0.10f), shape = shape, border = BorderStroke(1.dp, GOLD.copy(alpha = 0.40f))) {
    Column(Modifier.padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Icon(painterResource(R.drawable.lucide_sparkles), null, Modifier.padding(top = 4.dp).size(15.dp), tint = GOLD)
            Text(text, Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = ink())
        }
        Button(onClick = onSeePro, Modifier.padding(top = 8.dp).heightIn(min = FusionTokens.actionHeight), shape = RoundedCornerShape(FusionTokens.actionRadius), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(containerColor = p.brand, contentColor = Color.White)) {
            Text(if (health) ProTravelChrome.tr("شوف رفيق Pro") else ProTravelChrome.tr("شوف المزايا"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
        }
    }
    }
}

/** ProGate: children when Pro, a loading state while checking, otherwise the locked card plus the subscription card slot. */
@Composable
fun ProGate(isPro: Boolean, loading: Boolean, title: String = ProTravelChrome.tr("ميزة رفيق Pro"), description: String = "", subscriptionCard: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    if (loading) { LoadingState(ProTravelChrome.tr("جاري التحقق من حالة الاشتراك...")); return }
    if (isPro) { content(); return }
    val dark = LocalIsDark.current; val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(color = eg.rafeeq.app.ui.theme.rafeeqCard(), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, GOLD.copy(alpha = if (dark) 0.30f else 0.40f)), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp).background(GOLD.copy(alpha = 0.15f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.lucide_lock), null, Modifier.size(22.dp), tint = GOLD)
                }
                Text(ProTravelChrome.tr("{title} — متاحة لباقة Pro", mapOf("title" to ProTravelChrome.tr(title))), Modifier.padding(top = 12.dp), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = ink(), textAlign = TextAlign.Center)
                if (description.isNotEmpty()) Text(description, Modifier.padding(top = 4.dp).widthIn(max = 384.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.title), color = slate600(), textAlign = TextAlign.Center)
                MutedText(ProTravelChrome.tr("بياناتك المحلية المحفوظة سابقاً آمنة ولن تُحذف، وستظهر فور تفعيل اشتراك Pro."), Modifier.padding(top = 8.dp))
            }
        }
        subscriptionCard()
    }
}

/** The upsell sheet body (ProUpsellHost's dialog content). Wrap in a Dialog at the call site; kept separate so it renders in tests. */
@Composable
fun ProUpsellCard(policy: ProPolicy, health: Boolean, onSubscribe: () -> Unit, onDismiss: () -> Unit) {
    val dark = LocalIsDark.current; val p = LocalRafeeq.current
    Surface(color = eg.rafeeq.app.ui.theme.rafeeqCard(), shape = RoundedCornerShape(24.dp), shadowElevation = 12.dp, modifier = Modifier.widthIn(max = 384.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.lucide_badge_check), null, Modifier.size(18.dp), tint = BRASS)
                    Text(ProTravelChrome.tr("رفيق Pro"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile)
                }
                IconButton(onClick = onDismiss, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.lucide_x), ProTravelChrome.tr("إغلاق"), Modifier.size(16.dp)) }
            }
            Text(ProTravelChrome.tr("الميزة دي ضمن رفيق Pro. الاشتراك من «حسابي»:"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink())
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ProCopy.benefits(policy.proDocuments, health).forEach { Text("• $it", fontSize = RafeeqType.caption, lineHeight = 24.sp, color = slate600()) }
            }
            Button(onClick = onSubscribe, Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight), shape = RoundedCornerShape(FusionTokens.actionRadius), contentPadding = PaddingValues(0.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)) {
                Box(Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight).background(Brush.linearGradient(listOf(p.nile, p.brand)), RoundedCornerShape(FusionTokens.actionRadius)), contentAlignment = Alignment.Center) {
                    Text(ProTravelChrome.tr("شوف الباقات"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
            TextButton(onClick = onDismiss, Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight), shape = RoundedCornerShape(FusionTokens.actionRadius),
                colors = ButtonDefaults.textButtonColors(containerColor = if (dark) p.night else p.paper, contentColor = slate600())) {
                Text(ProTravelChrome.tr("مش دلوقتي"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** ProLockIcon: nothing on the Play build. */
@Composable
fun ProLockIcon(upsellEnabled: Boolean, size: Int = 12) {
    if (!upsellEnabled) return
    Icon(painterResource(R.drawable.lucide_lock), ProTravelChrome.tr("رفيق Pro"), Modifier.size(size.dp), tint = BRASS)
}

/** ProBanner: top-of-account banner for Free users, direct APK only. */
@Composable
fun ProBanner(isPro: Boolean, loading: Boolean, upsellEnabled: Boolean, onClick: () -> Unit) {
    if (!upsellEnabled || loading || isPro) return
    val dark = LocalIsDark.current; val p = LocalRafeeq.current
    val shape = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color.Transparent, BRASS.copy(alpha = 0.15f))), shape).clickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.lucide_badge_check), null, Modifier.size(22.dp), tint = BRASS)
        Column(Modifier.weight(1f)) {
            Text(ProTravelChrome.tr("رفيق Pro"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile)
            Text(ProTravelChrome.tr("خزنة أكبر وثيمات حصرية ومزايا أكتر. شوف الباقات."), fontSize = RafeeqType.caption, color = slate600())
        }
    }
}
