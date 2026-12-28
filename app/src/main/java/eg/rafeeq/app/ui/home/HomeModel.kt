package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.config.LiveConfig
import eg.rafeeq.app.config.applyLiveCards
import eg.rafeeq.app.config.isBannedLabel

/** HomeHub.jsx:76-83, 283-286 ported as pure functions. Arabic only (the app is Arabic-first). */
object HomeModel {
    private class Base(val id: String, val t: String, val d: String, val icon: Int)

    /** App.jsx HOME_CARDS, in source order (t/d are the App.jsx fallbacks). */
    private fun homeCardsBase(health: Boolean) = listOf(
        // «الطوارئ» leads the grid and is always visible (Muse, 17 Dec): the
        // dashboard already treats it as always-enabled; the tile must exist.
        Base("emergency", HomeProfileChrome.tr("الطوارئ"), HomeProfileChrome.tr("أرقام ساخنة سريعة"), R.drawable.rf_services_siren),
        Base("community", HomeProfileChrome.tr("اسأل مجرب"), HomeProfileChrome.tr("غرف نقاش ونقاط وشارات"), R.drawable.rf_account_users),
        Base("expenses", HomeProfileChrome.tr("المصروفات"), HomeProfileChrome.tr("سجّل مصروفك في ثواني"), R.drawable.rf_account_wallet),
        // «بطاقة اليوم» has no grid tile: the daily-card tile itself is its entry
        // point and opens the real CardsLane screen; a second tile would duplicate it.
        // «بدّل منتجك» is Ahmed's own name for this section (6 Dec, in the same breath as «اسأل مجرّب») and the
        // home tile had drifted to «دليل المنتجات» (main, 27 Dec 2026). The name on Home is his.
        Base("products", HomeProfileChrome.tr("بدّل منتجك"), HomeProfileChrome.tr("ابحث بالاسم أو الباركود"), R.drawable.rf_services_shopping_bag),
        Base("services", HomeProfileChrome.tr("خلّص ورقك"), HomeProfileChrome.tr("الأوراق والرسوم وأقرب مكتب"), R.drawable.rf_services_landmark),
        Base("transit", HomeProfileChrome.tr("أروح إزاي؟"), HomeProfileChrome.tr("مترو وباصات وقطارات في مكان واحد"), R.drawable.rf_transport_bus),
        Base("worship", HomeProfileChrome.tr("صلاتك"), HomeProfileChrome.tr("مصحف أوفلاين بعد أول تحميل، مواقيت، وأذكار"), R.drawable.rf_prayer_moon),
    ) + listOf(
        // «بيتك» is removed from both builds (Ahmed, 13 Dec 2026): no home tile in Play or website.
        Base("bills", HomeProfileChrome.tr("فاتورتك بكام؟"), HomeProfileChrome.tr("حاسبة شرائح الكهرباء والمياه"), R.drawable.rf_zap),
        Base("vault", HomeProfileChrome.tr("الخزنة"), HomeProfileChrome.tr("مستنداتك بقفل"), R.drawable.rf_account_lock),
        Base("schools", HomeProfileChrome.tr("مدارس ولادك"), HomeProfileChrome.tr("بوابات ومواقع"), R.drawable.rf_services_graduation_cap),
        Base("offices", HomeProfileChrome.tr("دليل المكاتب"), HomeProfileChrome.tr("عناوين وتليفونات وأقرب مكتب"), R.drawable.rf_transport_map_pin),
        Base("goals", HomeProfileChrome.tr("أهدافك"), HomeProfileChrome.tr("وفّر وحقّق هدفك"), R.drawable.rf_expenses_target),
        // «سفر وفلوس» was held back until a documented country table existed behind it. It exists now (20 countries,
        // ISO 4217 + CLDR, 19 Dec), so the card goes back on the home screen with the table as its floor.
        Base("abroad", HomeProfileChrome.tr("سفر وفلوس"), HomeProfileChrome.tr("عملات وتأشيرات وقائمة مراجعة السفر"), R.drawable.rf_globe),
    )

