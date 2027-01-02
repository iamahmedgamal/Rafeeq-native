package eg.rafeeq.app.ui.home

import eg.rafeeq.app.ui.kit.horizonCard
import androidx.compose.ui.graphics.graphicsLayer
import eg.rafeeq.app.storage.HomeLayout
import eg.rafeeq.app.ui.theme.brandText
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.cards.DailyCardTile
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.HeaderBrandMark
import eg.rafeeq.app.ui.kit.headerBrandInsets
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.mutedText

/**
 * Home, locked order (Ahmed): header → search → prayer card →
 * weather/dollar thin strip → «اسأل مجرب» whole card → expenses (today's
 * number + plus only) → vault → «النهارده» mini-list (only when items
 * exist) → live banner → «الأقسام الرئيسية» tiles in user order
 * (community/expenses/vault are not repeated as tiles) → daily card →
 * tour (new user only). Rewards store stays in account.
 */
data class HomeCard(val id: String, val title: String, val desc: String, @DrawableRes val icon: Int)

fun homeCards(healthFeatures: Boolean): List<HomeCard> = HomeModel.groups(healthFeatures).first().cards

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(cards: List<HomeCard>, prayer: eg.rafeeq.app.worship.WorshipHelpers.DatedState? = null, prayerPlace: String? = null, fastingTitle: String? = null, dailyCard: eg.rafeeq.app.cards.DailyCard? = null, weather: WeatherNow? = null, usdRate: Double? = null, usdStale: Boolean = false, usdUpdatedAt: Long? = null, usdLoading: Boolean = false, prayerNoTimesFailed: Boolean = false, abroadActive: Boolean = false, askFabForceVisible: Boolean? = null, userOrder: List<String>? = null, onSaveOrder: (List<String>?) -> Unit = {}, startInEdit: Boolean = false, liveBanner: eg.rafeeq.app.config.LiveBanner? = null, updateBanner: (@Composable () -> Unit)? = null, disabledTabs: Set<String> = emptySet(), groupTitle: String = "", todayRows: TodayRows = TodayRows(), worshipActive: Boolean = true, now: java.util.Date = java.util.Date(), hijriText: String? = null, healthFeatures: Boolean = false, unreadInbox: Int = 0, unreadSupport: Int = 0, onSupport: () -> Unit = {}, onBell: () -> Unit = {}, expensesToday: String? = null, onOpen: (String) -> Unit = {}, onTab: (String) -> Unit = onOpen, onTour: () -> Unit = {}, onAsk: () -> Unit = {}, onSearch: () -> Unit = {}, startScrollPx: Int = 0, isNewUser: Boolean = false, isPro: Boolean = false, orderHintSeen: Boolean = false, onOrderHintSeen: () -> Unit = {}, onShareCard: ((eg.rafeeq.app.cards.DailyCard) -> Unit)? = null, onPrayerRetry: (() -> Unit)? = null, prayerCacheWarning: String? = null,
    layout: HomeLayout = HomeLayout(), layoutReadable: Boolean = true,
    onSaveLayout: (HomeLayout) -> Unit = {}, english: Boolean = false,
    brief: List<HomeLink> = emptyList(),
    /** The clock the prayer hero counts down by; a fixed one only in screenshots. */
    prayerClock: () -> Long = { System.currentTimeMillis() },
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val nileText = if (dark) Color.White else p.nile
    val sub = p.mutedText
    val brandText = if (dark) p.mint else p.brand
    val today = todayRows
    val scroll = rememberScrollState(startScrollPx)
    var viewport by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var edit by rememberSaveable { mutableStateOf(startInEdit) }
    androidx.activity.compose.BackHandler(enabled = edit) { edit = false }
    var controls by remember { mutableStateOf<String?>(null) }
    val optionsLabel = english.homeText("خصّص الرئيسية", "Customize home")
    val shortcutLabel = english.homeText("اختصارات وتخصيص", "Shortcuts and layout")
    val tiles = cards.filter { it.id !in setOf("community", "expenses", "vault") && (it.id == "emergency" || it.id !in disabledTabs) }
    val gridCards = layout.arrange(tiles) { it.id }
    val showToday = layout.visible("today") && (today.any || brief.isNotEmpty())
    if (controls != null) HomeControls(
        controls?.takeIf { it.isNotEmpty() }, tiles, disabledTabs, layout, english,
        save = onSaveLayout, close = { controls = null }, open = onOpen,
    )
    val askPillHere = "ask" !in disabledTabs && !edit
    // «الأفق» (30 Dec): the header sits on the hero's photograph, so it scrolls with it and reads white there. Without
    // the prayer section there is no photograph and it takes the page's own ink.
    val headerInk = if (worshipActive) Color.White else nileText
    val header: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().headerBrandInsets().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                // One authentic brand mark on the leading page axis in every root tab.
                HeaderBrandMark { onOpen("home") }
                Text(
                    if (isPro) HomeProfileChrome.tr("رفيق Pro") else HomeProfileChrome.tr("رفيق"),
                    Modifier.weight(1f),
                    fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                    fontWeight = FontWeight.Bold, color = headerInk,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                // 22dp, not 18/19 (Muse, 2026-12-19: «أيقونات صغيرة على أهداف كبيرة»): a 19dp glyph centred in a
                // 48dp target read as a speck with a ring of dead space around it. 22dp is the size the section
                // tiles already draw their icons at, so the home now has one icon size on its big targets.
                if (unreadSupport > 0) Box(Modifier.size(48.dp).clickable(onClick = onSupport).semantics { contentDescription = HomeProfileChrome.tr("الرسائل والدعم، غير المقروء: {unreadSupport}", mapOf("unreadSupport" to (unreadSupport))) }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.rf_community_message_square), null, tint = headerInk, modifier = Modifier.size(20.dp))
                    UnreadBadge(unreadSupport, dark)
                }
                Box(Modifier.size(48.dp).clickable(onClick = onBell).semantics { contentDescription = if (unreadInbox > 0) HomeProfileChrome.tr("الإشعارات غير المقروءة: {unreadInbox}", mapOf("unreadInbox" to (unreadInbox))) else HomeProfileChrome.tr("الإشعارات والأخبار") }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.rf_bell), null, tint = headerInk, modifier = Modifier.size(20.dp))
                    UnreadBadge(unreadInbox, dark)
                }
            }
    }
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The shell (AppHost) owns the status-bar inset and consumes it, so
        // this header's statusBarsPadding is a no-op in the app and still
        // correct when home is hosted standalone. Counted once either way.
        // No bottomBar here (Ahmed, 21 Dec 2.12.0: «شريط التابات بيترسم مرتين»). The shell's Scaffold draws the
        // one tab bar for every tab since e8604fc moved the bar in; this Scaffold kept its own copy, so home and
        // every tab whose frame still carried home drew two full rows. The shell's bar is the only one.
    ) { pad ->
        // Top padding lg, not md: the prayer card's top edge sat clipped
        // against the header/search above it (Ahmed's video, 2026-12-14).
        Column(Modifier.padding(pad).onGloballyPositioned { viewport = it.boundsInRoot() }.verticalScroll(scroll).padding(
            // The hero is full-bleed (Horizon), so the page inset moved to the column under it.
            // Bottom clearance inside the scroll from the one formula
            // (EdgeClearance): FAB offset + size + gap, minus the tab-bar
            // height Scaffold's padding already applied = 102dp, so the last
            // grid row scrolls clear of both the tab bar and the Ask FAB.
            // At least 96dp inside the scroll so the last row and the
            // reorder hint can always scroll clear of FAB + tab bar.
            // The shell's band is gone (main, 23 Dec), so home carries the clearance in its own scroll: the last
            // grid row and the reorder hint can still scroll clear of the floating pill and the tab bar.
            // Edit mode reserves the band even though it hides the pill: the reorder block's last
            // control («رجّع الترتيب الأصلي» and the «تم» pill beside the section title) sat under the
            // tab bar at the 24dp no-pill gap, and at 320dp it was cut in half
            // (REORDER-ar-320dp.png, layout run 52429900443, harness v23). The band is the one
            // clearance in the app that clears the tab bar, so a control that never scrolls past it
            // reserves the same number the pill does.
            bottom = eg.rafeeq.app.ui.EdgeClearance.fabBandFor(pillVisible = askPillHere || edit).dp)) {
            val hijriLine = hijriText ?: DateText.hijriWords(now)
            val dateLine = DateText.todayLine(now) + " · " + hijriLine
            if (worshipActive) {
                HorizonHomeHero(prayer, prayerPlace, dateLine = HomePrayerText.fallbackLine(DateText.weekdayAr(now), hijriLine),
                    noTimesFailed = prayerNoTimesFailed, onClick = { onOpen("worship") },
                    onRetry = onPrayerRetry ?: { onOpen("worship") }, cacheWarning = prayerCacheWarning, header = header, clock = prayerClock)
            } else header()
        Column(Modifier.fillMaxWidth().padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            // Above everything, like the build people are running today: an available update is the first
            // thing on the screen, and it disappears for good once it is dismissed or installed.
            if (updateBanner != null) updateBanner()
            SearchField(onOpen = onSearch)
            // One press from home to «سفر وفلوس» (Ahmed, 22 Dec, Muse item 6): the dollar line used to open a
            // sheet that then offered the screen — a step between the person and the thing they asked for.
            val hasWeather = weather?.let { it.city.isNotBlank() && it.label.isNotBlank() } == true
            val fxStrip: (@Composable () -> Unit)? = if (layout.visible("strip") && HomeRules.showWeatherFx(abroadActive, hasWeather)) {
                { WeatherFxStrip(weather, usdRate, abroadActive, usdStale = usdStale, usdUpdatedAt = usdUpdatedAt, usdLoading = usdLoading, onFx = { onOpen("abroad") }, onPlace = { onOpen("worship") }, worshipActive = worshipActive) }
            } else null
            // The weather and the dollar ride under the search now: the prayer took the hero to itself.
            fxStrip?.let { strip ->
                Box(Modifier.fillMaxWidth().horizonCard().padding(horizontal = RafeeqSpacing.md, vertical = 6.dp)) { strip() }
            }
            if (!worshipActive) Text(dateLine, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Medium, color = sub)
            // «النهارده» comes right under the search in «الأفق»: what needs you today before the doors to everything.
            if (showToday && !edit) Box(Modifier.fillMaxWidth().horizonCard()) {
                Column {
                    Text(HomeProfileChrome.tr("النهارده"), fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = nileText,
                        modifier = Modifier.padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.md))
                    if (today.any) TodayRowsList(today, onRow = { onOpen(it) })
                    brief.forEach { link ->
                        Text(link.label, color = if (dark) p.mint else p.brandText, fontSize = RafeeqType.body,
                            modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget)
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { onOpen(link.target) }
                                .wrapContentHeight().padding(horizontal = RafeeqSpacing.lg, vertical = 8.dp))
                    }
                }
            }
            // Ahmed: «اسأل مجرب» is a clear, prominent section people notice — whole card clickable, one line.
            if ("community" !in disabledTabs && layout.visible("community")) AskMojarrabCard(onClick = { onOpen("community") })
            // Equal columns only where both controls can fit at the current font scale.
            val pair = buildList {
                if ("expenses" !in disabledTabs && layout.visible("expenses")) add("expenses")
                if ("vault" !in disabledTabs && layout.visible("vault")) add("vault")
            }
            if (pair.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Captured once: a nested composable lambda cannot read BoxWithConstraints' maxWidth implicitly
                // (Kotlin: «'val maxWidth: Dp' can't be called in this context by implicit receiver»).
                val rowWidth = maxWidth
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val vaultWidth = vaultRowWidth()
                val stack = maxWidth.value < 360f * scale.coerceAtLeast(1f) ||
                    (maxWidth - RafeeqSpacing.md) / 2 < vaultWidth
                val expense: @Composable (Modifier, androidx.compose.ui.unit.Dp) -> Unit = { cell, width ->
                    ExpensesHomeCard(expensesToday, onClick = { onOpen("expenses") },
                        onAdd = { onOpen("expenses:add") }, modifier = cell, availableWidth = width,
                        options = if (edit || !layoutReadable) null else ({ controls = "expenses" }), optionsLabel = shortcutLabel)
                }
                val vault: @Composable (Modifier) -> Unit = { cell ->
                    VaultHomeCard(onClick = { onOpen("vault") }, modifier = cell, compact = maxWidth < vaultWidth,
                        options = if (edit || !layoutReadable) null else ({ controls = "vault" }), optionsLabel = shortcutLabel)
                }
                if (stack || pair.size == 1) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        val full = Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        // The empty expenses card is one compact row now that its caption is gone (main, 25 Dec:
                        // 64dp exactly - 8dp, the 48dp target, 8dp), so it gets its own floor instead of the
                        // shared 72 that held the caption's line. With a figure the card is content-sized (86dp)
                        // and this floor never shows. The vault card keeps 72.
                        val expenseFull = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        if ("expenses" in pair) expense(expenseFull, rowWidth)
                        if ("vault" in pair) vault(full)
                    }
                } else {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val cell = Modifier.weight(1f).heightIn(min = 84.dp).fillMaxHeight()
                        expense(cell, (rowWidth - 12.dp) / 2)
                        vault(cell)
                    }
                }
            }
            // Prominent section cards above (Ahmed); tiles below remain the full section grid.
            // Banner target is dashboard data: only a whitelisted real section
            // may be tappable. Anything else («cards» the stub, «emergency»,
            // a typo) renders as plain text, never a door to a stub screen.
            if (liveBanner != null && liveBanner.text.isNotEmpty()) LiveBannerCard(liveBanner.text, liveBanner.target.takeIf { it in eg.rafeeq.app.nav.NavTargets.banner && it !in disabledTabs }, onOpen)

            // Prominent cards above are the doors to community/expenses/vault;
            // repeating them as grid tiles only crowds the sections.
            // No heading over an empty grid (21 Dec): with every section removed the title drew on its own,
            // pinned to the bottom edge of the screen.
            if (tiles.isNotEmpty() || edit || layout != HomeLayout() || !layoutReadable) {
                val editable = tiles.isNotEmpty() || layout != HomeLayout() || !layoutReadable
                val title = HomeProfileChrome.tr("الأقسام الرئيسية")
                val editLabel = HomeProfileChrome.tr("رتّب")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    Text(title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = nileText,
                        modifier = Modifier.weight(1f).semantics { heading() }
                            .then(if (editable && !edit) Modifier.combinedClickable(
                                onClick = { edit = true }, onLongClick = { edit = true },
                                onClickLabel = editLabel, onLongClickLabel = editLabel,
                            ) else Modifier))
                    if (editable || edit) {
                        Row(Modifier.heightIn(min = FusionTokens.minTarget)
                            .clip(RoundedCornerShape(50))
                            .background(if (edit) p.brand else if (dark) p.nightLine else p.mintWash)
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { edit = !edit }
                            .padding(horizontal = RafeeqSpacing.md, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val actionInk = if (edit) Color.White else brandText
                            Icon(painterResource(if (edit) R.drawable.rf_check else R.drawable.rf_chevrons_up_down),
                                null, tint = actionInk, modifier = Modifier.size(16.dp))
                            Text(if (edit) HomeProfileChrome.tr("تم") else editLabel,
                                fontSize = RafeeqType.label, fontWeight = FontWeight.Bold, color = actionInk)
                        }
                    }
                }
                if (groupTitle.isNotEmpty()) Text(groupTitle, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = sub)
                if (edit) {
                    if (layoutReadable) {
                        eg.rafeeq.app.ui.kit.RfButtonSecondary(optionsLabel, onClick = { controls = "" })
                    } else {
                        Text(english.homeText("مش قادرين نقرأ تخصيصك. رجّع الشكل الأصلي لو حابب تبدأ من جديد.",
                            "Couldn't read your layout. Reset it to start again."), color = sub, fontSize = RafeeqType.body)
                    }
                    if (userOrder != null || layout != HomeLayout() || !layoutReadable) Text(HomeProfileChrome.tr("رجّع الترتيب الأصلي"),
                        fontSize = RafeeqType.label, fontWeight = FontWeight.SemiBold, color = brandText,
                        modifier = Modifier.heightIn(min = FusionTokens.minTarget)
                            .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control))
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { onSaveOrder(null); onSaveLayout(HomeLayout()); edit = false }
                            .wrapContentHeight().padding(horizontal = 8.dp))
                    // Keep pinned and ordinary areas distinct. A drop cannot silently unpin another card.
                    val pinned = gridCards.filter { it.id in layout.pinned }
                    val others = gridCards.filterNot { it.id in layout.pinned }
                    fun reorder(ids: List<String>) {
                        onSaveOrder(ids)
                        if (!orderHintSeen) onOrderHintSeen()
                    }
                    if (pinned.isNotEmpty()) {
                        Text(english.homeText("مثبّتة فوق", "Pinned"), fontSize = RafeeqType.label, color = brandText)
                        EditGrid(pinned, scroll = scroll, viewport = viewport, layout = layout,
                            onReorder = { reorder(it + others.map { c -> c.id }) })
                    }
                    if (others.isNotEmpty()) {
                        if (pinned.isNotEmpty()) Text(english.homeText("باقي الأقسام", "Other sections"),
                            fontSize = RafeeqType.label, color = sub)
                        EditGrid(others, scroll = scroll, viewport = viewport, layout = layout,
                            onReorder = { reorder(pinned.map { c -> c.id } + it) })
                    }
                } else HomeCardGrid(gridCards, onOpen = onOpen, layout = layout,
                    onOptions = if (layoutReadable) ({ id -> controls = id }) else null, optionsLabel = shortcutLabel)
            }

            dailyCard?.let { card -> if (layout.visible("cards") && "cards" !in disabledTabs && HomeRules.showDailyCard(true, isNewUser, showToday, edit)) DailyCardTile(card, onClick = { onOpen("cards") }, onShare = onShareCard?.let { share -> { share(card) } }) }
            if (HomeRules.showTour(isNewUser, edit)) Row(Modifier.align(Alignment.CenterHorizontally).heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(50)).clickable(onClick = onTour).padding(horizontal = RafeeqSpacing.lg),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.rf_services_help_circle), null, tint = brandText, modifier = Modifier.size(20.dp))
                Text(HomeProfileChrome.tr("جولة سريعة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = brandText)
            }
        }
        }
    }
    // The pill is drawn by the shell now (22 Dec): inside this content it was drawn UNDER the band the shell
    // paints, so its pixels were the band's colour while its accessibility bounds were exactly right (473).
    // Home still owns the decision — ask enabled, not reordering, how far it has scrolled, whether it scrolls at
    // all — so it publishes that, and the shell draws from it.
    SideEffect {
        AskPill.scrollPx = scroll.value.toFloat()
        AskPill.scrollable = scroll.maxValue > 0
        AskPill.forceVisible = askFabForceVisible
        AskPill.shown = askPillHere
    }
    // Leaving home takes the pill with it: the shell must not keep drawing a button for a screen that is gone.
    DisposableEffect(Unit) { onDispose { AskPill.shown = false } }
    }
}

