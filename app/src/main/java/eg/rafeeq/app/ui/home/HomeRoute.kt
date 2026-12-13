package eg.rafeeq.app.ui.home

import androidx.compose.runtime.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.HomeOrderStore

/** Home with its state read from AppServices.store (same legacy keys). Item 5 (2026-12-09): the prayer hero
 * reads the cached prayer day (the same cache the worship screen shows), so the countdown and the fasting line
 * are live offline; a fresh fetch still belongs to the worship screen. Weather and exchange have no live
 * source yet, so the strip still shows its empty state until one lands. */
@Composable
fun HomeRoute(services: AppServices, onOpen: (String) -> Unit, onTab: (String) -> Unit) {
    val health = services.flags.healthFeatures
    var order by remember { mutableStateOf(HomeOrderStore.load(services.store)) }
    val now = services.clock()
    // Cached prayer day only: no network from the home. When nothing is cached yet the hero keeps its
    // «اضغط لعرض مواقيت الصلاة» empty state.
    val prayerSnapshot = remember(now.epochSecond / 60) { eg.rafeeq.app.worship.ui.WorshipCache.snapshot(services.store) }
    val prayerCalendar = remember(now.epochSecond / 60) { eg.rafeeq.app.worship.ui.WorshipCache.calendar(services.store) }
    val prayerState = remember(prayerSnapshot, prayerCalendar, now.epochSecond / 60) {
        eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(prayerSnapshot, prayerCalendar, now)
    }
    // Live line, fixed place/size, app's own texts: Friday two parts on the card
    // («الصلاة على النبي» stays its own notification in SmartTemplates); other
    // days the fasting/occasion reminder in the app's wording.
    val fastingTitle = remember(prayerSnapshot, now.epochSecond / 60) {
        val cairoDate = java.time.LocalDate.ofInstant(now, eg.rafeeq.app.worship.PrayerCalendar.EGYPT)
        if (cairoDate.dayOfWeek == java.time.DayOfWeek.FRIDAY) "جمعة مباركة · لا تنسَ سورة الكهف"
        else eg.rafeeq.app.worship.WorshipHelpers.getFastingReminder(prayerSnapshot?.hijri ?: "", now, eg.rafeeq.app.worship.PrayerCalendar.EGYPT)?.let { r ->
            if (r.kind == "sunnah" && r.title.startsWith("غداً")) "صيام ${r.title} · سُنة مستحبة" else r.title
        }
    }
    // Item 10 (2026-12-09): the card of the day, computed from the Cairo calendar day alone.
    val dailyCard = remember(now.epochSecond / 86400) {
        val cairoDay = java.time.LocalDate.ofInstant(now, eg.rafeeq.app.worship.PrayerCalendar.EGYPT).toString()
        eg.rafeeq.app.cards.DailyCardDeck.cardForDay(cairoDay)
    }
    val prayerPlace = remember(prayerSnapshot) {
        prayerSnapshot?.gov?.takeIf { it.isNotBlank() }
            ?: eg.rafeeq.app.worship.PrayerCities.label(eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store)).ifBlank { null })
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Remote control pack (local read): disabled tiles hidden, title overrides
    // applied; bundled defaults change nothing until the dashboard publishes.
    val remote = remember { eg.rafeeq.app.config.RemoteConfigStore.load(ctx) }
    val group = remember(order, health, remote) {
        HomeModel.groups(health, remoteLabels = remote.labels(), disabledTabs = remote.disabledIds(health), userOrder = order).first()
    }
    val rows = remember(now.epochSecond / 60) {
        TodayRows(
            trip = TodayData.nextTrip(services.store.get("rfq_trips")),
        )
    }
    // A store that will not parse is not «0.00 ج.م». The read seam keeps "nothing recorded" and "cannot read it"
    // apart, and on the second the card states no total at all rather than a false one.
    val expenses = if (ExpensesLog.loadExpensesState(KvExpenses(services.store), now) is eg.rafeeq.app.storage.Stored.Broken) null
    else ExpensesLog.expensesWidgetData(KvExpenses(services.store), now)["expToday"]?.removePrefix("النهارده ")
    // The offline guide answers from the app's own data, and it was handed five empty lists, so a service, a metro
    // station, a bus route, a school and the emergency numbers all came back "not in the directory" about things the
    // app ships. Read once: the services and schools assets and the bundled transit data.
    val guide = remember {
        fun asset(path: String) = try { ctx.assets.open(path).bufferedReader().use { it.readText() } } catch (e: Exception) { null }
        fun raw(id: Int) = try { ctx.resources.openRawResource(id).bufferedReader().use { it.readText() } } catch (e: Exception) { null }
        eg.rafeeq.app.assistant.AssistantDataLoader.build(
            servicesJson = asset("data/services.json"),
            schoolsJson = asset("data/schools.json"),
            transitJson = raw(eg.rafeeq.app.R.raw.transit_data)
        )
    }
    var askOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var tourStep by remember { mutableStateOf(-1) }
    HomeScreen(
        prayer = prayerState, prayerPlace = prayerPlace, fastingTitle = fastingTitle, dailyCard = dailyCard,
        cards = group.cards, groupTitle = group.title, userOrder = order, healthFeatures = health, todayRows = rows,
        disabledTabs = remote.disabledIds(health),
        abroadActive = remote.isEnabled("abroad", health),
        worshipActive = remote.isEnabled("worship", health),
        expensesThisMonth = expenses,
        now = java.util.Date.from(now),
        // No Pro badge on the home: Pro identity lives in «حسابي» only.
        unreadInbox = eg.rafeeq.app.inbox.InboxStore.unread(eg.rafeeq.app.inbox.InboxStore.load(services.store), eg.rafeeq.app.inbox.InboxStore.seen(services.store)),
        onSaveOrder = { order = it; HomeOrderStore.save(services.store, it) },
        updateBanner = { eg.rafeeq.app.profile.UpdateBanner(services) },
        onOpen = onOpen, onTab = onTab, onAsk = { askOpen = true }, onSearch = { searchOpen = true }, onTour = { tourStep = 0 }, onBell = { onOpen("inbox") }, onSupport = { onOpen("community") },
    )
    // The search box is a screen over the app's own data, opened from the field at the top of the home.
    if (searchOpen) eg.rafeeq.app.search.ui.SearchSheet(
        context = ctx, onOpen = { target -> searchOpen = false; onOpen(target) }, onClose = { searchOpen = false }
    )
    if (tourStep >= 0) eg.rafeeq.app.tutorial.TourDialog(tourStep, { tourStep = it }, { eg.rafeeq.app.tutorial.TourData.markDone(services.store); tourStep = -1 })
    if (askOpen) androidx.compose.ui.window.Dialog(onDismissRequest = { askOpen = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        eg.rafeeq.app.assistant.ui.AskRafeeqSheet(
            services = services,
            // The live client: /api/ai with the signed-in user's ID token, or the hashed-IP guest key when signed
            // out. With the offline Http stub every ask comes back empty and the sheet answers from the guide.
            backend = androidx.compose.runtime.remember(services) {
                eg.rafeeq.app.assistant.ui.HttpAiBackend(services.http) { services.auth.idToken() }
            },
            data = guide,
            health = health, onClose = { askOpen = false },
        )
    }
}

