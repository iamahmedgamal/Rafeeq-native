package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.cards.DailyCardTile
import eg.rafeeq.app.ui.fusion.FusionTokens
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
fun HomeScreen(cards: List<HomeCard>, prayer: eg.rafeeq.app.worship.WorshipHelpers.DatedState? = null, prayerPlace: String? = null, fastingTitle: String? = null, dailyCard: eg.rafeeq.app.cards.DailyCard? = null, weather: WeatherNow? = null, usdRate: Double? = null, usdStale: Boolean = false, usdUpdatedAt: Long? = null, prayerNoTimesFailed: Boolean = false, abroadActive: Boolean = false, askFabForceVisible: Boolean? = null, userOrder: List<String>? = null, onSaveOrder: (List<String>?) -> Unit = {}, startInEdit: Boolean = false, liveBanner: eg.rafeeq.app.config.LiveBanner? = null, updateBanner: (@Composable () -> Unit)? = null, disabledTabs: Set<String> = emptySet(), groupTitle: String = "", todayRows: TodayRows = TodayRows(), worshipActive: Boolean = true, now: java.util.Date = java.util.Date(), hijriText: String? = null, healthFeatures: Boolean = false, unreadInbox: Int = 0, unreadSupport: Int = 0, onSupport: () -> Unit = {}, onBell: () -> Unit = {}, expensesToday: String? = null, onOpen: (String) -> Unit = {}, onTab: (String) -> Unit = onOpen, onTour: () -> Unit = {}, onAsk: () -> Unit = {}, onSearch: () -> Unit = {}, startScrollPx: Int = 0, isNewUser: Boolean = false, isPro: Boolean = false, orderHintSeen: Boolean = false, onOrderHintSeen: () -> Unit = {}) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val nileText = if (dark) Color.White else p.nile
    val sub = p.mutedText
    val brandText = if (dark) p.mint else p.brand
    val today = if (healthFeatures) todayRows else TodayRows(trip = todayRows.trip)
    val scroll = rememberScrollState(startScrollPx)
    var edit by rememberSaveable { mutableStateOf(startInEdit) }
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The shell (AppHost) owns the status-bar inset and consumes it, so
        // this header's statusBarsPadding is a no-op in the app and still
        // correct when home is hosted standalone. Counted once either way.
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                // Item 19: the logo sat at the far end of this bar (the LEFT in Arabic) while every other screen put
                // it at the start, so it jumped across the phone between screens. It opens the bar here too, and the
                // word «رفيق» follows it, so the header reads the same everywhere.
                Box(Modifier.size(FusionTokens.logoSize).clip(CircleShape).clickable { onOpen("home") }.semantics { contentDescription = HomeProfileChrome.tr("الرئيسية") }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_rafeeq_logo), null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(28)).border(1.dp, if (dark) p.nightLine else p.line, RoundedCornerShape(28)))
                }
                Text(
                    if (isPro) HomeProfileChrome.tr("رفيق Pro") else HomeProfileChrome.tr("رفيق"),
                    Modifier.weight(1f).padding(start = RafeeqSpacing.xs),
                    fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = nileText,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                // 22dp, not 18/19 (Muse, 2026-12-19: «أيقونات صغيرة على أهداف كبيرة»): a 19dp glyph centred in a
                // 48dp target read as a speck with a ring of dead space around it. 22dp is the size the section
                // tiles already draw their icons at, so the home now has one icon size on its big targets.
                if (unreadSupport > 0) Box(Modifier.size(48.dp).clickable(onClick = onSupport).semantics { contentDescription = HomeProfileChrome.tr("الرسائل والدعم، غير مقروء: {unreadSupport}", mapOf("unreadSupport" to (unreadSupport))) }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.lucide_message_square), null, tint = if (dark) Color.White else p.nile, modifier = Modifier.size(22.dp))
                    UnreadBadge(unreadSupport, dark)
                }
                Box(Modifier.size(48.dp).clickable(onClick = onBell).semantics { contentDescription = if (unreadInbox > 0) HomeProfileChrome.tr("الإشعارات غير المقروءة: {unreadInbox}", mapOf("unreadInbox" to (unreadInbox))) else HomeProfileChrome.tr("الإشعارات والأخبار") }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.lucide_bell), null, tint = if (dark) Color.White else p.nile, modifier = Modifier.size(22.dp))
                    UnreadBadge(unreadInbox, dark)
                }
            }
        },
        bottomBar = { RafeeqTabBar(tabs = legacyTabs(disabledTabs), selected = "home", onSelect = onTab) }
    ) { pad ->
        // Top padding lg, not md: the prayer card's top edge sat clipped
        // against the header/search above it (Ahmed's video, 2026-12-14).
        Column(Modifier.padding(pad).verticalScroll(scroll).padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.lg,
            // Bottom clearance inside the scroll from the one formula
            // (EdgeClearance): FAB offset + size + gap, minus the tab-bar
            // height Scaffold's padding already applied = 102dp, so the last
            // grid row scrolls clear of both the tab bar and the Ask FAB.
            // At least 96dp inside the scroll so the last row and the
            // reorder hint can always scroll clear of FAB + tab bar.
            bottom = maxOf(96f, eg.rafeeq.app.ui.EdgeClearance
                .contentBottomClearanceDp(eg.rafeeq.app.ui.EdgeClearance.TAB_BAR_HEIGHT_DP, RafeeqSpacing.lg.value))
                .dp),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
            // Above everything, like the build people are running today: an available update is the first
            // thing on the screen, and it disappears for good once it is dismissed or installed.
            if (updateBanner != null) updateBanner()
            SearchField(onOpen = onSearch)
            val hijriLine = hijriText ?: DateText.hijriWords(now)
            val dateLine = DateText.todayLine(now) + " · " + hijriLine
            var fxSheet by remember { mutableStateOf(false) }
            val fxStrip: @Composable () -> Unit = {
                WeatherFxStrip(weather, usdRate, abroadActive, usdStale = usdStale, usdUpdatedAt = usdUpdatedAt, onFx = { fxSheet = true }, onPlace = { onOpen("worship") })
            }
            if (worshipActive) {
                // No occasion/fast: weekday + Hijri (HomePrayerText.fallbackLine),
                // not the full Gregorian+Hijri line, which only stands alone below.
                // The strip rides inside the card (Muse, 19 Dec): the prayer is the one hero, and the weather and
                // the dollar are attached to it rather than floating as a line between two cards.
                PrayerHero(prayer, prayerPlace, fastingTitle = fastingTitle, showPrayer = true, noTimesFailed = prayerNoTimesFailed, onClick = { onOpen("worship") },
                    dateLine = HomePrayerText.fallbackLine(DateText.weekdayAr(now), hijriLine), footer = fxStrip)
            } else {
                Text(dateLine, fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = sub)
                fxStrip()
            }
            if (fxSheet) {
                // The chip is one short line; the detail it asks for is a sheet, not a screen away.
                FxDetailsSheet(usdRate = usdRate, updatedAt = usdUpdatedAt, onClose = { fxSheet = false }, onOpenAbroad = { onOpen("abroad") })
            }
            // Ahmed: «اسأل مجرب» is a clear, prominent section people notice — whole card clickable, one line.
            if ("community" !in disabledTabs) AskMojarrabCard(onClick = { onOpen("community") })
            // One row, two equal cards, 12dp apart, 104dp tall (Muse, 19 Dec): expenses and the vault are the same
            // weight on the home, and neither is a hero. A disabled section keeps its place out of the row.
            val pair = buildList {
                if ("expenses" !in disabledTabs) add("expenses")
                if ("vault" !in disabledTabs) add("vault")
            }
            if (pair.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if ("expenses" in pair) ExpensesHomeCard(expensesToday, onClick = { onOpen("expenses") }, onAdd = { onOpen("expenses:add") },
                    modifier = Modifier.weight(1f).height(104.dp))
                if ("vault" in pair) VaultHomeCard(onClick = { onOpen("vault") }, modifier = Modifier.weight(1f).height(104.dp))
            }
            if (today.any && !edit) Surface(shape = RoundedCornerShape(FusionTokens.panelRadius), color = p.cardSurface,
                border = BorderStroke(1.dp, if (dark) p.nightLine else p.line), modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(HomeProfileChrome.tr("النهارده"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = nileText,
                        modifier = Modifier.padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.md))
                    TodayRowsList(today, onRow = { onOpen(it) })
                }
            }
            // Prominent section cards above (Ahmed); tiles below remain the full section grid.
            // Banner target is dashboard data: only a whitelisted real section
            // may be tappable. Anything else («cards» the stub, «emergency»,
            // a typo) renders as plain text, never a door to a stub screen.
            if (liveBanner != null && liveBanner.text.isNotEmpty()) LiveBannerCard(liveBanner.text, liveBanner.target.takeIf { it in eg.rafeeq.app.nav.NavTargets.banner && it !in disabledTabs }, onOpen)

            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                // Full width, no side lane for the FAB (Ahmed, 2026-12-18:
                // «مش عايز زحزحة والعرض يكون كامل»): heading, edit pills and
                // hint keep the screen's full width; the only FAB clearance
                // is the bottom clearance at the end of the scroll, and the
                // FAB already hides in edit mode.
                Column {
                    Text(HomeProfileChrome.tr("الأقسام الرئيسية"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = nileText,
                        // Heading hugs the start edge (right in Arabic), never floats mid-row.
                        textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { edit = true; onOrderHintSeen() }))
                }
                // In edit mode the FAB hides, so these pills need no lane.
                Row( horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    val pill = Modifier.height(48.dp).clip(RoundedCornerShape(50))
                    val line = BorderStroke(1.dp, if (dark) p.nightLine else p.line)
                    if (edit) Box(pill.background(p.brand).clickable { edit = false }.padding(horizontal = RafeeqSpacing.lg), contentAlignment = Alignment.Center) {
                        Text(HomeProfileChrome.tr("تم"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                    }
                    if (edit) Box(pill.alpha(if (userOrder == null) .65f else 1f).border(line, RoundedCornerShape(50))
                        .then(if (userOrder != null) Modifier.clickable { onSaveOrder(null); edit = false } else Modifier)
                        .padding(horizontal = RafeeqSpacing.md), contentAlignment = Alignment.Center) {
                        Text(HomeProfileChrome.tr("رجّع الترتيب الأصلي"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = nileText, maxLines = 1, softWrap = false)
                    }
                }
            }
            if (!edit) Text(HomeProfileChrome.tr("اضغط مطولًا للترتيب"), fontSize = RafeeqType.caption, color = sub, modifier = Modifier.padding(horizontal = 2.dp))
            if (groupTitle.isNotEmpty()) Text(groupTitle, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = sub, modifier = Modifier.padding(horizontal = 2.dp))
            if (edit) Text(HomeProfileChrome.tr("اضغط مطوّل على أي قسم واسحبه للمكان اللي تحبه."), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = sub, modifier = Modifier.padding(horizontal = 2.dp))

            // Prominent cards above are the doors to community/expenses/vault;
            // repeating them as grid tiles only crowds the sections.
            val gridCards = cards.filter { it.id !in setOf("community", "expenses", "vault") }
            if (edit) EditGrid(gridCards, onReorder = { onSaveOrder(it); onOrderHintSeen() }) else HomeCardGrid(gridCards, onOpen = onOpen)

            dailyCard?.let { if (HomeRules.showDailyCard(true, isNewUser, today.any, edit)) DailyCardTile(it, onClick = { onOpen("cards") }) }
            if (HomeRules.showTour(isNewUser, edit)) Row(Modifier.align(Alignment.CenterHorizontally).heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(50)).clickable(onClick = onTour).padding(horizontal = RafeeqSpacing.lg),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.lucide_help_circle), null, tint = brandText, modifier = Modifier.size(22.dp))
                Text(HomeProfileChrome.tr("جولة سريعة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = brandText)
            }
        }
    }
    // FAB hides while reordering so it never covers a tile or «تم».
    // scrollable: a home that fits the viewport shows the R at once, in
    // the 96dp clearance void under the last row; a scrolling home starts
    // with it hidden so the reorder hint is read uncovered.
    if ("ask" !in disabledTabs && !edit) AskFab(scroll.value, onClick = onAsk, forceVisible = askFabForceVisible, scrollable = scroll.maxValue > 0)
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
            Icon(painterResource(R.drawable.lucide_message_circle_users), null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(HomeProfileChrome.tr("اسأل مجرب"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(HomeProfileChrome.tr("اسأل ناس جرّبت الخدمة قبلك"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = if (dark) p.mint else p.brand, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        ForwardChevron(tint = if (dark) p.mint else p.brand)
    }
}

/** Expenses: today's/month number + plus only, no amount input on Home (Ahmed). Whole card opens expenses. */
@Composable
fun ExpensesHomeCard(total: String?, onClick: () -> Unit, onAdd: () -> Unit = onClick, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Row(modifier.clip(RoundedCornerShape(FusionTokens.panelRadius)).background(p.cardSurface)
        .border(BorderStroke(1.dp, if (dark) p.nightLine else p.line), RoundedCornerShape(FusionTokens.panelRadius))
        .clickable(onClick = onClick).semantics { contentDescription = HomeProfileChrome.tr("المصروفات") }
        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            // Half the screen is not the width these two labels were written for: «مصروفات النهارده» and «لسه مفيش
            // مصروفات» were cut mid-word in the two-card row (shot 60-home, 19 Dec). The card says «مصروفات» and the
            // value wraps to two lines instead of ellipsising, which is the part a person reads.
            // The number is TODAY's total — the same figure «مصروفاتي» labels «النهارده» (review, 19 Dec: the home
            // card said only «مصروفات», so the same number read as two different things on two screens).
            // Wrapping, not ellipsis (shot 60-home, 19 Dec): the card is half the screen, and one line gave
            // «مصروفات النها…» over «لسه مفيش م…» - two labels cut mid-word in the card a person opens most.
            // One short word, one line (main, 19 Dec): the card is a fixed 104dp, so a label that wraps eats
            // the height the number needs. «مصروفات النهارده» became «مصروفات النها…», then two wrapped lines
            // and a value cut to «لسه / مفي…». The card says «مصروفات»; «النهارده» is the figure's meaning and
            // the expenses screen states it.
            Text(HomeProfileChrome.tr("مصروفات"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = p.mutedText, maxLines = 1)
            val figure = total?.takeIf { it.isNotBlank() }?.takeUnless { t -> Regex("[0-9]+(?:\\.[0-9]+)?").find(t.map { c -> when { c in '٠'..'٩' -> '0' + (c - '٠'); c == '٫' -> '.'; else -> c } }.joinToString(""))?.value?.toDoubleOrNull() == 0.0 }
            // The empty state is a sentence, not a number: it is drawn at body size so it fits the same 104dp
            // card the number uses at title size, instead of being cut at the card's edge (main, 19 Dec).
            Text(
                figure ?: HomeProfileChrome.tr("لسه مفيش مصروفات"),
                fontSize = if (figure == null) RafeeqType.body else RafeeqType.title,
                lineHeight = RafeeqType.lineHeight(if (figure == null) RafeeqType.body else RafeeqType.title),
                fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, maxLines = 2,
            )
        }
        // 44dp visual (radius 14, matching the 40dp icon tiles' family)
        // inside a 48dp touch target with its own accessibility label,
        // separate from the card's open-expenses action.
        Box(Modifier.size(48.dp).clickable(onClick = onAdd)
            .semantics { contentDescription = HomeProfileChrome.tr("سجّل مصروف") }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(p.brand), contentAlignment = Alignment.Center) {
                Text("+", fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/** Vault entry on Home, above the sections grid, so it is reachable without scrolling the grid. */
@Composable
fun VaultHomeCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Row(modifier.clip(RoundedCornerShape(FusionTokens.panelRadius)).background(p.cardSurface)
        .border(BorderStroke(1.dp, if (dark) p.nightLine else p.line), RoundedCornerShape(FusionTokens.panelRadius))
        .clickable(onClick = onClick).semantics { contentDescription = HomeProfileChrome.tr("الخزنة") }
        // Full width, 16dp both sides, no side lane for the FAB (Ahmed,
        // 2026-12-18: «مش عايز زحزحة والعرض يكون كامل»): the only FAB
        // clearance anywhere is the bottom clearance at the end of the
        // scroll. Guarded by VaultFabLaneTest.
        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(FusionTokens.tileRadius)).background(if (dark) p.brand.copy(alpha = .25f) else p.mintWash), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.lucide_lock), null, tint = if (dark) p.mint else p.brand, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(HomeProfileChrome.tr("الخزنة"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(HomeProfileChrome.tr("مستنداتك"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = p.mutedText, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        ForwardChevron(tint = p.mutedText)
    }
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
        painterResource(if (rtl) R.drawable.lucide_chevron_left else R.drawable.lucide_chevron_right),
        null, tint = tint, modifier = Modifier.size(18.dp),
    )
}
