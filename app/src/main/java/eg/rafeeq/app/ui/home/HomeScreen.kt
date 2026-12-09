package eg.rafeeq.app.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * Legacy home cards. Strings are what the Arabic UI actually shows: i18nData.js card_<id>_t / card_<id>_d
 * (they override the fallbacks in App.jsx HOME_CARDS). A remote label override (remoteCfg.labels) is NOT ported yet.
 */
data class HomeCard(val id: String, val title: String, val desc: String, @DrawableRes val icon: Int)

fun homeCards(healthFeatures: Boolean): List<HomeCard> = HomeModel.groups(healthFeatures).first().cards

@Composable
fun HomeScreen(cards: List<HomeCard>, prayer: eg.rafeeq.app.worship.WorshipHelpers.DatedState? = null, prayerPlace: String? = null, fastingTitle: String? = null, dailyCard: eg.rafeeq.app.cards.DailyCard? = null, weather: WeatherNow? = null, usdRate: Double? = null, abroadActive: Boolean = false, askFabForceVisible: Boolean? = null, userOrder: List<String>? = null, onSaveOrder: (List<String>?) -> Unit = {}, startInEdit: Boolean = false, liveBanner: eg.rafeeq.app.config.LiveBanner? = null, disabledTabs: Set<String> = emptySet(), groupTitle: String = "", todayRows: TodayRows = TodayRows(), worshipActive: Boolean = true, wird: WirdResume? = null, now: java.util.Date = java.util.Date(), hijriText: String? = null, healthFeatures: Boolean = true, unreadInbox: Int = 0, unreadSupport: Int = 0, onSupport: () -> Unit = {}, onBell: () -> Unit = {}, expensesThisMonth: String? = null, onOpen: (String) -> Unit = {}, onTab: (String) -> Unit = onOpen, onTour: () -> Unit = {}, onAsk: () -> Unit = {}, onSearch: () -> Unit = {}, startScrollPx: Int = 0) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val nileText = if (dark) Color.White else p.nile
    val sub = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
    val cardBg = if (dark) p.night2 else Color.White
    val border = BorderStroke(1.dp, if (dark) p.nightLine else p.line)
    val brandText = if (dark) p.mint else p.brand
    val bigTile = if (dark) p.brand.copy(alpha = .30f) else p.mint.copy(alpha = .70f)
    val smallTile = if (dark) p.brand.copy(alpha = .15f) else p.mintWash
    val core = cards.filter { it.id != "community" && it.id != "expenses" }
    val big = core.take(4); val rest = core.drop(4)
    val ex = cards.find { it.id == "expenses" }
    val community = cards.find { it.id == "community" }

    val scroll = rememberScrollState(startScrollPx)
    var edit by remember { mutableStateOf(startInEdit) }
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { HomeAppBar(unreadInbox = unreadInbox, onBell = onBell, unreadSupport = unreadSupport, onSupport = onSupport, onHome = { onOpen("home") }) },
        bottomBar = { RafeeqTabBar(tabs = legacyTabs(healthFeatures), selected = "home", onSelect = onTab) }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = (172.dp - pad.calculateBottomPadding()).coerceAtLeast(12.dp)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // HomeHub.jsx:186-192: Gregorian on the right (RTL start), Hijri on the left. Hijri is ON per Ahmed's Dec 3 voice note.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(DateText.todayLine(now), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = sub)
                Text(hijriText ?: DateText.hijriWords(now), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = sub)
            }
            // HomeHub.jsx:180 default welcomeTitle (remoteCfg.welcomeTitle overrides). i18nData whatToday is not used by the home.
            Text("إيه اللي محتاج تخلصه النهارده؟", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = nileText)
            Text("ابحث عن إجراء، خطّط لمشوارك أو افتح أدواتك.", fontSize = 12.sp, color = sub)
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

            // «اسأل مجرب» carries the community's own purple, not a brand-to-nile gradient: the card belongs
            // to one lane and the lane has a colour.
            if (community != null && !edit) Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF6D28D9)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("اسأل مجرب", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(16.dp)).background(p.brass).clickable { onOpen("community") }.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.lucide_message_circle), null, tint = p.nile, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("اسأل سؤالك دلوقتي", color = p.nile, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            // «كمّل وردك» is a promise to take you back to the reading, so it opens the worship lane, where the mushaf
            // resumes at the saved page. The card was clickable with an empty handler before this.
            if (wird != null && !edit) WirdResumeCard(wird.page, wird.surahName, wird.audioAyah, wird.audioPage, onClick = { onOpen("worship") })
            if (liveBanner != null && liveBanner.text.isNotEmpty()) LiveBannerCard(liveBanner.text, liveBanner.target.takeIf { it.isNotEmpty() && it !in disabledTabs }, onOpen)

            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الأقسام الرئيسية", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = nileText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val pill = Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50))
                    val line = BorderStroke(1.dp, if (dark) p.nightLine else p.line)
                    val slate = if (dark) Color(0xFFCBD5E1) else Color(0xFF475569)
                    if (userOrder != null && !edit) Row(pill.border(line, RoundedCornerShape(50)).clickable { onSaveOrder(null); edit = false }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(painterResource(R.drawable.lucide_rotate_ccw), null, tint = slate, modifier = Modifier.size(12.dp))
                        Text("رجّع الترتيب الأصلي", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = slate, maxLines = 1, softWrap = false)
                    }
                    Box(pill.background(if (dark) p.brand.copy(alpha = .15f) else p.mintWash).clickable { edit = !edit }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(if (edit) "تم" else "رتّب الأقسام", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = brandText, maxLines = 1, softWrap = false)
                    }
                    if (edit) Box(pill.alpha(if (userOrder == null) .4f else 1f).border(line, RoundedCornerShape(50)).then(if (userOrder != null) Modifier.clickable { onSaveOrder(null) } else Modifier).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text("رجّع الترتيب الأصلي", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = slate, maxLines = 1, softWrap = false)
                    }
                }
            }
            if (groupTitle.isNotEmpty()) Text(groupTitle, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = sub, modifier = Modifier.padding(horizontal = 2.dp))
            if (edit) Text("اضغط مطوّل على أي قسم واسحبه للمكان اللي تحبه.", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = sub, modifier = Modifier.padding(horizontal = 2.dp))

            if (edit) EditGrid(cards, onReorder = { onSaveOrder(it) }) else {
            // 2-column grid of big cards (legacy: grid-cols-2 gap-3, rounded 18, p-3, icon tile 44 / icon 28)
            big.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { c ->
                        // Content-driven, not a forced pair: each card takes the width and height its own text
                        // needs, so a short card is not stretched to match a long one beside it.
                        Surface(onClick = { onOpen(c.id) }, shape = RoundedCornerShape(18.dp), color = cardBg, border = border, modifier = Modifier.weight(1f, fill = false)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(bigTile), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(c.icon), null, tint = if (dark) p.mint else p.nile, modifier = Modifier.size(28.dp))
                                }
                                Column {
                                    Text(c.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = nileText, lineHeight = 19.sp)
                                    Text(c.desc, fontSize = 12.sp, color = sub, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (ex != null) Surface(shape = RoundedCornerShape(18.dp), color = cardBg, border = border, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).clickable { onOpen("expenses") }) {
                        Text(ex.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = nileText)
                        // No known total says nothing about a total: no zero, no dash, no guess.
                        expensesThisMonth?.let { Text("الشهر ده: $it", fontSize = 12.sp, color = sub, modifier = Modifier.padding(top = 2.dp)) }
                    }
                    Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.let { if (dark) p.brand else p.brand }).clickable { onOpen("expenses:add") }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.lucide_plus), null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("سجّل مصروف", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 6-column small tiles: 3 per row; the leftover row spans (legacy rest.length % 3 rule)
            val left = rest.size % 3
            rest.chunked(3).forEachIndexed { ri, row ->
                val isLast = ri == rest.chunked(3).lastIndex && row.size < 3
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        val w = if (isLast && row.size == 1) 6f else if (isLast && row.size == 2) 3f else 2f
                        Surface(onClick = { onOpen(c.id) }, shape = RoundedCornerShape(16.dp), color = cardBg, border = border, modifier = Modifier.weight(w)) {
                            val inner: @Composable () -> Unit = {
                                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(smallTile), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(c.icon), null, tint = brandText, modifier = Modifier.size(20.dp))
                                }
                                Text(c.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = nileText, textAlign = TextAlign.Center, lineHeight = 15.sp)
                            }
                            if (isLast && row.size == 1) Row(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { inner() }
                            else Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { inner() }
                        }
                    }
                }
            }
            }
            // HomeHub.jsx:335: the quick-tour link under the cards.
            Row(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).clickable(onClick = onTour).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.lucide_help_circle), null, tint = brandText, modifier = Modifier.size(14.dp))
                Text("جولة سريعة", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = brandText)
            }
        }
    }
    AskFab(scroll.value, onClick = onAsk, forceVisible = askFabForceVisible)
    }
}

data class WirdResume(val page: Int, val surahName: String?, val audioAyah: Int? = null, val audioPage: Int? = null)

/** HomeHub.jsx:270-272. Shown whenever the live banner has text (showOnSite is for the website). With a usable target the text is a 44dp button. */
@Composable
fun LiveBannerCard(text: String, target: String?, onOpen: (String) -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (dark) p.night2 else Color.White).border(BorderStroke(1.dp, if (dark) p.nightLine else p.line), shape).padding(12.dp)) {
        if (target != null) Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onOpen(target) }.wrapContentHeight(Alignment.CenterVertically))
        else Text(text, fontSize = 14.sp, color = if (dark) Color.White else p.ink)
    }
}
