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
 * Section order (Ahmed, 2026-12-11/12): best, metro, trains (قطارات مصر),
 * SuperJet, public transport, stands/microbuses last of the main sections —
 * then BRT, LRT and monorail. Stands and microbuses are one section, never
 * two chips for the same thing. Naming: «وايت باص» never «أبيض باص»;
 * «قطارات مصر» / «سكك حديد مصر» never «السكة الحديدية».
 */
internal val TRANSIT_SUBS = listOf(
    "best" to "الأفضل",
    "metro" to "المترو",
    "trains" to "القطارات",
    "intercity" to "سوبر جيت",
    "buses" to "النقل العام",
    "stands" to "مواقف وميكروباص",
    "brt" to "الترددي BRT",
    "lrt" to "قطار العاصمة",
    "monorail" to "المونوريل"
)

@Composable fun TransitScreen(nav: Nav, services: AppServices, initialSub: String? = null,
                              transitCommunity: TransitCommunityRepository? = null) {
    val ctx = LocalContext.current
    val repo = remember { TransitRepo.load(ctx) }
    var sub by rememberSaveable {
        mutableStateOf(when (initialSub) { "community", "microbus", "suggest" -> "stands"; else -> initialSub?.takeIf { s -> TRANSIT_SUBS.any { it.first == s } } } ?: "best")
    }
    ScreenScaffold("المواصلات", nav, scroll = false) {
        // Flexible section grid: 2 columns on narrow screens, 3 otherwise —
        // long labels («مواقف وميكروباص») never clip at 320dp.
        val sectionGrid: @Composable () -> Unit = {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth < 340.dp) 2 else 3
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TRANSIT_SUBS.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // maxLines = 2: «مواقف وميكروباص» in a third of
                            // 393dp cannot fit one line with breathing
                            // padding — it wraps inside its tile, never clips.
                            row.forEach { (k, l) -> Box(Modifier.weight(1f)) { TChip(l, sub == k, Modifier.fillMaxWidth(), maxLines = 2) { sub = k } } }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (sub == "trains") {
            // CRASH FIX (sweep 07-trains, process died): TrainsScreen is a
            // LazyColumn with fillMaxSize. Mounting it inside this screen's
            // verticalScroll Column measured it with infinite max height —
            // IllegalStateException at layout time, which SectionGuard's
            // composition-time runCatching cannot catch, so the whole app
            // died to the launcher. The trains section therefore gets a
            // bounded height (weight in a non-scrolling Column) and its
            // LazyColumn is the one scroller. Do not move it back inside
            // the verticalScroll branch below.
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                sectionGrid()
                Box(Modifier.weight(1f)) {
                    SectionGuard(sub) { eg.rafeeq.trains.TrainsScreenHost() }
                }
                // No fixed footer here: it sat over the second train card
                // and cut it (video 2026-12-14). The «الأسعار والمواعيد قد
                // تتغير» line is now the last item inside the trains list,
                // so it scrolls with the cards instead of covering them.
            }
        } else {
        // Scaffold already pads 16dp horizontally; a second 12dp here (plus card
        // 12dp) triple-padded and clipped the right edge. Only bottom clearance
        // for the floating R button remains.
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 102.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            sectionGrid()
            // Each section fails alone: a broken source shows its own
            // honest fallback, the section (and screen) never goes empty.
            SectionGuard(sub) {
            when (sub) {
                "best", "metro" -> MetroTab(repo, services.store)
                "buses" -> BusesTab(repo)
                "stands" -> {
                    HubsTab(repo, standsMode = true)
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
                else -> MetroTab(repo, services.store) // unknown sub-route lands on metro, never a stub
            }
            }
            // Polish (2026-12-10): the source names lived here — sources live only in
            // «مصادر المعلومات» in «حسابي». The generic warning stays; the pointer opens it.
            MutedText("الأسعار والمواعيد قد تتغير — اتأكد قبل السفر.")
        }
        }
    }
}

/**
 * Per-section failure isolation: if a section's source throws while
 * composing, that section alone degrades to an honest fallback card;
 * the tab row, other sections and the sources pointer stay alive, so
 * the transport section is never empty. Keyed by section so switching
 * tabs retries cleanly.
 */
@Composable
private fun SectionGuard(sectionKey: String, content: @Composable () -> Unit) {
    var failed by rememberSaveable(sectionKey) { mutableStateOf(false) }
    if (failed) {
        EmptyState(
            "القسم ده مش متاح دلوقتي",
            "حصلت مشكلة في تحميل القسم ده. جرّب قسم تاني أو ارجع بعد شوية."
        )
    } else {
        // Composition-time guard: catches synchronous source failures
        // (bad pack, missing asset) at first compose of the section.
        val result = runCatching { content() }
        if (result.isFailure) {
            LaunchedEffect(sectionKey) { failed = true }
            EmptyState(
                "القسم ده مش متاح دلوقتي",
                "حصلت مشكلة في تحميل القسم ده. جرّب قسم تاني أو ارجع بعد شوية."
            )
        }
    }
}
