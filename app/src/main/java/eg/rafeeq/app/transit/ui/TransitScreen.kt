package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.transit.TransitCommunityRepository
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.ui.kit.*

private val SUBS = listOf("metro" to "المترو", "community" to "المواقف", "buses" to "النقل العام", "brt" to "الترددي BRT", "lrt" to "قطار العاصمة", "monorail" to "المونوريل", "trains" to "القطارات", "intercity" to "سوبر جيت")

@Composable fun TransitScreen(nav: Nav, services: AppServices, initialSub: String? = null,
                              transitCommunity: TransitCommunityRepository? = null) {
    val ctx = LocalContext.current
    val repo = remember { TransitRepo.load(ctx) }
    var sub by remember { mutableStateOf(initialSub?.takeIf { s -> SUBS.any { it.first == s } } ?: "metro") }
    ScreenScaffold("المواصلات", nav, scroll = false) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(SUBS) { (k, l) -> TChip(l, sub == k) { sub = k } } }
            when (sub) {
                "metro" -> MetroTab(repo, services.store)
                // The live trains tab (ENR day board + seats + timetable) from the trains module.
                // The old static TrainsTab is no longer mounted.
                "trains" -> eg.rafeeq.trains.TrainsScreenHost()
                "buses" -> BusesTab(repo)
                "community" -> HubsTab(repo, transitCommunity)
                "brt" -> BrtTab(repo, services.store)
                "lrt", "monorail" -> key(sub) { LrtTab(repo, services.store, if (sub == "lrt") "lrt" else "monorail_east") }
                "intercity" -> IntercityTab(repo)
                else -> EmptyState("قيد البناء", "هذا القسم لم يُبنَ بعد")
            }
            // Polish (2026-12-10): the source names lived here — sources live only in
            // «مصادر المعلومات» in «حسابي». The generic warning stays; the pointer opens it.
            RfCard {
                MutedText("الأسعار والمواعيد قد تتغير — اتأكد قبل السفر. تفاصيل المصادر وطريقة التحقق في «مصادر المعلومات» في حسابي.")
                RfButton("افتح مصادر المعلومات", onClick = { nav.open("profile", "sources") })
            }
        }
    }
}
