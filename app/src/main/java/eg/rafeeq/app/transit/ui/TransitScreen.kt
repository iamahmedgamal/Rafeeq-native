package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.actionSoft
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.nav.UNIFIED_TRANSPORT_ROUTE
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

/** فتح البحث الموحّد: push جوه التاب، مش open — open بيمسح الستاك ويرجّع المستخدم لأول قسم. */
internal fun openUnifiedTransport(nav: Nav) {
    nav.push(UNIFIED_TRANSPORT_ROUTE)
}

internal fun isUnifiedTransportRoute(route: String?): Boolean = route == UNIFIED_TRANSPORT_ROUTE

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
    // حالة صفحة المواصلات بتتحفظ وهي متغطية بشاشة مرفوعة (البحث الموحّد): القسم المختار نفسه
    // عايش برّه فرع الوجهة، فالسكرول والاختيار بيرجعوا زي ما كانوا.
    val transportStateHolder = rememberSaveableStateHolder()
    // الاختيار اللي المستخدم عمله في مخطط الرحلة. مش نموذج بحث تاني وبيتبعت زي ما هو.
    var plannerFrom by rememberSaveable { mutableStateOf("") }
    var plannerTo by rememberSaveable { mutableStateOf("") }

    if (isUnifiedTransportRoute(initialSub)) {
        // الشاشة الموحّدة عندها LazyColumn بتاعها: لازم تاخد ارتفاع محدود، مش عمود السكرول بتاع المواصلات.
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxSize(),
            color = androidx.compose.material3.MaterialTheme.colorScheme.background,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
                    IconButton(onClick = { nav.back() }) {
                        Icon(
                            painter = painterResource(if (rtl) R.drawable.lucide_chevron_right else R.drawable.lucide_chevron_left),
                            contentDescription = TransitServicesChrome.tr("رجوع"),
                        )
                    }
                    Text(
                        text = TransitServicesChrome.tr("المواصلات"),
                        fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                UnifiedTransportScreen(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    initialFrom = if (sub == "planner") plannerFrom else "",
                    initialTo = if (sub == "planner") plannerTo else "",
                    initialDate = null,
                )
            }
        }
        return
    }

    // Scroll ownership, one owner per screen. Trains keeps the bounded layout it needs (its LazyColumn is the
    // scroller, see the note below); every other section hands scrolling to the scaffold, which already knows how
    // to scroll its content. Before this the scaffold got scroll = false and the sections carried their own
    // verticalScroll, and a swipe on the page background moved nothing (runner, 2026-12-16: five swipes, identical
    // bounds), so anything below the fold was unreachable.
    // bottomClearance stays at the scaffold default: this screen used to opt out and write its own
    // Spacer(84.dp), which is 12dp short of the scaffold's maxOf(96f, …) and put «اعرض الرحلات», «باقات المترو»
    // and «احسب تكلفة مشوارك» under the tab bar (Ahmed's video, 19 Dec). One screen computing its own clearance is
    // the bug; the scaffold owns it.
    // The trains section owns its own clearance: its list carries contentPadding(bottom = 110.dp) so the last
    // card scrolls clear of the Ask FAB. Leaving the scaffold's 96dp on as well stacked the two, and the list's
    // viewport stopped 96dp above the tab bar — a card cut mid-word over a blank band (review, 20 Dec: content
    // ended at 623.7dp with 106dp of nothing under it). Clearance is counted once, by whoever owns the scroll.
    transportStateHolder.SaveableStateProvider("transit") {
    ScreenScaffold(TransitServicesChrome.tr("المواصلات"), nav, scroll = (sub != "trains"), bottomClearance = (sub != "trains")) {
        // All eight sections stay visible in exactly three rows, every chip the same weight (Muse, 2026-12-19:
        // «شيل 1.85× وخليهم متساويين»). The old 1.85x on «المواقف» bought it one line at the price of two chips
        // that were visibly narrower than their neighbours in the same grid; the long label wraps to two lines
        // inside an equal chip instead, which is what the other long labels already do.
        val sectionGrid: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    TRANSIT_MAIN_SUBS.take(3),
                    TRANSIT_MAIN_SUBS.drop(3),
                    TRANSIT_SECONDARY_SUBS
                ).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (k, l) ->
                            Box(Modifier.weight(1f)) {
                                TChipWithIcon(
                                    TransitServicesChrome.tr(l),
                                    sub == k,
                                    Modifier.fillMaxWidth().height(72.dp),
                                    maxLines = 2,
                                    iconRes = when (k) {
                                        "metro" -> R.drawable.ic_transport_metro
                                        "trains" -> R.drawable.ic_transport_train
                                        "lrt", "monorail" -> R.drawable.ic_transport_lrt
                                        "buses", "intercity", "brt", "stands" -> R.drawable.ic_transport_bus
                                        else -> null
                                    }
                                ) { sub = k }
                            }
                        }
                    }
                }
            }
        }
        // Trip-planner banner above the grid in EVERY tab, trains included,
        // at a fixed 48dp: it used to exist only outside trains, so switching
        // tabs jumped the whole chip grid by its height (56dp measured).
        val plannerBanner: @Composable () -> Unit = {
            TripPlannerBanner(selected = sub == "planner") {
                sub = if (sub == "planner") "metro" else "planner"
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
            // The banner and the chips are the list's own first item now, so they scroll away and the trains get
            // the whole screen (Muse, 20 Dec). They used to be a fixed band above a Box that owned the rest, which
            // left the list a short window under a fixed block — Ahmed: «القايمة فوق ثابتة، فبعمل سكرول في الجزء
            // الصغير اللي من تحت ده بس».
            // Bounded height, not an unbounded scroll: the trains list is the one scroller and a fillMaxSize
            // LazyColumn inside a scroll measures with infinite max height and throws (07-trains died to the
            // launcher). weight(1f) inside this non-scrolling Column is what keeps that true.
            Box(Modifier.weight(1f)) {
                SectionGuard(sub) {
                    eg.rafeeq.trains.TrainsScreenHost(
                        header = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                plannerBanner()
                                sectionGrid()
                            }
                        },
                    )
                }
            }
            // No fixed footer here: it sat over the second train card and cut it (video 2026-12-14). The
            // «الأسعار والمواعيد قد تتغير» line is the last item inside the trains list, so it scrolls with the
            // cards instead of covering them.
        } else {
        // Full width: the scaffold's 16dp on both sides, no side lane and no
        // sideways shift for the floating R. Its bottom clearance is off for
        // this screen; the one clearance is the spacer at the end of this
        // scroll column below (84dp + this column's 12dp gap = the unified
        // 96dp total), so the last line (LRT included) can always scroll
        // clear of the button.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            UnifiedTransportBanner(onClick = { openUnifiedTransport(nav) })
            plannerBanner()
            sectionGrid()
            // Each section fails alone: a broken source shows its own
            // honest fallback, the section (and screen) never goes empty.
            SectionGuard(sub) {
            val repo = repoState
            if (repo == null) {
                LoadingState(TransitServicesChrome.tr("بنجهّز المواصلات…"))
            } else when (sub) {
                "planner" -> TripPlannerTab(
                    repo = repo,
                    onSelectionChanged = { from, to ->
                        plannerFrom = from
                        plannerTo = to
                    }
                )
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
                        // السطر اللي كان تحت العنوان («مش متاح لإن إعدادات الخادم مش موجودة») اتشال: سبب
                        // داخلي، والمستخدم مش عنده فعل يعمله — العنوان لوحده بيقول الحالة (21 Dec).
                        EmptyState(TransitServicesChrome.tr("افحص خط"))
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
            // No clearance spacer here any more: ScreenScaffold's bottomClearance owns it (see above).
        }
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

/**
 * Trip-planner entry (Ahmed, 17 Dec 2026): one destination, every recorded
 * way there, above the section grid without joining it. Fixed 48dp in every
 * tab so the grid never jumps. The old SmallButton wore brand teal text on a
 * 10% brand wash — 2.9:1 on dark, reading as disabled; now mint on Nile
 * Night (dark) / nile on the mint wash (light), both above 4.5:1, with a
 * direction chevron so it reads as an entry, not a heading.
 */
@Composable
private fun TripPlannerBanner(selected: Boolean, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val fill = when {
        selected -> p.brand
        dark -> p.nile
        else -> p.actionSoft
    }
    val ink = when {
        selected -> Color.White
        dark -> p.mint
        else -> p.nile
    }
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
            .background(fill).clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            TransitServicesChrome.tr("مخطط رحلة — عايز تروح فين؟"),
            color = ink, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            lineHeight = 19.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
        Icon(
            painterResource(if (rtl) R.drawable.lucide_chevron_left else R.drawable.lucide_chevron_right),
            contentDescription = null, tint = ink, modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * مدخل البحث الحيّ بين المدن (أحمد، ٢١ ديسمبر ٢٠٢٦). منفصل عن مخطط الرحلة المدمج وبرّه شبكة
 * الأقسام الثمانية: اللي عارف هو رايح فين يقارن قيام حقيقي من غير ما يختار شركة الأول.
 */
@Composable
private fun UnifiedTransportBanner(onClick: () -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val fill = if (dark) p.nile else p.actionSoft
    val ink = if (dark) p.mint else p.nile
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = TransitServicesChrome.tr("من مكان لمكان — قطارات وأتوبيسات"),
            color = ink,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 19.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
        Icon(
            painter = painterResource(if (rtl) R.drawable.lucide_chevron_left else R.drawable.lucide_chevron_right),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(18.dp),
        )
    }
}