    /** i18nData.js ar card_<id>_t / _d, the strings the user actually sees. */
    private fun i18n(health: Boolean): Map<String, String> = mapOf(
        "card_services_t" to HomeProfileChrome.tr("خلّص ورقك"), "card_services_d" to HomeProfileChrome.tr("الأوراق والرسوم وأقرب مكتب"),
        "card_transit_t" to HomeProfileChrome.tr("أروح إزاي؟"), "card_transit_d" to HomeProfileChrome.tr("مترو وباصات وقطارات في مكان واحد"),
        "card_worship_t" to HomeProfileChrome.tr("صلاتك"), "card_worship_d" to HomeProfileChrome.tr("مصحف أوفلاين، مواقيت، وأذكار"),
        "card_community_t" to HomeProfileChrome.tr("اسأل مجرب"), "card_community_d" to HomeProfileChrome.tr("تجارب الناس ونصائح حقيقية"),
        "card_products_t" to HomeProfileChrome.tr("دليل المنتجات"), "card_products_d" to HomeProfileChrome.tr("ابحث بالاسم أو الباركود وراجع المصادر المتاحة"),
        "card_cards_t" to HomeProfileChrome.tr("بطاقة اليوم"), "card_cards_d" to HomeProfileChrome.tr("بطاقة جديدة كل يوم، احفظها وابعتها"),
        "card_expenses_t" to HomeProfileChrome.tr("المصروفات"), "card_expenses_d" to HomeProfileChrome.tr("سجّل مصروفك في ثواني"),
        "card_bills_t" to HomeProfileChrome.tr("فاتورتك بكام؟"), "card_bills_d" to HomeProfileChrome.tr("حاسبة الكهرباء والمياه والغاز"),
        "card_vault_t" to HomeProfileChrome.tr("الخزنة"), "card_vault_d" to HomeProfileChrome.tr("مستنداتك بأمان على جهازك"),
        "card_schools_t" to HomeProfileChrome.tr("مدارس ولادك"), "card_schools_d" to HomeProfileChrome.tr("بوابات ومواقع المدارس"),
        "card_offices_t" to HomeProfileChrome.tr("دليل المكاتب"), "card_offices_d" to HomeProfileChrome.tr("عناوين وتليفونات وأقرب مكتب"),
        "card_abroad_t" to HomeProfileChrome.tr("سفر وفلوس"), "card_abroad_d" to HomeProfileChrome.tr("عملات وتأشيرات وقائمة مراجعة السفر"),
        "card_goals_t" to HomeProfileChrome.tr("أهدافك"), "card_goals_d" to HomeProfileChrome.tr("وفّر لهدفك وتابع تقدّمك"),
        "card_emergency_t" to HomeProfileChrome.tr("الطوارئ"), "card_emergency_d" to HomeProfileChrome.tr("أرقام ساخنة سريعة"),
    )

    /** One default order for the home (Instinct item 6): the two lists disagreed, so the order a user saw
     * depended on which code path built it. This is the order users actually saw before the merge. */
    private val DEFAULT_ORDER = listOf("products", "services", "transit", "worship", "bills", "vault", "schools", "offices", "goals", "expenses", "community", "abroad", "emergency")

    /** One grid system for the home, view mode and edit mode alike: all 14 tiles EQUAL size,
     * 3 columns, icon + title, no description (Instinct: 2-col with desc = 7 rows of scroll;
     * the description lives on the section screen). Sizes live here once. */
    object HomeGrid {
        const val COLUMNS = 3
        val spacing = 12.dp
        val iconTile = 40.dp
        val icon = 22.dp
        val minHeight = 84.dp
        val radius = 18.dp
    }

    /** Bottom clearance above the tab bar, derived from the Ask FAB (AskFab.kt: a 44dp visual circle in a
     * 48dp touch target sitting 84dp above the bottom) plus a 32dp gap, so the last tile row clears it. */
    object HomeLayout {
        val fabSize = 48.dp
        val fabBottomOffset = 84.dp
        val fabClearanceGap = 32.dp
        val bottomClearance: Dp get() = fabBottomOffset + fabSize + fabClearanceGap
    }

    data class Group(val title: String, val cards: List<HomeCard>)

    /**
     * @param remoteLabels remoteCfg.labels (id -> title override, trimmed; blank ignored)
     * @param disabledTabs ids hidden by the app config
     * @param userOrder rfq_home_order from storage, or null
     */
    /** Ids the config may not take off Home (main, 27 Dec 2026): «دليل المنتجات» is one of them. */
    private val NEVER_HIDDEN = setOf("emergency", "products")

