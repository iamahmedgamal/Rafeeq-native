package eg.rafeeq.app.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.cards.DailyCardTile
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.action
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.emergency
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqType

/**
 * Legacy home cards. Strings are what the Arabic UI actually shows: i18nData.js card_<id>_t / card_<id>_d
 * (they override the fallbacks in App.jsx HOME_CARDS). A remote label override (remoteCfg.labels) is NOT ported yet.
 */
data class HomeCard(val id: String, val title: String, val desc: String, @DrawableRes val icon: Int)

fun homeCards(healthFeatures: Boolean): List<HomeCard> = HomeModel.groups(healthFeatures).first().cards

@Composable
fun HomeScreen(cards: List<HomeCard>, prayer: eg.rafeeq.app.worship.WorshipHelpers.DatedState? = null, prayerPlace: String? = null, fastingTitle: String? = null, dailyCard: eg.rafeeq.app.cards.DailyCard? = null, weather: WeatherNow? = null, usdRate: Double? = null, abroadActive: Boolean = false, askFabForceVisible: Boolean? = null, userOrder: List<String>? = null, onSaveOrder: (List<String>?) -> Unit = {}, startInEdit: Boolean = false, liveBanner: eg.rafeeq.app.config.LiveBanner? = null, disabledTabs: Set<String> = emptySet(), groupTitle: String = "", todayRows: TodayRows = TodayRows(), worshipActive: Boolean = true, now: java.util.Date = java.util.Date(), hijriText: String? = null, healthFeatures: Boolean = true, unreadInbox: Int = 0, unreadSupport: Int = 0, onSupport: () -> Unit = {}, onBell: () -> Unit = {}, expensesThisMonth: String? = null, onOpen: (String) -> Unit = {}, onTab: (String) -> Unit = onOpen, onTour: () -> Unit = {}, onAsk: () -> Unit = {}, onSearch: () -> Unit = {}, startScrollPx: Int = 0) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val nileText = if (dark) Color.White else p.nile
    val sub = p.mutedText
    val cardBg = p.cardSurface
    val border = BorderStroke(1.dp, if (dark) p.nightLine else p.line)
    val brandText = if (dark) p.mint else p.brand
    val core = cards.filter { it.id != "community" && it.id != "expenses" }
    val big = core.take(HomeModel.HomeGrid.BIG_COUNT); val rest = core.drop(HomeModel.HomeGrid.BIG_COUNT)
    val ex = cards.find { it.id == "expenses" }
    val community = cards.find { it.id == "community" }

    val scroll = rememberScrollState(startScrollPx)
    var edit by remember { mutableStateOf(startInEdit) }
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // ScreenScaffold header pattern (Kit.kt): title at the start, the logo at the far end returning home.
        // A literal ScreenScaffold call cannot frame the home: it has no bottomBar slot for the tab bar.
        topBar = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("رفيق", fontSize = RafeeqType.title, fontWeight = FontWeight.ExtraBold, color = nileText)
                Spacer(Modifier.weight(1f))
                // The home keeps its bell + support actions: the lane scaffold has no room for them.
                if (unreadSupport > 0) Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onSupport).semantics { contentDescription = "الرسائل والدعم" }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.lucide_message_square), null, tint = if (dark) Color.White else p.nile, modifier = Modifier.size(18.dp))
                    Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(8.dp).clip(CircleShape).background(p.emergency))
                }
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBell).semantics { contentDescription = "الإشعارات والأخبار" }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.lucide_bell), null, tint = if (dark) Color.White else p.nile, modifier = Modifier.size(19.dp))
                    if (unreadInbox > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).defaultMinSize(16.dp, 16.dp).clip(CircleShape).background(p.emergency).border(2.dp, if (dark) p.night else p.paper, CircleShape).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text(if (unreadInbox > 9) "9+" else unreadInbox.toString(), fontSize = RafeeqType.caption, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
                Image(painterResource(R.drawable.ic_rafeeq_logo), contentDescription = "الرئيسية", modifier = Modifier.size(34.dp).clip(RoundedCornerShape(28)).border(1.dp, if (dark) p.nightLine else p.line, RoundedCornerShape(28)).clickable { onOpen("home") })
            }
        },
        bottomBar = { RafeeqTabBar(tabs = legacyTabs(healthFeatures), selected = "home", onSelect = onTab) }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = (HomeModel.HomeLayout.bottomClearance - pad.calculateBottomPadding()).coerceAtLeast(12.dp)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // HomeHub.jsx:186-192: Gregorian on the right (RTL start), Hijri on the left. Hijri is ON per Ahmed's Dec 3 voice note.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(DateText.todayLine(now), fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = sub)
                Text(hijriText ?: DateText.hijriWords(now), fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium, color = sub)
            }
            // HomeHub.jsx:180 default welcomeTitle (remoteCfg.welcomeTitle overrides). i18nData whatToday is not used by the home.
            Text("إيه اللي محتاج تخلصه النهارده؟", fontSize = RafeeqType.heading, fontWeight = FontWeight.ExtraBold, color = nileText)
            Text("ابحث عن إجراء، خطّط لمشوارك أو افتح أدواتك.", fontSize = RafeeqType.caption, color = sub)
            SearchField(onOpen = onSearch)
            // Both of the hero's taps were wired to nothing: the times block, which even says «اضغط لعرض مواقيت الصلاة»,
            // and each today row, which carries the lane it belongs to ("family" for the vaccine and the medicine,
            // "services" for the trip) and a chevron promising a screen.
            PrayerHero(prayer, prayerPlace, fastingTitle = fastingTitle, rows = if (healthFeatures) todayRows else TodayRows(trip = todayRows.trip), // HEALTH_FEATURES gates the vaccine and medicine rows (HomeHub.jsx:226,231)
                 showPrayer = worshipActive, onClick = { onOpen("worship") }, onRow = { onOpen(it) })
            // The chip shows the dollar rate, which is the abroad lane's own number, so it opens that lane. It used to
            // be a tappable chip wired to nothing.
            WeatherFxStrip(weather, usdRate, abroadActive, onFx = { onOpen("abroad") }, onPlace = { onOpen("worship") })

            // Item 10 (2026-12-09): the daily card is a dua, an ayah or advice — never a service or fee
            // card. Title + body only; no source line on the tile.
            if (dailyCard != null && !edit) DailyCardTile(dailyCard)

            // «اسأل مجرب» wears the action role (brand teal), not its own purple: lanes do not get private
            // colours outside the Rafeeq roles (Roles.kt).
            if (community != null && !edit) Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.action).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("اسأل مجرب", color = Color.White, fontSize = RafeeqType.heading, fontWeight = FontWeight.ExtraBold)
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(16.dp)).background(p.brass).clickable { onOpen("community") }.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.lucide_message_circle), null, tint = p.nile, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("اسأل سؤالك دلوقتي", color = p.nile, fontSize = RafeeqType.body, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (liveBanner != null && liveBanner.text.isNotEmpty()) LiveBannerCard(liveBanner.text, liveBanner.target.takeIf { it.isNotEmpty() && it !in disabledTabs }, onOpen)

            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الأقسام الرئيسية", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = nileText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val pill = Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50))
                    val line = BorderStroke(1.dp, if (dark) p.nightLine else p.line)
                    val slate = p.mutedText
                    if (userOrder != null && !edit) Row(pill.border(line, RoundedCornerShape(50)).clickable { onSaveOrder(null); edit = false }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(painterResource(R.drawable.lucide_rotate_ccw), null, tint = slate, modifier = Modifier.size(12.dp))
                        Text("رجّع الترتيب الأصلي", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = slate, maxLines = 1, softWrap = false)
                    }
                    Box(pill.background(if (dark) p.brand.copy(alpha = .15f) else p.mintWash).clickable { edit = !edit }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(if (edit) "تم" else "رتّب الأقسام", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = brandText, maxLines = 1, softWrap = false)
                    }
                    if (edit) Box(pill.alpha(if (userOrder == null) .4f else 1f).border(line, RoundedCornerShape(50)).then(if (userOrder != null) Modifier.clickable { onSaveOrder(null); edit = false } else Modifier).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text("رجّع الترتيب الأصلي", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = slate, maxLines = 1, softWrap = false)
                    }
                }
            }
            if (groupTitle.isNotEmpty()) Text(groupTitle, fontSize = RafeeqType.caption, fontWeight = FontWeight.ExtraBold, color = sub, modifier = Modifier.padding(horizontal = 2.dp))
            if (edit) Text("اضغط مطوّل على أي قسم واسحبه للمكان اللي تحبه.", fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = sub, modifier = Modifier.padding(horizontal = 2.dp))

            if (edit) EditGrid(cards, onReorder = { onSaveOrder(it) }) else {
            HomeCardGrid(big, big = true, onOpen = onOpen)

            if (ex != null) Surface(shape = RoundedCornerShape(18.dp), color = cardBg, border = border, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).clickable { onOpen("expenses") }) {
                        Text(ex.title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = nileText)
                        // No known total says nothing about a total: no zero, no dash, no guess.
                        expensesThisMonth?.let { Text("الشهر ده: $it", fontSize = RafeeqType.caption, color = sub, modifier = Modifier.padding(top = 2.dp)) }
                    }
                    Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(p.brand).clickable { onOpen("expenses:add") }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.lucide_plus), null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("سجّل مصروف", color = Color.White, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HomeCardGrid(rest, big = false, onOpen = onOpen)
            }
            // HomeHub.jsx:335: the quick-tour link under the cards.
            Row(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).clickable(onClick = onTour).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.lucide_help_circle), null, tint = brandText, modifier = Modifier.size(14.dp))
                Text("جولة سريعة", fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = brandText)
            }
        }
    }
    AskFab(scroll.value, onClick = onAsk, forceVisible = askFabForceVisible)
    }
}

/** HomeHub.jsx:270-272. Shown whenever the live banner has text (showOnSite is for the website). With a usable target the text is a 44dp button. */
@Composable
fun LiveBannerCard(text: String, target: String?, onOpen: (String) -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (dark) p.night2 else Color.White).border(BorderStroke(1.dp, if (dark) p.nightLine else p.line), shape).padding(12.dp)) {
        if (target != null) Text(text, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onOpen(target) }.wrapContentHeight(Alignment.CenterVertically))
        else Text(text, fontSize = RafeeqType.body, color = if (dark) Color.White else p.ink)
    }
}


