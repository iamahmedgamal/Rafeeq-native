package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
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

@OptIn(ExperimentalLayoutApi::class)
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

    if (isUnifiedTransportRoute(initialSub)) {
        // الشاشة الموحّدة عندها LazyColumn بتاعها: لازم تاخد ارتفاع محدود، مش عمود السكرول بتاع المواصلات.
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxSize(),
            color = androidx.compose.material3.MaterialTheme.colorScheme.background,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(FusionTokens.actionHeight).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
                    eg.rafeeq.app.ui.kit.RfAction(
                        text = TransitServicesChrome.tr("رجوع"),
                        onClick = { nav.back() },
                        family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet,
                        iconOnly = true,
                        iconRes = if (rtl) R.drawable.rf_chevron_right else R.drawable.rf_chevron_left,
                    )
                    Text(
                        text = TransitServicesChrome.tr("المواصلات"),
                        fontSize = RafeeqType.title, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                UnifiedTransportScreen(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    initialFrom = "",
                    initialTo = "",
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
    // Trains is its own screen now (Ahmed, 21 Dec 2026 — the locked design): its own 52dp bar and a back that
    // returns to this grid, instead of a section mounted under the grid. The scaffold's header and the section
    // chips belong to the sections view, so trains renders outside it and every other section keeps the grid.
    if (sub == "trains") {
        // The trains screen owns its own scroller and publishes its offset, but it no longer sits under the
        // scaffold that used to say so. Without this the shell keeps whatever range the previous screen left
        // behind, decides the screen "fits", and the R button disappears from a screen the person is standing on
        // (main, 21 Dec 2026 — the three design shots had no R at all).
        androidx.compose.runtime.DisposableEffect(Unit) {
            eg.rafeeq.app.ui.home.FabScroll.known.value = false
            onDispose { }
        }
        androidx.compose.material3.Surface(
            Modifier.fillMaxSize(),
            color = androidx.compose.material3.MaterialTheme.colorScheme.background,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
        ) {
            SectionGuard("trains") {
                eg.rafeeq.trains.TrainsScreenHost(onBack = { sub = "metro" })
            }
        }
        return
    }
    transportStateHolder.SaveableStateProvider("transit") {
    ScreenScaffold(TransitServicesChrome.tr("المواصلات"), nav) {
        // All eight sections stay visible, in their fixed order, metro first (Ahmed, 2026-12-15/19).
        val sectionGrid: @Composable () -> Unit = {
            // Tiles in fixed 3/2/3 rows (P3, 22 Dec): every tile is one third of
            // the row, so the middle row's two tiles are the same width as their
            // neighbours above and below — the empty third slot stays empty
            // instead of stretching the two tiles to fill it. A hairline divider
            // separates the five main sections from the three secondary ones
            // (BRT / capital train / monorail), the grouping the order already
            // carries. Selected = wash + 1.5 border + heavier weight, as every
            // selection in the app. The banner above stays a card: it is an
            // entrance to another screen, not a section choice.
            val p = LocalRafeeq.current
            // Two rows of four, one grid (main, 23 Dec, final): the eight sections were 3/2/3 with a divider between
            // the five and the three, and the middle row's two tiles sat centred inside a three-tile width, so the
            // screen read as unsymmetric beside a header that spans the full width. Four and four gives every tile
            // the same width and the same height, no short row, no gap at either side, and no rule cutting the grid
            // into two groups. The tile's selected border is drawn inside its own bounds, so selecting one never
            // changes its size.
            val allSections = TRANSIT_MAIN_SUBS + TRANSIT_SECONDARY_SUBS
            // Two columns at 320, four from 390 up (muse, 24 Dec, revised): 2 x 138 + 12 = 288 is the content width
            // at 320, and every label fits on its own line at full width. The four-column grid only fitted there by
            // auto-shrinking the label to about 74%, which took 13sp down to 9.6sp - below the readable floor and a
            // silent cancellation of the person's own font scale. A taller grid beats a tile that fits by making its
            // text unreadable, so the shrink is gone from these tiles and the column count carries the fit instead.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The column count follows the NARROWER of two constraints, the width and the font scale (muse, 24 Dec).
            //
            // The breakpoint is derived, not chosen. A 16-character label at 13sp needs about 115dp of text width on
            // one line, so about 57.5dp per line when it takes two, and a tile gives its own width minus 16dp of
            // padding. At 390 the scaffold hands this grid 358, so a four-column tile is (358 - 24) / 4 = 83.5dp and
            // its text gets 67.5dp. Two lines therefore stop fitting when 57.5 x scale passes 67.5, which is 1.17.
            // The switch is at 1.2 - the first tenth of a scale step above that - so from 1.2 up a 390 screen drops
            // to two columns, where the tile is 173dp and the name stays whole and wide instead of tall and narrow.
            //
            // The open line cap below is the last-resort guarantee, not the design: it is what keeps a label intact
            // when even two columns are not enough, at a scale nobody has a screen for.
            // The width half asks the question the grid is about to answer anyway: how wide would a four-column
            // tile be here, and is that narrower than a tile has to be. It does not restate the screen's width or the
            // scaffold's padding, so a change to either moves the tile width and the comparison follows it - the
            // earlier version compared the content width against a literal 358, which would have quietly drawn two
            // columns on a 390 phone the day the padding became 20.
            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val columns = TransitGrid.columns(maxWidth.value, fontScale)
            val twoColumns = columns == 2
            val gap = if (twoColumns) TransitGrid.TWO_COLUMN_GAP_DP.dp else TransitGrid.FOUR_COLUMN_GAP_DP.dp
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                allSections.chunked(columns).forEach { row ->
                    // IntrinsicSize.Max so every tile in a row is as tall as the tallest label in it (muse, 24 Dec):
                    // a wrapped label at 1.3 grows the row instead of leaving one tile taller than its neighbours.
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        // One icon size at every breakpoint (main, 24 Dec): the 22dp step existed for the four-column
                        // grid at 320, where a tile was 66dp wide and a 24dp icon read as a third of it. Two columns
                        // are the narrow layout now, so the narrowest tile in the app is 138dp and the step is
                        // unreachable - and an icon that grew with the tile would give a 320 phone and a 390 phone
                        // two different apps. 24 everywhere.
                        val iconDp = 24.dp
                        row.forEach { (k, l) ->
                            TransitSectionTile(
                                label = TransitServicesChrome.tr(l),
                                selected = sub == k,
                                iconRes = transitSectionIcon(k),
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                iconDp = iconDp,
                            ) { sub = k }
                        }
                    }
                }
            }
            }
        }
        // Full width: the scaffold's 16dp on both sides, no side lane and no
        // sideways shift for the floating R. Its bottom clearance is off for
        // this screen; the one clearance is the spacer at the end of this
        // scroll column below (84dp + this column's 12dp gap = the unified
        // 96dp total), so the last line (LRT included) can always scroll
        // clear of the button.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            UnifiedTransportBanner(onClick = { openUnifiedTransport(nav) })
            sectionGrid()
            // Each section fails alone: a broken source shows its own
            // honest fallback, the section (and screen) never goes empty.
            SectionGuard(sub) {
            val repo = repoState
            if (repo == null) {
                LoadingState(TransitServicesChrome.tr("بنجهّز المواصلات…"))
            } else when (sub) {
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
            // The line is fixed at the end of the screen, so it cannot be scrolled out from under the floating
            // button the way a card can (main, 23 Dec): it keeps the button's own width plus its end inset and a
            // gap clear, so it wraps before the button instead of disappearing behind it. Cards are untouched -
            // a card can always be scrolled clear, and the fold is accepted as the cost of a floating button.
            // The content ends above the floating button (main, 25 Dec, from the 48-shot review): the FAB band was
            // reserved under the footer line only, so at rest the route card above it sat in the button's own band
            // and the R covered «محطة الركوب» at 320. The band is reserved here, between the content and the footer,
            // so the card finishes clear of the button and the footer stands in the band it already paid for.
            Spacer(Modifier.height(eg.rafeeq.app.ui.EdgeClearance.FAB_BAND_DP.dp))
            MutedText(
                TransitServicesChrome.tr("الأسعار والمواعيد قد تتغير — اتأكد قبل السفر."),
                // absolutePadding(right), not padding(end): «end» is the physical LEFT in Arabic, and the pill
                // stands on the physical right. The first run of this fix padded the wrong side and the line stayed
                // under the button in the frame - the measurement is what caught it.
                modifier = Modifier
                    .absolutePadding(
                        right = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp,
                    )
                    // Ahmed's frame of 480 (f10): the end reserve kept the text out of the pill's column, but the
                    // line still sat on the pill's own row and read as pinned against it. It now keeps the pill's
                    // band under it, so the two are separated vertically and the line stands on its own.
                    // 16dp of air under the line (main, 25 Dec, from the independent review, item 11): it sat 1-2dp
                    // over the tab bar and read as part of it. The fixed footer stays fixed and the space above it
                    // is untouched - only the gap between the line and the bar changes.
                    .padding(bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_BAND_DP.dp + 16.dp),
            )
            // No clearance spacer here any more: ScreenScaffold's bottomClearance owns it (see above).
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
@Suppress("UNUSED_PARAMETER")
@Composable
private fun SectionGuard(sectionKey: String, content: @Composable () -> Unit) {
    // No try/catch around a composable (main, 24 Dec): runCatching cannot undo a half-built composition - it
    // swallows the throw, leaves whatever was already composed on screen, and the frame that follows is a lie
    // about a section that never loaded. A section protects itself where its DATA is read (each one renders its
    // own empty or error card), and a real composition failure belongs in the crash report.
    // `sectionKey` stays in the signature so the call sites keep naming their section.
    content()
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
            .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
            .background(fill)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = TransitServicesChrome.tr("من مكان لمكان — قطارات وأتوبيسات"),
            color = ink,
            fontWeight = FontWeight.Bold,
            fontSize = RafeeqType.label,
            lineHeight = RafeeqType.lineHeight(RafeeqType.label),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
        Icon(
            painter = painterResource(if (rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Each section carries its own silhouette (P3, 22 Dec): SuperJet is the coach
 * in side profile and public transport the bus front — two bus fronts read as
 * the same door; the capital train is the train in side profile and the
 * monorail keeps the tram front with its pantograph, for the same reason.
 */
private fun transitSectionIcon(key: String): Int? = when (key) {
    // One family, one weight (main, 23 Dec, from Ahmed's video: the eight tiles read as «ديفولت» because four of
    // them were solid `ic_transport_*` glyphs beside four thin `rf_transport_*` ones at strokeWidth 1.8). All eight
    // are the line family now. There are seven transport line icons for eight sections, so two pairs repeat - and
    // they repeat across rows (metro/monorail, trains/lrt), never side by side.
    // Eight tiles, eight drawings (Ahmed, 24 Dec, measured at 320/390/430dp): metro and monorail were the same
    // tram front (IoU 0.978), trains and the capital train were pixel-identical (IoU 1.000), BRT carried the route
    // line the «مسار الخطوط» button uses, and «مواقف» carried the map pin this app uses for a place everywhere
    // else. Each one has its own silhouette now: a car hanging from a beam, a light car under a pantograph, a bus
    // beside a lane divider, and a P sign.
    "metro" -> R.drawable.rf_transport_tram_front
    "trains" -> R.drawable.rf_transport_train
    "intercity" -> R.drawable.rf_transport_bus_front
    "buses" -> R.drawable.rf_transport_bus
    "stands" -> R.drawable.rf_transport_parking
    "brt" -> R.drawable.rf_transport_brt
    "lrt" -> R.drawable.rf_transport_lrt
    "monorail" -> R.drawable.rf_transport_monorail
    else -> null
}

/** One section tile: icon over a two-line label, 72dp tall, width from the row. */
/**
 * How many columns the transit section grid draws (muse, 24 Dec). Pure arithmetic on purpose: the rule is the thing
 * worth testing, and a test that greps the composable's source text for `chunked(4)` was asserting the spelling of a
 * rule rather than the rule - it went red the day the rule changed, which is the only thing it ever caught.
 *
 * The count follows the NARROWER of two constraints:
 *  - the tile a four-column grid would produce, against [MIN_TILE_DP] - the width at which a 16-character label at
 *    13sp still takes two lines inside the tile's own padding;
 *  - the person's font scale, against [TWO_COLUMN_SCALE] - 1.17 is where two lines stop fitting a four-column tile
 *    at 390 (57.5dp of text per line against 67.5dp available), and 1.2 is the first tenth above it.
 */
internal object TransitGrid {
    /** 83.5 = 67.5dp of text (two lines of a 16-character label at 13sp) plus 16dp of padding. */
    const val MIN_TILE_DP = 83.5f
    const val TWO_COLUMN_SCALE = 1.2f
    const val FOUR_COLUMN_GAP_DP = 8f
    const val TWO_COLUMN_GAP_DP = 12f

    fun columns(
        contentWidthDp: Float,
        fontScale: Float,
        gapDp: Float = FOUR_COLUMN_GAP_DP,
    ): Int {
        val fourColumnTile = (contentWidthDp - gapDp * 3) / 4
        return if (fourColumnTile < MIN_TILE_DP || fontScale >= TWO_COLUMN_SCALE) 2 else 4
    }
}

@Composable
private fun TransitSectionTile(
    label: String,
    selected: Boolean,
    iconRes: Int?,
    modifier: Modifier = Modifier,
    // The icon's size comes from the grid, which is the only place that knows the tile's width (muse, 24 Dec). The
    // tile used to measure itself with a BoxWithConstraints, and a subcomposed layout inside a row that is measured
    // by its intrinsic height is not supported - the row that keeps every tile the same height is exactly that row.
    iconDp: androidx.compose.ui.unit.Dp = 24.dp,
    onClick: () -> Unit,
) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card)
    // 84dp, not 72 (main, 22 Dec, list item 6): the tile draws a 24dp icon, a 4dp gap and two caption lines at
    // 20dp each inside 8dp of padding - 84dp in all. At 72dp the label was squeezed into one line and «مواقف
    // وميكروباص» came out as «مواقف وميكروب..»; at 1.3x it clipped further. heightIn rather than height so a larger
    // font scale can still grow the tile instead of clipping it.
    Column(
        modifier = modifier
            .heightIn(min = 84.dp)
            .clip(shape)
            .background(if (selected) p.selectedFill else p.card)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) p.selectedBorder else p.dividerLine,
                shape = shape,
            )
            .semantics(mergeDescendants = true) { this.selected = selected }
            .clickable(
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // The icon sits on the label's reading edge, not in the middle (main, 24 Dec, option أ): the labels start on
        // the right (Ahmed's own rule), so a centred icon left every tile with its mark floating off the text's
        // axis. Start is layout-direction aware, so the mark and the first letter share one line at any width.
        Column(horizontalAlignment = Alignment.Start) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                // nile is a light-theme ink: on the dark card it disappeared (main, 23 Dec: «الأيقونات باهتة جدًا»).
                // brandText is the brand in light and mint on night, the role built for exactly this.
                tint = if (selected) p.selectedText else p.brandText,
                modifier = Modifier.size(iconDp),
            )
            Spacer(Modifier.height(4.dp))
        }
        // One size, the label's own (muse, 24 Dec): the tile no longer measures itself down to fit and no longer
        // steps to a smaller size to squeeze a word in. What makes it fit is the grid - two columns at 320, four
        // from 390 up - and a label that still runs long takes another line, which the row grows to hold. Nothing
        // here reads the person's font scale back down, and nothing cuts a word to hide that it did not fit.
            Text(
                text = label,
                color = if (selected) p.selectedText else p.onCard,
                fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                // No cap and no overflow parameter (muse, 24 Dec, and main's reviewer, 24 Dec): the label takes as
                // many lines as it needs and the row grows to hold them. A cap of two made «height follows the font»
                // false - the box grew and the text inside it could not - and the default overflow is Clip, so at
                // 1.5x and above a word was cut with nothing to say it had been. At 1.0 this is one line, at 1.3 two,
                // and at 2.0 however many it takes; nothing is cut and nothing is hidden at any scale.
                // Start, not Center (Ahmed, 24 Dec): a one-line label sat right while a two-line one centred itself,
                // so a row of equal tiles had labels on two different edges. Every label now starts on the reading
                // edge, whatever number of lines it takes.
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