    /**
     * The sections a home shows when nothing has told it otherwise: the same DEFAULT_ORDER the app has always drawn.
     *
     * This is the floor (main, 28 Dec 2026): the sections are static data and belong inside the APK. A phone that
     * opened before the dashboard's config landed, or with no network at all, must still see a home, not a page of
     * three cards and a tab bar.
     */
    fun defaultCards(health: Boolean): List<HomeCard> {
        val byId = homeCardsBase(health).associateBy { it.id }
        return DEFAULT_ORDER.mapNotNull { id -> byId[id]?.let { HomeCard(it.id, it.t, it.d, it.icon) } }
    }

    /**
     * The cards the home actually draws.
     *
     * [guarded] returns the drawn list unchanged except in the one case where the home would be empty for a reason
     * nobody chose: no cards, no published config, and nothing disabled. A user who turned every section off keeps
     * their empty home - that is their choice, and «رتّب» is one tap away - and a published config that hides
     * everything is respected the same way.
     */
    fun guarded(cards: List<HomeCard>, hasLive: Boolean, disabledTabs: Set<String>, health: Boolean): List<HomeCard> =
        if (cards.isEmpty() && !hasLive && disabledTabs.isEmpty()) defaultCards(health) else cards

    fun groups(health: Boolean, live: LiveConfig? = null, remoteLabels: Map<String, String> = emptyMap(), disabledTabs: Set<String> = emptySet(), userOrder: List<String>? = null, en: Boolean = false): List<Group> {
        val base = homeCardsBase(health)
        val tx = i18n(health)
        fun title(b: Base, liveTitle: String?): String {
            // «الطوارئ» is the settled tile name; a remote/dashboard label
            // («النجدة») must not rename it back.
            if (b.id == "emergency") return HomeProfileChrome.tr("الطوارئ")
            val c = when (b.id) {
                "cards", "products" -> b.t
                else -> remoteLabels[b.id]?.trim()?.takeIf { it.isNotEmpty() && !it.isBannedLabel() } ?: tx["card_${b.id}_t"]?.takeIf { it.isNotEmpty() } ?: b.t
            }
            return liveTitle?.takeIf { it.isNotEmpty() } ?: c
        }
        fun desc(b: Base, liveDesc: String?): String {
            val c = when (b.id) {
                "cards", "products" -> b.d
                else -> tx["card_${b.id}_d"]?.takeIf { it.isNotEmpty() } ?: b.d
            }
            return liveDesc?.takeIf { it.isNotEmpty() } ?: c
        }
        fun card(b: Base, lt: String?, ld: String?) = HomeCard(b.id, title(b, lt), desc(b, ld), b.icon)
        val byId = base.associateBy { it.id }
        val hasLive = !live?.cards.isNullOrEmpty()
        // Dashboard order first (applyLiveCards), then the cards it did not name
        // in DEFAULT_ORDER — feeding applyLiveCards the raw base list made the
        // unnamed remainder jump to source order, a second silent reorder.
        // A user's own saved order still wins over the dashboard's (below).
        val defaultOrdered = DEFAULT_ORDER.mapNotNull { byId[it] } + base.filter { it.id !in DEFAULT_ORDER }
        val liveItems: List<HomeCard> by lazy { applyLiveCards(defaultOrdered, { it.id }, live, en).map { card(it.card, it.liveTitle, it.liveDescription) } }
        val baseItems = (if (hasLive) liveItems else DEFAULT_ORDER.mapNotNull { id -> byId[id]?.let { card(it, null, null) } })
            .filter { it.id in NEVER_HIDDEN || it.id !in disabledTabs }
        val grp: Pair<String, List<HomeCard>> = when {
            userOrder != null -> HomeProfileChrome.tr("ترتيبي") to (userOrder.distinct().mapNotNull { id -> baseItems.find { it.id == id } } + baseItems.filter { it.id !in userOrder })
            hasLive -> HomeProfileChrome.tr("أقسام رفيق") to liveItems
            else -> "" to DEFAULT_ORDER.mapNotNull { id -> byId[id]?.let { card(it, null, null) } }
        }
        val visible = grp.second.filter { it.id in NEVER_HIDDEN || it.id !in disabledTabs }
        val withEmergency = if (visible.any { it.id == "emergency" }) visible
            else listOfNotNull(byId["emergency"]?.let { card(it, null, null) }) + visible
        return listOf(Group(grp.first, withEmergency))
    }
}
