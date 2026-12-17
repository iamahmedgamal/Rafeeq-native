package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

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
 * Section order (Ahmed, 2026-12-15, superseding 2026-12-11/12): «الأفضل» is
 * gone for good — it was only the metro under another name. The main
 * sections keep their stable order, metro first and stands/microbuses last
 * of them; BRT (الترددي), the capital train (قطار العاصمة) and the monorail
 * sit below them in their own row, always visible rather than behind a
 * «المزيد» tap, so no section hides and navigation does not change shape.
 * Stands and microbuses are one section, never two chips for the same
 * thing. Naming: «وايت باص» never «أبيض باص»; «قطارات مصر» /
 * «سكك حديد مصر» never «السكة الحديدية».
 */
internal val TRANSIT_MAIN_SUBS = listOf(
    "metro" to "المترو",
    "trains" to "القطارات",
    "intercity" to "سوبر جيت",
    "buses" to "النقل العام",
    "stands" to "مواقف وميكروباص"
)
internal val TRANSIT_SECONDARY_SUBS = listOf(
    "brt" to "الترددي BRT",
    "lrt" to "قطار العاصمة",
    "monorail" to "المونوريل"
)
internal val TRANSIT_SUBS = TRANSIT_MAIN_SUBS + TRANSIT_SECONDARY_SUBS

@Composable fun TransitScreen(nav: Nav, services: AppServices, initialSub: String? = null,
                              transitCommunity: TransitCommunityRepository? = null) {
    val ctx = LocalContext.current
    // First entry reads/parses both bundled transit JSON files: on IO,
    // never on Main. Null = still loading; the section grid (and the
    // trains tab, which needs no repo) stay usable meanwhile, and
    // re-entry hits the process cache inside load().
    val repoState by produceState<TransitRepo?>(initialValue = null, ctx) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            TransitRepo.load(ctx.applicationContext)
        }
    }
    var sub by rememberSaveable {
        // "best" was the metro's old name: an old route still lands on the
        // metro, it just never shows a chip of its own again.
        mutableStateOf(when (initialSub) { "community", "microbus", "suggest" -> "stands"; "best" -> "metro"; else -> initialSub?.takeIf { s -> TRANSIT_SUBS.any { it.first == s } } } ?: "metro")
    }
    // Scroll ownership, one owner per screen. Trains keeps the bounded layout it needs (its LazyColumn is the
    // scroller, see the note below); every other section hands scrolling to the scaffold, which already knows how
    // to scroll its content. Before this the scaffold got scroll = false and the sections carried their own
    // verticalScroll, and a swipe on the page background moved nothing (runner, 2026-12-16: five swipes, identical
    // bounds), so anything below the fold was unreachable.
    ScreenScaffold(TransitServicesChrome.tr("المواصلات"), nav, scroll = (sub != "trains"), bottomClearance = (sub != "trains")) {
        // All eight sections stay visible in exactly three rows. The
        // stands/microbuses label is the only long one, so its row gives it
        // 1.85x the width of «النقل العام» instead of squeezing it into a
        // third of the screen and wrapping it onto two lines. Row weights
        // mirror with layout direction, and no start/end padding is added
        // here, so the outer margins stay symmetric in Arabic and English.
        val sectionGrid: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    TRANSIT_MAIN_SUBS.take(3),
                    TRANSIT_MAIN_SUBS.drop(3),
                    TRANSIT_SECONDARY_SUBS
                ).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (k, l) ->
                            Box(Modifier.weight(if (k == "stands") 1.85f else 1f)) {
                                TChip(
                                    TransitServicesChrome.tr(l),
                                    sub == k,
                                    Modifier.fillMaxWidth().height(48.dp),
                                    maxLines = if (k == "stands") 1 else 2
                                ) { sub = k }
                            }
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
                // Muse (18 Dec 2026): the planner banner is not drawn on this tab, so the section chips
                // started 56dp higher here than on every other tab and jumped when you switched. The
                // banner's height is reserved, so the grid sits at the same place on all eight sections.
                Spacer(Modifier.height(56.dp))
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
        // Scaffold already pads 16dp horizontally and carries the one bottom
        // clearance for the floating R button; a second 102dp here doubled the
        // blank tail at the end of every transit section (Muse review, 16 Dec).
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Trip planner entry (Ahmed, 17 Dec 2026): one destination, every
            // recorded way there. It sits above the section grid without
            // joining it, so the locked section order stays exactly as it was.
            SmallButton(
                TransitServicesChrome.tr("مخطط رحلة — عايز تروح فين؟"),
                onClick = { sub = if (sub == "planner") "metro" else "planner" },
                modifier = Modifier.fillMaxWidth(), filled = sub == "planner"
            )
            sectionGrid()
            // Each section fails alone: a broken source shows its own
            // honest fallback, the section (and screen) never goes empty.
            SectionGuard(sub) {
            val repo = repoState
            if (repo == null) {
                LoadingState(TransitServicesChrome.tr("بنجهّز المواصلات…"))
            } else when (sub) {
                "planner" -> TripPlannerTab(repo)
                "metro" -> MetroTab(repo, services.store)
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
                            TransitServicesChrome.tr("افحص خط"),
                            TransitServicesChrome.tr("اقتراح الخطوط مش متاح في النسخة دي لإن إعدادات الخادم مش موجودة فيها.")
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
            MutedText(TransitServicesChrome.tr("الأسعار والمواعيد قد تتغير — اتأكد قبل السفر."))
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
            TransitServicesChrome.tr("القسم ده مش متاح دلوقتي"),
            TransitServicesChrome.tr("حصلت مشكلة في تحميل القسم ده. جرّب قسم تاني أو ارجع بعد شوية.")
        )
    } else {
        // Composition-time guard: catches synchronous source failures
        // (bad pack, missing asset) at first compose of the section.
        val result = runCatching { content() }
        if (result.isFailure) {
            LaunchedEffect(sectionKey) { failed = true }
            EmptyState(
                TransitServicesChrome.tr("القسم ده مش متاح دلوقتي"),
                TransitServicesChrome.tr("حصلت مشكلة في تحميل القسم ده. جرّب قسم تاني أو ارجع بعد شوية.")
            )
        }
    }
}
