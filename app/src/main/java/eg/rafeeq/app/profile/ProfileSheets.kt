package eg.rafeeq.app.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/* Bodies of the sources, official and privacy sheets (App.jsx 744-765, OfficialSources.jsx). Play variant. */

@Composable private fun body() = if (LocalIsDark.current) Color(0xFFCBD5E1) else Color(0xFF475569)
@Composable private fun link() = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.brand

@Composable private fun BackButton(onClose: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LocalRafeeq.current.brand).clickable(onClick = onClose).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text("رجوع لحسابي", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
    }
}

@Composable private fun Notice(text: String) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Surface(shape = RoundedCornerShape(16.dp), color = if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash.copy(alpha = 0.6f)) {
        Text(text, Modifier.fillMaxWidth().padding(12.dp), fontSize = 12.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.nile)
    }
}

@Composable
fun SourcesSheetBody(onClose: () -> Unit, openUrl: (String) -> Unit) {
    val link = link(); val c = body()
    @Composable fun L(t: String, u: String) = Text(t, Modifier.clickable { openUrl(u) }, fontSize = 12.sp, lineHeight = 28.sp, color = link, textDecoration = TextDecoration.Underline)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("رفيق مبادرة مستقلة، لا يمثل جهة حكومية أو بنكًا. دي مصادر قسم الأسعار، وباقي الأقسام تعرض المراجع الخاصة بها عند الحاجة.", fontSize = 12.sp, lineHeight = 28.sp, color = c)
        Column {
            Text("أسعار العملات", fontSize = 12.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = c)
            Text("جنيه: أسعار البنك المركزي وأسعار البنوك المعروضة. المصدر ووقت التحديث يظهران بجوار البيانات، والأسعار استرشادية.", fontSize = 12.sp, lineHeight = 28.sp, color = c)
            L("جنيه، أسعار العملات", "https://geneh.app/en/rates")
        }
        Column {
            Text("أسعار الدهب المحلي", fontSize = 12.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = c)
            Text("دليلك، بنقل سعر بيع آي صاغة للمشتري لعيارات18 و21 و24 والجنيه الدهب. ليس متوسط السوق ولا أفضل سعر مضمون. السعر لا يشمل المصنعية والدمغة، وقد يختلف عند التاجر. لا نستبدله بسعر عالمي محوّل.", fontSize = 12.sp, lineHeight = 28.sp, color = c)
            L("دليلك، بيانات الأسعار", "https://getdaleelak.com/ar/api")
        }
        Text("وقت التحديث هو وقت بيانات المصدر، مش وقت فتحك للتطبيق. السعر للمعلومة فقط، وليس توصية بالشراء أو البيع. اتأكد من البنك أو التاجر قبل أي معاملة.", fontSize = 12.sp, lineHeight = 28.sp, color = c)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LocalRafeeq.current.brand).clickable(onClick = onClose).padding(vertical = 8.dp), contentAlignment = Alignment.Center) { Text("رجوع لحسابي", fontSize = 14.sp, color = Color.White) }
    }
}

@Composable
fun OfficialSheetBody(onClose: () -> Unit, openUrl: (String) -> Unit, siteOrigin: String) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current; val c = body(); val link = link()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Notice(ProfileStaticCopy.INDEPENDENCE_AR)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(if (dark) p.brand else p.nile).clickable { openUrl("$siteOrigin/official-sources-play.html") }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.lucide_landmark), null, Modifier.size(18.dp), tint = Color.White)
            Text("جميع المصادر والمراجع المدمجة", Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Icon(painterResource(R.drawable.lucide_external_link), null, Modifier.size(14.dp), tint = Color.White)
        }
        Text("البوابات التالية مراجع عامة؛ وجود الرابط لا يؤكد حداثة الرسوم أو الإجراءات.", fontSize = 12.sp, lineHeight = 28.sp, color = c)
        ProfileStaticCopy.OFFICIAL_SOURCES.chunked(1).forEach { (row) ->
            val (d, ar, _) = row
            Surface(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { openUrl("https://$d/") }, shape = RoundedCornerShape(12.dp), color = Color.Transparent, border = BorderStroke(1.dp, pfLine())) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(ar, fontSize = 12.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = link)
                        Text(d, fontSize = 12.sp, color = link, style = TextStyle(textDirection = TextDirection.Ltr), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    }
                    Icon(painterResource(R.drawable.lucide_external_link), null, Modifier.size(14.dp), tint = link)
                }
            }
        }
        BackButton(onClose, Modifier.padding(top = 8.dp))
    }
}

@Composable
fun PrivacySheetBody(onClose: () -> Unit, openUrl: (String) -> Unit, siteOrigin: String) {
    val c = body(); val link = link(); val ink = pfInk()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Notice(ProfileStaticCopy.PRIVACY_IDENTITY)
        ProfileStaticCopy.PRIVACY_SECTIONS_PLAY.forEach { s ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                s.paragraphs.forEach { Text(it, fontSize = 12.sp, lineHeight = 28.sp, color = c) }
            }
        }
        Text("سياسة الخصوصية في المتصفح", Modifier.clickable { openUrl("$siteOrigin/privacy-play.html") }, fontSize = 12.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = link, textDecoration = TextDecoration.Underline)
        BackButton(onClose, Modifier.padding(top = 8.dp))
    }
}

/** Themes sheet body (App.jsx 731-743), Play variant. Locked themes preview nothing: tapping one shows the message. The Pro upsell dialog is not wired here yet. */
@Composable
fun ThemesSheetBody(
    appTheme: String, isPro: Boolean, grantedThemes: Set<String>, message: String, onPick: (String) -> Unit,
    onLockedTap: () -> Unit, proWall: @Composable () -> Unit = {}, startWall: Boolean = false,
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    var wall by remember { mutableStateOf(startWall) }
    Column {
        Text(if (isPro) "كل الثيمات مفتوحة لك." else "بعض الثيمات حصرية للمشتركين.", Modifier.padding(bottom = 12.dp), fontSize = 12.sp, color = pfMuted())
        AppThemes.all.chunked(2).forEach { row ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { th ->
                    val locked = th.proOnly && !isPro && th.id !in grantedThemes
                    val sel = appTheme == th.id
                    Surface(Modifier.weight(1f).clickable { if (locked) { wall = true; onLockedTap() } else onPick(th.id) }, shape = RoundedCornerShape(16.dp), color = Color.Transparent,
                        border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) p.brand else pfLine())) {
                        Row(Modifier.padding(12.dp).let { if (locked) it.alpha(0.6f) else it }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(th.preview.map { Color(it) }.let { if (it.size == 1) listOf(it[0], it[0]) else it })))
                            Text(th.label, Modifier.weight(1f), fontSize = 12.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = pfInk())
                            if (sel) Icon(painterResource(R.drawable.lucide_check_circle_2), null, Modifier.size(16.dp), tint = p.brand)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        // The locked theme is where Pro is actually withheld, so the card that offers it is the account screen's own.
        if (wall) proWall()
        if (message.isNotEmpty()) Text(message, Modifier.padding(top = 12.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (dark) p.brass else Color(0xFF8A6A2B))
    }
}