/** Live banner: with a usable target the text is a 48dp-minimum button. */
@Composable
fun LiveBannerCard(text: String, target: String?, onOpen: (String) -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(FusionTokens.panelRadius)
    Column(Modifier.fillMaxWidth().clip(shape).background(eg.rafeeq.app.ui.theme.rafeeqCard()).border(BorderStroke(1.dp, if (dark) p.nightLine else p.line), shape).padding(RafeeqSpacing.md)) {
        if (target != null) Text(text, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand, modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget).clickable { onOpen(target) }.wrapContentHeight(Alignment.CenterVertically))
        else Text(text, fontSize = RafeeqType.body, color = if (dark) Color.White else p.ink)
    }
}

/** «اسأل مجرب»: one line, speech-bubble-with-two-people icon (not the «بيتك» tab people icon), whole card clickable. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.UnreadBadge(count: Int, dark: Boolean) {
    if (count <= 0) return
    val p = LocalRafeeq.current
    Box(
        Modifier.align(Alignment.TopEnd).defaultMinSize(20.dp, 20.dp)
            .clip(CircleShape).background(p.emergency)
            .border(2.dp, if (dark) p.night else p.paper, CircleShape)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 9) "\u200E9+" else count.toString(),
            fontSize = RafeeqType.caption, maxLines = 1,
            fontWeight = FontWeight.Bold, color = Color.White,
        )
    }
}

@Composable
fun AskMojarrabCard(onClick: () -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    // 76dp is the height Muse set for it (19 Dec): prominent secondary, never a second hero.
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(FusionTokens.panelRadius)).background(if (dark) p.brand.copy(alpha = .25f) else p.mintWash)
        .clickable(onClick = onClick).semantics { contentDescription = HomeProfileChrome.tr("اسأل مجرب، تجارب المجتمع") }
        // Tightened (Mewiz, 2026-12-15: a wide empty band under the community
        // card): the 48dp icon forced the row taller than its two lines, and
        // the 12dp padding topped it up. 40dp + 8dp keeps the icon readable
        // and removes the band.
        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(FusionTokens.tileRadius)).background(p.brand), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.rf_community_message_circle), null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(HomeProfileChrome.tr("اسأل مجرب"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            // One line under the title, from copy that already exists (main, 24 Dec, D4-06): the card was a bare
            // name, so nobody who had not opened it knew what was behind it. The line is the dictionary's own
            // description of the section - the same words the card already announced to a screen reader - so no
            // new copy was written and no i18n key was added.
            Text(HomeProfileChrome.tr("تجارب ناس حقيقية من المجتمع"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = if (dark) p.mint else p.mutedText, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        ForwardChevron(tint = if (dark) p.mint else p.brand)
    }
}

/** Expenses: today's/month number + plus only, no amount input on Home (Ahmed). Whole card opens expenses. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpensesHomeCard(total: String?, onClick: () -> Unit, onAdd: () -> Unit = onClick, modifier: Modifier = Modifier,
                        availableWidth: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified,
                        options: (() -> Unit)? = null, optionsLabel: String? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Row(modifier.clip(RoundedCornerShape(FusionTokens.panelRadius)).background(p.cardSurface)
        .border(BorderStroke(1.dp, if (dark) p.nightLine else p.line), RoundedCornerShape(FusionTokens.panelRadius))
        .combinedClickable(onClick = onClick, onLongClick = options, onLongClickLabel = optionsLabel).semantics { contentDescription = HomeProfileChrome.tr("المصروفات") }
        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            val figure = total?.takeIf { it.isNotBlank() }?.takeUnless { t -> Regex("[0-9]+(?:\\.[0-9]+)?").find(t.map { c -> when { c in '٠'..'٩' -> '0' + (c - '٠'); c == '٫' -> '.'; else -> c } }.joinToString(""))?.value?.toDoubleOrNull() == 0.0 }
            // The caption is the number's title; with no figure there is nothing to title, and the empty line
            // already says «لسه مفيش مصروفات» (independent review, 25 Dec, item 11 - main's call: drop the caption in
            // the empty state only). 86dp -> 64dp, and the + keeps its 48dp target. The card's own accessibility
            // name is unchanged: the contentDescription on this card's Row still names المصروفات.
            if (figure != null) {
                Text(HomeProfileChrome.tr("مصروفات"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = p.mutedText)
            }
            // The + sits on the figure's own line (P3 item 3, 22 Dec), not centred across both lines:
            // the figure takes the remaining width and ellipsises, the + never leaves the card.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // No clipping in any state (main, 27 Dec 2026): «1,234,567.89 ج.م» at a fixed title size beside
                // the 48dp «+» ellipsised to «1,234,567…» and lost «ج.م», which reads as a cut number rather than
                // a big one. FittedAmount steps the size down to the caption size and then abbreviates the amount;
                // the line is never cut.
                FittedAmount(
                    text = figure ?: HomeProfileChrome.tr("لسه مفيش مصروفات"),
                    empty = figure == null,
                    color = if (dark) Color.White else p.nile,
                    modifier = Modifier.weight(1f),
                    availableWidth = availableWidth,
                )
                // 44dp visual (radius 14, matching the 40dp icon tiles' family)
                // inside a 48dp touch target with its own accessibility label,
                // separate from the card's open-expenses action.
                // Same press answer as the kit (21 Dec): the + used to be the only control on the screen that did
                // not settle under the finger.
                val addInteraction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val addScale = eg.rafeeq.app.ui.kit.pressScale(addInteraction, pressedAt = 0.96f)
                Box(Modifier.size(48.dp)
                    .clickable(interactionSource = addInteraction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onAdd)
                    .semantics { contentDescription = HomeProfileChrome.tr("سجّل مصروف") }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(44.dp).graphicsLayer { scaleX = addScale.value; scaleY = addScale.value }.clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card)).background(p.brand), contentAlignment = Alignment.Center) {
                        Text("+", fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

/**
 * The expenses figure, drawn whole (main, 27 Dec 2026). The card is one line beside a 48dp «+», and
 * «1,234,567.89 ج.م» at title size did not fit: it ellipsised and lost «ج.م». The size steps down to the
 * caption size, and if the figure still does not fit there the amount is abbreviated («1.23 مليون ج.م»).
 * `softWrap = false` and no ellipsis: a number the person typed is never drawn cut.
 */
