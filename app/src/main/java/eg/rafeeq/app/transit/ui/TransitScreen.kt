package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.transit.TransitCommunityRepository
import eg.rafeeq.app.transit.TransitRepo
import eg.rafeeq.app.transit.TransitWiringLogic
import eg.rafeeq.app.ui.kit.*

/**
 * Section structure settled 2026-12-11: Ahmed's six first — trains, SuperJet,
 * metro, public transport, microbus+stands, suggest-a-line («افحص خط») as its
 * own section — then BRT, LRT and monorail after the six.
 */
private val SUBS = listOf(
    "trains" to "القطارات",
    "intercity" to "سوبر جيت",
    "metro" to "المترو",
    "buses" to "النقل العام",
    "community" to "الميكروباصات والمواقف",
    "suggest" to "افحص خط",
    "brt" to "الترددي BRT",
    "lrt" to "قطار العاصمة",
    "monorail" to "المونوريل"
)

@Composable fun TransitScreen(nav: Nav, services: AppServices, initialSub: String? = null,
                              transitCommunity: TransitCommunityRepository? = null) {
    val ctx = LocalContext.current
    val repo = remember { TransitRepo.load(ctx) }
    var sub by rememberSaveable {
        mutableStateOf(initialSub?.takeIf { s -> SUBS.any { it.first == s } } ?: "trains")
    }
    ScreenScaffold("المواصلات", nav, scroll = false) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(SUBS) { (k, l) -> TChip(l, sub == k) { sub = k } } }
            when (sub) {
                "metro" -> MetroTab(repo, services.store)
                // The live trains tab (ENR day board + seats + timetable) from the trains module.
                // The old static TrainsTab is no longer mounted.
                "trains" -> eg.rafeeq.trains.TrainsScreenHost()
                "buses" -> BusesTab(repo)
                "community" -> HubsTab(repo)
                "suggest" -> {
                    // Own section, guarded on a real repository: with no Firebase
                    // config the lane passes null and the section says so plainly
                    // instead of carrying add/confirm/report controls that cannot save.
                    val community = transitCommunity
                    if (community != null) {
                        val user = services.auth.user
                        CommunityTransitCard(
                            repo, community,
                            canWrite = TransitWiringLogic.canWrite(user?.uid, user?.email)
                        )
                    } else {
                        EmptyState(
                            "افحص خط",
                            "اقتراح الخطوط مش متاح في النسخة دي لإن إعدادات الخادم مش موجودة فيها."
                        )
                    }
                }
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
