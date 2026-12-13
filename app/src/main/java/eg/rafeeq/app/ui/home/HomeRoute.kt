package eg.rafeeq.app.ui.home

import androidx.compose.runtime.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.HomeOrderStore

/** Home with its state read from AppServices.store (same legacy keys). Item 5 (2026-12-09): the prayer hero
 * reads the cached prayer day (the same cache the worship screen shows), so the countdown and the fasting line
 * are live offline; when the cache has no next prayer (fresh install) Home fetches once through the worship
 * screen's own source so the first card is never empty. Weather and exchange have no live
 * source yet, so the strip still shows its empty state until one lands. */
@Composable
fun HomeRoute(services: AppServices, onOpen: (String) -> Unit, onTab: (String) -> Unit) {
    val health = services.flags.healthFeatures
    var order by remember { mutableStateOf(HomeOrderStore.load(services.store)) }
    val now = services.clock()
    // Cached prayer day first (live offline), but a fresh install has no cache
    // and the first card on Home must not be a bare title (390dp screenshot
    // 2026-12-13): when the cache yields no next prayer, fetch through the
    // same source/place resolution the worship screen uses and save through
    // the same writer, so Home, worship and the widget agree.
    var prayerSnapshot by remember { mutableStateOf(eg.rafeeq.app.worship.ui.WorshipCache.snapshot(services.store)) }
    var prayerCalendar by remember { mutableStateOf(eg.rafeeq.app.worship.ui.WorshipCache.calendar(services.store)) }
    var prayerLoading by remember { mutableStateOf(false) }
    var prayerFailed by remember { mutableStateOf(false) }
    val prayerState = remember(prayerSnapshot, prayerCalendar, now.epochSecond / 60) {
        eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(prayerSnapshot, prayerCalendar, now)
    }
    val fetchCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(prayerState.next == null) {
        if (prayerState.next != null || prayerLoading) return@LaunchedEffect
        prayerLoading = true
        try {
            val kv = eg.rafeeq.app.lanes.KvWorship(services.store)
            val cityKey = eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(kv)
            val fix = if (cityKey.isEmpty() && services.location.permitted) services.location.current() else null
            val place = eg.rafeeq.app.worship.PrayerPicker.resolve(
                services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_KEY).orEmpty(),
                services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_CITY_KEY).orEmpty(),
                cityKey, fix,
            )
            val source = if (place.byCoords)
                eg.rafeeq.app.worship.ui.HttpPrayerTimesSource(services.http, true, place.latitude, place.longitude, place.method)
            else eg.rafeeq.app.worship.ui.HttpPrayerTimesSource(services.http)
            val today = eg.rafeeq.app.worship.PrayerToday.today(now, place, prayerSnapshot?.timezone)
            val window = eg.rafeeq.app.worship.PrayerMonthWindow.start(today)
            val days = try { source.month(place.city, window.year, window.monthValue) } catch (e: Exception) { null }
            if (days.isNullOrEmpty()) {
                prayerFailed = true
            } else {
                val snap = (days.firstOrNull { it.dateKey == today.toString() } ?: days.firstOrNull())?.let { day ->
                    day.copy(gov = day.gov.ifBlank { eg.rafeeq.app.worship.PrayerCities.label(cityKey.ifBlank { null }) })
                }
                prayerCalendar = days
                prayerSnapshot = snap
                eg.rafeeq.app.worship.ui.WorshipCache.saveDays(kv, days, snap) { fresh, s ->
                    eg.rafeeq.app.widget.PrayerWidgetPush.save(
                        fetchCtx, fresh,
                        place = s?.gov.orEmpty(),
                        method = s?.methodName.orEmpty(),
                        dhikr = eg.rafeeq.app.worship.WorshipData.ADHKAR.map { it.text },
                    )
                }
            }
        } finally {
            prayerLoading = false
        }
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
    else ExpensesLog.expensesWidgetData(KvExpenses(services.store), now)["expMain"]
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
        prayerEmptyText = when {
            prayerLoading -> "بنحمّل مواقيت الصلاة…"
            prayerFailed -> "اضغط لعرض مواقيت الصلاة"
            else -> "اضغط لعرض مواقيت الصلاة"
        },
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