@Composable
private fun FittedAmount(text: String, empty: Boolean, color: Color, modifier: Modifier = Modifier,
                         availableWidth: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val maxSize = if (empty) RafeeqType.body else RafeeqType.title
    val floorSize = RafeeqType.caption
    val weight = if (empty) FontWeight.Medium else FontWeight.Bold
    // The width is handed in by the parent's BoxWithConstraints instead of measured by a BoxWithConstraints of
    // this card's own (main, 27 Dec 2026). This card sits in a Row measured with IntrinsicSize.Min, and a
    // SubcomposeLayout anywhere inside that row makes the intrinsic pass throw «Asking for intrinsic
    // measurements of SubcomposeLayout layouts is not supported» - the first-run crash at 393dp, where the two
    // cards go side by side instead of stacking. Same measurement, one less subcomposition.
    val limit = with(androidx.compose.ui.platform.LocalDensity.current) {
        if (availableWidth == androidx.compose.ui.unit.Dp.Unspecified) 320.dp.toPx() else availableWidth.toPx()
    }
    Box(modifier) {
        fun widthAt(sizeSp: Float, value: String): Float = measurer.measure(
            androidx.compose.ui.text.AnnotatedString(value),
            style = androidx.compose.ui.text.TextStyle(
                fontSize = sizeSp.sp,
                fontWeight = weight,
            ),
        ).size.width.toFloat()
        var sizeSp = maxSize.value
        var value = countedAmount(text, empty)
        if (!empty && widthAt(sizeSp, value) > limit) {
            value = abbreviateAmount(text)
            while (sizeSp > floorSize.value && widthAt(sizeSp, value) > limit) sizeSp *= 0.92f
        }
        Text(
            value,
            fontSize = sizeSp.sp,
            lineHeight = RafeeqType.lineHeight(sizeSp.sp),
            fontWeight = weight,
            color = color,
            // The empty sentence may take two lines (29 Dec, emulator at 411dp): on one line beside the «+» it was cut
            // at its start and read «بيش مصروفات». A figure the person typed still never wraps.
            maxLines = if (empty) 2 else 1,
            softWrap = empty,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The figure counts to its new value when it changes (29 Dec, studio pass): adding 150 to 350 runs 350 → 500 over
 * 600ms instead of swapping one number for another, so the person sees the expense land. The first draw is the value
 * itself - nothing counts up from zero on opening the app - and reduce motion snaps it. Only the number moves; the
 * text around it (the currency, the grouping, the decimals) is the stored text's own.
 */
@Composable
private fun countedAmount(text: String, empty: Boolean): String {
    val match = if (empty) null else Regex("[0-9][0-9,]*(?:\\.[0-9]+)?").find(text)
    val target = match?.value?.replace(",", "")?.toDoubleOrNull()
    val shown by androidx.compose.animation.core.animateFloatAsState(
        targetValue = (target ?: 0.0).toFloat(),
        animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.smoothSpec(600),
        label = "expense-count",
    )
    if (match == null || target == null || target >= 10_000_000) return text
    val decimals = match.value.substringAfter('.', "").length
    val grouped = match.value.contains(',')
    val pattern = (if (grouped) "%,." else "%.") + decimals + "f"
    val now = String.format(java.util.Locale.US, pattern, shown.toDouble())
    return text.replaceRange(match.range, now)
}

/** «1,234,567.89 ج.م» -> «1.23 مليون ج.م»; anything under a thousand is left exactly as it is. */
private fun abbreviateAmount(text: String): String {
    val suffix = text.substringAfterLast(' ', "")
    val numeric = text.substringBeforeLast(' ')
    val digits = numeric.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }
        .filter { it.isDigit() || it == '.' }
        .joinToString("")
    val value = digits.toDoubleOrNull() ?: return text
    val body = when {
        value >= 1_000_000 -> String.format(java.util.Locale.US, "%.2f مليون", value / 1_000_000)
        value >= 1_000 -> String.format(java.util.Locale.US, "%.1f ألف", value / 1_000)
        else -> return text
    }
    return if (suffix.isEmpty()) body else "$body $suffix"
}

/** Vault entry on Home, above the sections grid, so it is reachable without scrolling the grid. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultHomeCard(onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false, options: (() -> Unit)? = null, optionsLabel: String? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Row(modifier.clip(RoundedCornerShape(FusionTokens.panelRadius)).background(p.cardSurface)
            .border(BorderStroke(1.dp, if (dark) p.nightLine else p.line), RoundedCornerShape(FusionTokens.panelRadius))
            .combinedClickable(onClick = onClick, onLongClick = options, onLongClickLabel = optionsLabel).semantics { contentDescription = HomeProfileChrome.tr("الخزنة") }
            // Full width, 16dp both sides, no side lane for the FAB (Ahmed,
            // 2026-12-18: «مش عايز زحزحة والعرض يكون كامل»): the only FAB
            // clearance anywhere is the bottom clearance at the end of the
            // scroll. Guarded by VaultFabLaneTest.
            .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            if (!compact) Box(Modifier.size(40.dp).clip(RoundedCornerShape(FusionTokens.tileRadius)).background(if (dark) p.brand.copy(alpha = .25f) else p.mintWash), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.rf_account_lock), null, tint = if (dark) p.mint else p.brand, modifier = Modifier.size(20.dp))
            }
            if (compact) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    VaultLabels(p.mutedText, if (dark) Color.White else p.nile)
                }
            } else {
                Column(Modifier.weight(1f)) { VaultLabels(p.mutedText, if (dark) Color.White else p.nile) }
            }
            if (!compact) ForwardChevron(tint = p.mutedText)
    }
}

@Composable
private fun vaultRowWidth(): androidx.compose.ui.unit.Dp {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = androidx.compose.material3.LocalTextStyle.current
    val title = measurer.measure(HomeProfileChrome.tr("الخزنة"),
        style = base.copy(fontSize = RafeeqType.body, fontWeight = FontWeight.Bold), softWrap = false)
    val label = measurer.measure(HomeProfileChrome.tr("مستنداتك"),
        style = base.copy(fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium), softWrap = false)
    val textWidth = with(androidx.compose.ui.platform.LocalDensity.current) {
        maxOf(title.size.width, label.size.width).toDp()
    }
    return textWidth + RafeeqSpacing.lg * 2 + RafeeqSpacing.md * 2 + 40.dp + 18.dp + 2.dp
}

@Composable
private fun VaultLabels(muted: Color, ink: Color) {
    Text(HomeProfileChrome.tr("الخزنة"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
    Text(HomeProfileChrome.tr("مستنداتك"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = muted)

}

/**
 * Forward chevron for home cards: points left in Arabic (RTL) and right in
 * English (LTR) — AutoMirrored by layout direction, never a fixed
 * chevron_left, which read as "back" on the English home (2026-12-17).
 */
@Composable
private fun ForwardChevron(tint: Color) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Icon(
        painterResource(if (rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right),
        null, tint = tint, modifier = Modifier.size(16.dp),
    )
}
