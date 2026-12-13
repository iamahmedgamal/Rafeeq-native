package eg.rafeeq.app.ui.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.BuildConfig
import eg.rafeeq.app.R
import eg.rafeeq.app.config.LiveConfig
import eg.rafeeq.app.config.applyLiveCards

/** HomeHub.jsx:76-83, 283-286 ported as pure functions. Arabic only (the app is Arabic-first). */
object HomeModel {
    private class Base(val id: String, val t: String, val d: String, val icon: Int)

    /** App.jsx HOME_CARDS, in source order (t/d are the App.jsx fallbacks). */
    private fun homeCardsBase(health: Boolean) = listOf(
        Base("community", "اسأل مجرب", "غرف نقاش ونقاط وبادجات", R.drawable.lucide_users),
        Base("expenses", "المصروفات", "سجّل مصروفك في ثواني", R.drawable.lucide_wallet),
        // «بطاقة اليوم» is held back: it opens CardsLane, which is still an honest «قيد البناء» stub, and a live card
        // in front of a not-built screen is the same defect as every dead control found today. Put the line back the
        // day the lane exists; nothing else about it changed.
        Base("products", "بدّل منتجك", "ابحث بالاسم أو الباركود", R.drawable.lucide_shopping_bag),
        Base("services", "خلّص ورقك", "الأوراق والرسوم وأقرب مكتب", R.drawable.lucide_landmark),
        Base("transit", "أروح إزاي؟", "مترو، ترددي، وقطارات", R.drawable.lucide_train),
        Base("worship", "صلاتك ومصحفك", "مصحف أوفلاين بعد أول تحميل، مواقيت، وأذكار", R.drawable.lucide_book_open),
    ) + listOf(
        // «بيتك» tile is filtered out of the Play build in groups() below (Ahmed, 28 Nov: whole tab
        // hidden from Play, kept in the website APK).
        Base("family", "بيتك", "البيت والعيلة", R.drawable.lucide_house),
        Base("bills", "فاتورتك بكام؟", "حاسبة شرائح الكهرباء والمياه", R.drawable.lucide_zap),
        Base("vault", "الخزنة", "مستنداتك بقفل", R.drawable.lucide_lock),
        Base("schools", "مدارس ولادك", "بوابات ومواقع", R.drawable.lucide_graduation_cap),
        Base("offices", "دليل المكاتب", "عناوين وتليفونات وأقرب مكتب", R.drawable.lucide_map_pin),
        Base("goals", "أهدافك", "وفّر وحقّق هدفك", R.drawable.lucide_target),
        // «سفر وفلوس» is not on the home screen until there is a documented country table behind it. The lane and
        // its code stay where they are; nothing is offered that a person would open and find empty.
    )

    /** i18nData.js ar card_<id>_t / _d, the strings the user actually sees. */
    private fun i18n(health: Boolean): Map<String, String> = mapOf(
        "card_services_t" to "خلّص ورقك", "card_services_d" to "الأوراق والرسوم وأقرب مكتب",
        "card_transit_t" to "أروح إزاي؟", "card_transit_d" to "مترو، ترددي، وقطارات",
        "card_family_t" to "بيتك", "card_family_d" to "البيت والعيلة",
        "card_worship_t" to "صلاتك ومصحفك", "card_worship_d" to "مصحف أوفلاين، مواقيت، وأذكار",
        "card_community_t" to "اسأل مجرب", "card_community_d" to "تجارب الناس ونصائح حقيقية",
        "card_products_t" to "بدّل منتجك", "card_products_d" to "ابحث بالاسم أو الباركود وراجع المصادر المتاحة",
        "card_cards_t" to "بطاقة اليوم", "card_cards_d" to "بطاقة جديدة كل يوم، احفظها وابعتها",
        "card_expenses_t" to "المصروفات", "card_expenses_d" to "سجّل مصروفك في ثواني",
        "card_bills_t" to "فواتيرك بكام؟", "card_bills_d" to "حاسبة الكهرباء والمياه والغاز",
        "card_vault_t" to "الخزنة", "card_vault_d" to "مستنداتك بأمان على جهازك",
        "card_schools_t" to "مدارس ولادك", "card_schools_d" to "بوابات ومواقع المدارس",
        "card_offices_t" to "دليل المكاتب", "card_offices_d" to "عناوين وتليفونات وأقرب مكتب",
        "card_abroad_t" to "سفر وفلوس", "card_abroad_d" to "عملات ودهب وتأشيرات وسفارات",
        "card_goals_t" to "أهدافك", "card_goals_d" to "وفّر لهدفك وتابع تقدّمك",
    )

    /** One default order for the home (Instinct item 6): the two lists disagreed, so the order a user saw
     * depended on which code path built it. This is the order users actually saw before the merge. */
    private val DEFAULT_ORDER = listOf("services", "worship", "transit", "family", "expenses", "community", "bills", "vault", "products", "schools", "offices", "goals")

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

    /** Bottom clearance INSIDE the scroll content, above the tab bar.
     * The FAB top sits fabBottomOffset + fabSize above the nav inset; the
     * tab bar already occupies tabBarHeight of that, and the nav inset
     * cancels (tab bar and FAB both pad by it). So the scroll content owes
     * 84 + 44 + 32 - 58 = 102dp, not 160 minus the Scaffold padding --
     * subtracting the full Scaffold pad (tab + nav) left the last grid row
     * under the FAB on a 390dp phone (screenshot 2026-12-13). */
    object HomeLayout {
        val fabSize = 44.dp
        val fabBottomOffset = 84.dp
        val fabClearanceGap = 32.dp
        val tabBarHeight = 58.dp
        val bottomClearance: Dp get() = fabBottomOffset + fabSize + fabClearanceGap - tabBarHeight
    }

    data class Group(val title: String, val cards: List<HomeCard>)

    /**
     * @param remoteLabels remoteCfg.labels (id -> title override, trimmed; blank ignored)
     * @param disabledTabs ids hidden by the app config
     * @param userOrder rfq_home_order from storage, or null
     */
    fun groups(health: Boolean, live: LiveConfig? = null, remoteLabels: Map<String, String> = emptyMap(), disabledTabs: Set<String> = emptySet(), userOrder: List<String>? = null): List<Group> {
        val base = homeCardsBase(health).filter { !(BuildConfig.PLAY_BUILD && it.id == "family") }
        val tx = i18n(health)
        fun title(b: Base, liveTitle: String?): String {
            val c = when (b.id) {
                "cards", "products" -> b.t
                else -> remoteLabels[b.id]?.trim()?.takeIf { it.isNotEmpty() } ?: tx["card_${b.id}_t"]?.takeIf { it.isNotEmpty() } ?: b.t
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
        val liveItems: List<HomeCard> by lazy { applyLiveCards(base, { it.id }, live, false).map { card(it.card, it.liveTitle, it.liveDescription) } }
        val baseItems = (if (hasLive) liveItems else DEFAULT_ORDER.mapNotNull { id -> byId[id]?.let { card(it, null, null) } }).filter { it.id !in disabledTabs }
        val grp: Pair<String, List<HomeCard>> = when {
            userOrder != null -> "ترتيبي" to (userOrder.mapNotNull { id -> baseItems.find { it.id == id } } + baseItems.filter { it.id !in userOrder })
            hasLive -> "أقسام رفيق" to liveItems
            else -> "" to DEFAULT_ORDER.mapNotNull { id -> byId[id]?.let { card(it, null, null) } }
        }
        return listOf(Group(grp.first, grp.second.filter { it.id !in disabledTabs }))
    }
}
