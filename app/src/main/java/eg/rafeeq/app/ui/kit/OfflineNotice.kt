package eg.rafeeq.app.ui.kit

import eg.rafeeq.app.i18n.UiKitChrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.Connectivity
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.i18n.LanesChrome

/**
 * The offline banner and its details, legacy components/OfflineModeNotice.jsx. Two lists, both from
 * utils/onlineStatus.js: what keeps working from what is saved on the phone, and what waits for the network.
 */
object OfflineCopy {
    val banner get() = UiKitChrome.tr("مفيش نت دلوقتي. الأساسيات شغالة من المحفوظ على موبايلك.")
    val toggle get() = UiKitChrome.tr("إيه اللي شغال أوفلاين؟")
    val worksTitle get() = UiKitChrome.tr("شغال دلوقتي")
    val needsTitle get() = UiKitChrome.tr("بيستنى رجوع النت")
}

data class OfflineItem(val id: String, val tab: String, val label: String)

object OfflineEssentials {
    val works: List<OfflineItem> = listOf(
        OfflineItem("prayer", "worship", UiKitChrome.tr("مواقيت الصلاة من آخر جدول محفوظ")),
        OfflineItem("mushaf", "worship", UiKitChrome.tr("صفحات المصحف اللي نزّلتها قبل كده")),
        OfflineItem("adhkar", "worship", UiKitChrome.tr("الأذكار والمسبحة")),
        OfflineItem("transit", "transit", UiKitChrome.tr("المواصلات: مترو وقطارات ومواقف وخطوط")),
        OfflineItem("services", "services", UiKitChrome.tr("أدلة المصالح الحكومية والرسوم")),
        OfflineItem("products", "products", "دليل المنتجات"),
        OfflineItem("schools", "schools", "دليل المدارس"),
        OfflineItem("bills", "bills", UiKitChrome.tr("حاسبة الفواتير"))
    )

    val needsNet: List<OfflineItem> = listOf(
        OfflineItem("community", "community", "اسأل مجرب"),
        OfflineItem("ask", "ask", "اسأل رفيق"),
        OfflineItem("rates", "abroad", UiKitChrome.tr("أسعار العملات والدهب الحية")),
        OfflineItem("refresh", "worship", UiKitChrome.tr("تحديث المواقيت والطقس والبيانات الجديدة"))
    )

    fun worksFor(healthFeatures: Boolean): List<OfflineItem> = works + OfflineItem(
        "local", "expenses", UiKitChrome.tr("بياناتك على الموبايل: مصروفاتك والخزنة")
    )
}

@Composable
fun OfflineNotice(offline: Boolean, healthFeatures: Boolean = false, startExpanded: Boolean = false) {
    if (!offline) return
    val dark = LocalIsDark.current
    val amberInk = if (dark) androidx.compose.ui.graphics.Color(0xFFFDE68A) else androidx.compose.ui.graphics.Color(0xFF451A03)
    val amberBg = if (dark) androidx.compose.ui.graphics.Color(0x26F59E0B) else androidx.compose.ui.graphics.Color(0xFFFEF3C7)
    val amberLine = if (dark) androidx.compose.ui.graphics.Color(0x4DF59E0B) else androidx.compose.ui.graphics.Color(0xE6FCD34D)
    var open by remember { mutableStateOf(startExpanded) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().background(amberBg, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.lucide_wifi_off), null, tint = amberInk, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(8.dp))
            Text(LanesChrome.tr(OfflineCopy.banner), Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = amberInk)
        }
        Row(
            Modifier.background(amberBg, RoundedCornerShape(50)).clickable { open = !open }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.lucide_wifi_off), null, tint = amberInk, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
            Text(LanesChrome.tr(OfflineCopy.toggle), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = amberInk)
            Icon(
                painterResource(if (open) R.drawable.lucide_chevron_up else R.drawable.lucide_chevron_down), null,
                tint = amberInk, modifier = Modifier.size(12.dp)
            )
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().background(amberBg.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                Text(LanesChrome.tr(OfflineCopy.worksTitle), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) androidx.compose.ui.graphics.Color(0xFFA7F3D0) else androidx.compose.ui.graphics.Color(0xFF064E3B))
                Spacer(Modifier.height(4.dp))
                Chips(OfflineEssentials.worksFor(healthFeatures), strong = true, dark = dark)
                Spacer(Modifier.height(8.dp))
                Text(LanesChrome.tr(OfflineCopy.needsTitle), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) androidx.compose.ui.graphics.Color(0xFFFDE68A) else androidx.compose.ui.graphics.Color(0xFF78350F))
                Spacer(Modifier.height(4.dp))
                Chips(OfflineEssentials.needsNet, strong = false, dark = dark)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Chips(items: List<OfflineItem>, strong: Boolean, dark: Boolean) {
    // legacy lays these out as flex-wrap pills, not a stack of bars
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEach { item ->
            Text(
                LanesChrome.tr(item.label), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = when {
                    dark && strong -> androidx.compose.ui.graphics.Color(0xFFDFE9E6)
                    dark -> androidx.compose.ui.graphics.Color(0xFFC4D6D2)
                    strong -> androidx.compose.ui.graphics.Color(0xFF0B1C20)
                    else -> androidx.compose.ui.graphics.Color(0xFF40565B)
                },
                modifier = Modifier.background(
                    // A pill, not a card: it keeps its own fill so it stays visible on a card and on the page alike.
                    (if (dark) androidx.compose.ui.graphics.Color(0xFF0F292D) else androidx.compose.ui.graphics.Color.White)
                        .copy(alpha = if (strong) 1f else 0.7f),
                    RoundedCornerShape(50)
                )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

/** The banner with the live answer behind it, for the app shell. */
@Composable
fun OfflineNoticeHost(connectivity: Connectivity, healthFeatures: Boolean = false) {
    var offline by remember { mutableStateOf(connectivity.isOffline()) }
    DisposableEffect(connectivity) {
        val stop = connectivity.observe { offline = it }
        onDispose { stop() }
    }
    OfflineNotice(offline, healthFeatures)
}
