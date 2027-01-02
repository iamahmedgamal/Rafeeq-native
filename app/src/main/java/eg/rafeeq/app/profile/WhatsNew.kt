package eg.rafeeq.app.profile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType

/**
 * «الجديد في رفيق» (Ahmed, 30 Dec 2026): once after an update, three things, an icon and a line each. Never on a fresh
 * install - that person has the first-run guide and nothing is "new" to them.
 *
 * To write the next one: replace [ITEMS] and move [RELEASE] to the first build that carries them. A phone that has
 * seen RELEASE or later is never shown it again; a build below RELEASE (the old site APK) never shows it at all.
 */
object WhatsNew {
    const val RELEASE = 553
    const val KEY = "whats_new_seen_build"

    data class Item(@DrawableRes val icon: Int, val title: String, val line: String)

    val ITEMS = listOf(
        Item(R.drawable.rf_prayer_sun, "شكل جديد لرفيق", "الرئيسية بقت بتورّيك الصلاة الجاية ومشوار يومك على صورة من مصر، في الفاتح والغامق."),
        Item(R.drawable.rf_transport_ticket, "رحلتك في تذكرة", "مواعيد الأتوبيسات والقطارات بقت كروت زي التذكرة: القيام والوصول والسعر في نظرة."),
        Item(R.drawable.rf_account_wallet, "الخزنة بقت محفظة", "كل مستند كارت لوحده، ومكتوب عليه فاضل كام يوم ويخلص."),
    )

    /** Pure rule, tested in WhatsNewTest. */
    fun shouldShow(currentBuild: Int, seenBuild: Int?, freshInstall: Boolean): Boolean =
        !freshInstall && currentBuild >= RELEASE && (seenBuild ?: 0) < RELEASE
}

@Composable
fun WhatsNewHost(store: KeyValueStore) {
    val context = LocalContext.current
    var open by remember {
        val seen = store.get(WhatsNew.KEY)?.toIntOrNull()
        val fresh = seen == null && runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(true)
        val show = WhatsNew.shouldShow(BuildConfig.VERSION_CODE, seen, fresh)
        // Written now, not on close: a crash while the sheet is open must not bring it back on every launch.
        if (seen == null || show) store.set(WhatsNew.KEY, BuildConfig.VERSION_CODE.toString())
        mutableStateOf(show)
    }
    if (!open) return
    Dialog(onDismissRequest = { open = false }) { WhatsNewPanel(onClose = { open = false }) }
}

@Composable
fun WhatsNewPanel(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Surface(
        modifier.widthIn(max = 384.dp).fillMaxWidth(),
        shape = RoundedCornerShape(RafeeqRadius.sheet),
        color = eg.rafeeq.app.ui.theme.rafeeqCard(),
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            Text(
                HomeProfileChrome.tr("الجديد في رفيق"),
                fontSize = RafeeqType.title, fontWeight = FontWeight.Bold,
                color = if (dark) Color.White else p.nile,
            )
            WhatsNew.ITEMS.forEach { item ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(RafeeqRadius.control))
                            .background(if (dark) p.night else p.mintWash),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(item.icon), contentDescription = null, tint = if (dark) p.brandLight else p.brand, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(HomeProfileChrome.tr(item.title), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.ink)
                        Text(
                            HomeProfileChrome.tr(item.line), fontSize = RafeeqType.caption,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            color = if (dark) p.subtle else p.muted,
                        )
                    }
                }
            }
            RfButton(HomeProfileChrome.tr("تمام"), onClick = onClose, modifier = Modifier.fillMaxWidth())
        }
    }
}
