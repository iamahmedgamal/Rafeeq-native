package eg.rafeeq.app.ui.kit

import eg.rafeeq.app.ui.theme.RafeeqType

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
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The offline banner and its details, legacy components/OfflineModeNotice.jsx. Two lists, both from
 * utils/onlineStatus.js: what keeps working from what is saved on the phone, and what waits for the network.
 */
object OfflineCopy {
    const val banner = "مفيش نت دلوقتي. الأساسيات شغالة من المحفوظ على موبايلك."
    const val toggle = "إيه اللي شغال أوفلاين؟"
    const val worksTitle = "شغال دلوقتي"
    const val needsTitle = "بيستنى رجوع النت"
}

data class OfflineItem(val id: String, val tab: String, val label: String)

object OfflineEssentials {
    val works: List<OfflineItem> = listOf(
        OfflineItem("prayer", "worship", "مواقيت الصلاة من آخر جدول محفوظ"),
        OfflineItem("mushaf", "worship", "صفحات المصحف اللي نزّلتها قبل كده"),
        OfflineItem("adhkar", "worship", "الأذكار والمسبحة"),
        OfflineItem("transit", "transit", "المواصلات: مترو وقطارات ومواقف وخطوط"),
        OfflineItem("services", "services", "أدلة المصالح الحكومية والرسوم"),
        OfflineItem("products", "products", "دليل المنتجات"),
        OfflineItem("schools", "schools", "دليل المدارس"),
        OfflineItem("bills", "bills", "حاسبة الفواتير")
    )

    val needsNet: List<OfflineItem> = listOf(
        OfflineItem("community", "community", "اسأل مجرب"),
        OfflineItem("ask", "ask", "اسأل رفيق"),
        OfflineItem("rates", "abroad", "أسعار العملات والدهب الحية"),
        OfflineItem("refresh", "worship", "تحديث المواقيت والطقس والبيانات الجديدة")
    )

    fun worksFor(healthFeatures: Boolean): List<OfflineItem> = works + OfflineItem(
        "local", "expenses", "بياناتك على الموبايل: مصروفاتك والخزنة"
    )
}

@Composable
fun OfflineNotice(offline: Boolean, healthFeatures: Boolean = false, startExpanded: Boolean = false) {
    if (!offline) return
    val dark = LocalIsDark.current
    val pal = eg.rafeeq.app.ui.theme.LocalRafeeq.current
    val amberInk = if (dark) androidx.compose.ui.graphics.Color(0xFFFDE68A) else androidx.compose.ui.graphics.Color(0xFF451A03)
    val amberBg = if (dark) androidx.compose.ui.graphics.Color(0x26F59E0B) else androidx.compose.ui.graphics.Color(0xFFFEF3C7)
    val amberLine = if (dark) androidx.compose.ui.graphics.Color(0x4DF59E0B) else androidx.compose.ui.graphics.Color(0xE6FCD34D)
    var open by remember { mutableStateOf(startExpanded) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().background(amberBg, RoundedCornerShape(RafeeqRadius.row)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.lucide_wifi_off), null, tint = amberInk, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(HomeProfileChrome.tr(OfflineCopy.banner), Modifier.weight(1f), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = amberInk)
        }
        Row(
            Modifier.background(amberBg, RoundedCornerShape(50)).clickable { open = !open }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.lucide_wifi_off), null, tint = amberInk, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
            Text(HomeProfileChrome.tr(OfflineCopy.toggle), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = amberInk)
            Icon(
                painterResource(if (open) R.drawable.lucide_chevron_up else R.drawable.lucide_chevron_down), null,
                tint = amberInk, modifier = Modifier.size(12.dp)
            )
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().background(amberBg.copy(alpha = 0.6f), RoundedCornerShape(RafeeqRadius.row))
                    .padding(12.dp)
            ) {
                Text(HomeProfileChrome.tr(OfflineCopy.worksTitle), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.offlineInk)
                Spacer(Modifier.height(4.dp))
                Chips(OfflineEssentials.worksFor(healthFeatures), strong = true, dark = dark)
                Spacer(Modifier.height(8.dp))
                Text(HomeProfileChrome.tr(OfflineCopy.needsTitle), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.warningInk)
                Spacer(Modifier.height(4.dp))
                Chips(OfflineEssentials.needsNet, strong = false, dark = dark)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Chips(items: List<OfflineItem>, strong: Boolean, dark: Boolean) {
    // The palette already carries the light and dark value of each role, so the branches below name a role instead
    // of a colour: the two values a chip needed were the same two the palette already holds.
    val pal = eg.rafeeq.app.ui.theme.LocalRafeeq.current
    // legacy lays these out as flex-wrap pills, not a stack of bars
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEach { item ->
            Text(
                HomeProfileChrome.tr(item.label), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold,
                color = when {
                    dark && strong -> pal.hairlineSoft
                    dark -> pal.subtle
                    strong -> androidx.compose.ui.graphics.Color(0xFF0B1C20)   // exception: a chip ink no role names yet
                    else -> pal.muted
                },
                modifier = Modifier.background(
                    // A pill, not a card: it keeps its own fill so it stays visible on a card and on the page alike.
                    (if (dark) pal.surfaceMuted else androidx.compose.ui.graphics.Color.White)   // white is the card surface itself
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
    // A cold start asks the question before the system has bound a default network to the app, and a network callback
    // that failed to register leaves that first answer standing for the life of the process - which is how a phone on
    // working Wi-Fi kept reading «مفيش نت». Every return to the foreground asks again (Ahmed, build 460).
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, connectivity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) offline = connectivity.isOffline()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    OfflineNotice(offline, healthFeatures)
}
