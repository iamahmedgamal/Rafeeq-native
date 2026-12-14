package eg.rafeeq.app.ui.home

import androidx.compose.runtime.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.HomeOrderStore

/** Home with its state read from AppServices.store (same legacy keys). The prayer hero reads the cached
 * prayer day (the same cache the worship screen shows), so the countdown and the fasting line are live
 * offline. On a first run with nothing cached it fetches the picked place — Cairo by default, no location
 * permission asked — through the same AlAdhan source the worship screen uses, and writes it to that cache,
 * so the card shows the next prayer, its time and the countdown instead of asking for a city. */
@Composable
fun HomeRoute(services: AppServices, onOpen: (String) -> Unit, onTab: (String) -> Unit) {
    val health = services.flags.healthFeatures
    var order by remember { mutableStateOf(HomeOrderStore.load(services.store)) }
    val now = java.time.Instant.ofEpochMilli(homeClock(60_000L) { services.clock().toEpochMilli() })
    val cairoDate = now.atZone(eg.rafeeq.app.worship.PrayerCalendar.EGYPT).toLocalDate()
    val prayerSnapshot = remember(now.epochSecond / 60) { eg.rafeeq.app.worship.ui.WorshipCache.snapshot(services.store) }
    val prayerCalendar = remember(now.epochSecond / 60) { eg.rafeeq.app.worship.ui.WorshipCache.calendar(services.store) }
    // Days fetched by the home itself on a cache miss (first run). They join the cached calendar below and
    // are written back through WorshipCache.saveDays, the one writer the worship screen also uses.
    var fetchedDays by remember { mutableStateOf<List<eg.rafeeq.app.worship.PrayerDay>>(emptyList()) }
    val prayerState = remember(prayerSnapshot, prayerCalendar, fetchedDays, now.epochSecond / 60) {
        eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(prayerSnapshot, prayerCalendar + fetchedDays, now)
    }
    val hijri = prayerCalendar.orEmpty().firstOrNull { it.dateKey == cairoDate.toString() && it.hijri.isNotBlank() }?.hijri
        ?: prayerSnapshot?.takeIf { it.dateKey == cairoDate.toString() && it.hijri.isNotBlank() }?.hijri
        ?: DateText.hijriKey(java.util.Date.from(now))
    val fastingTitle = remember(hijri, cairoDate) {
        val reminder = eg.rafeeq.app.worship.WorshipHelpers.getFastingReminder(hijri, now, eg.rafeeq.app.worship.PrayerCalendar.EGYPT)
        val title = reminder?.let { HomePrayerText.fastingLine(it.kind, it.title) }
        HomeTime.occasion(hijri, cairoDate.dayOfWeek == java.time.DayOfWeek.FRIDAY, title)
    }
    val dailyCard = remember(cairoDate) {
        eg.rafeeq.app.cards.DailyCardDeck.cardForDay(cairoDate.toString())
    }
    val prayerPlace = remember(prayerSnapshot) {
        prayerSnapshot?.gov?.takeIf { it.isNotBlank() }
            ?: eg.rafeeq.app.worship.PrayerCities.label(eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store)).ifBlank { null })
                .ifBlank { "القاهرة" }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Cache miss: fetch the picked place, Cairo when nothing was picked. The place
    // resolves exactly as on the worship screen — including a GPS fix when the
    // person explicitly chose «حسب موقعي» and permission is already granted (no
    // permission is asked here) — so home and worship never fetch two different
    // places and show two different Fajr times. A failed fetch leaves the card
    // on its preparing line and the next launch retries.
    LaunchedEffect(Unit) {
        val cached = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(prayerSnapshot, prayerCalendar, now)
        if (cached.next == null) {
            val cityKey = eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store))
            val autoMode = services.store.get(eg.rafeeq.app.worship.ui.WorshipCache.CITY_MODE_KEY) == "auto"
            val gpsFix = if (autoMode && services.location.permitted) services.location.current() else null
            val place = eg.rafeeq.app.worship.PrayerPicker.resolve(
                services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_KEY).orEmpty(),
                services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_CITY_KEY).orEmpty(),
                cityKey, gpsFix,
            )
            val source = if (place.byCoords) eg.rafeeq.app.worship.ui.HttpPrayerTimesSource(services.http, true, place.latitude, place.longitude, place.method)
                else eg.rafeeq.app.worship.ui.HttpPrayerTimesSource(services.http)
            val window = eg.rafeeq.app.worship.PrayerMonthWindow.start(cairoDate)
            val days = try { source.month(place.city, window.year, window.monthValue) } catch (e: Exception) { null }
            if (!days.isNullOrEmpty()) {
                fetchedDays = days
                val snapshot = (days.firstOrNull { it.dateKey == cairoDate.toString() } ?: days.firstOrNull())
                    ?.copy(gov = prayerPlace)
                eg.rafeeq.app.worship.ui.WorshipCache.saveDays(services.store, days, snapshot) { fresh, snap ->
                    eg.rafeeq.app.widget.PrayerWidgetPush.save(
                        ctx, fresh,
                        place = snap?.gov ?: prayerPlace,
                        method = snap?.methodName.orEmpty(),
                        dhikr = eg.rafeeq.app.worship.WorshipData.ADHKAR.map { it.text },
                    )
                }
            }
        }
    }
    // Remote control pack (local read): disabled tiles hidden, title overrides
    // and the dashboard's home-card order applied (remote.live, item 21 — this
    // call used to omit live=, so applyLiveCards never saw a dashboard order);
    // bundled defaults change nothing until the dashboard publishes. A user's
    // own saved order still wins over the dashboard's inside groups().
    val remote = remember { eg.rafeeq.app.config.RemoteConfigStore.load(ctx) }
    val group = remember(order, health, remote) {
        HomeModel.groups(health, live = remote.live, remoteLabels = remote.labels(), disabledTabs = remote.disabledIds(health), userOrder = order).first()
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
    // Delay reading and parsing bundled directories until the assistant is requested.
    var askOpen by remember { mutableStateOf(false) }
    var cachedGuide by remember(ctx) { mutableStateOf<eg.rafeeq.app.assistant.AssistantData?>(null) }
    LaunchedEffect(askOpen, ctx) {
        if (askOpen && cachedGuide == null) {
            cachedGuide = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                fun asset(path: String) = try { ctx.assets.open(path).bufferedReader().use { it.readText() } } catch (_: java.io.IOException) { null }
                fun raw(id: Int) = try { ctx.resources.openRawResource(id).bufferedReader().use { it.readText() } } catch (_: java.io.IOException) { null }
                eg.rafeeq.app.assistant.AssistantDataLoader.build(
                    servicesJson = asset("data/services.json"),
                    schoolsJson = asset("data/schools.json"),
                    transitJson = raw(eg.rafeeq.app.R.raw.transit_data)
                )
            }
        }
    }
    val account = services.auth.user?.uid
    val entitlement = services.entitlements
    var showPro by remember(account, entitlement) { mutableStateOf(entitlement.resolved && entitlement.pro) }
    LaunchedEffect(account, entitlement) {
        if (account != null && !entitlement.resolved) showPro = entitlement.refresh()
    }
    var weather by remember { mutableStateOf<WeatherNow?>(null) }
    var usdRate by remember { mutableStateOf<Double?>(null) }
    // Weather follows the chosen prayer place (Muse review 2026-12-14):
    // a picked country/governorate sends its own coordinates and label;
    // GPS mode (no picked city) uses an already-permitted fix, never a
    // prompt from Home; no pick and no fix keeps the Cairo default the
    // prayer card itself uses. Re-runs when the prayer place changes.
    LaunchedEffect(prayerPlace) {
        val cityKey = eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store))
        val place = eg.rafeeq.app.worship.PrayerPicker.resolve(
            services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_KEY).orEmpty(),
            services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_CITY_KEY).orEmpty(),
            cityKey, null,
        )
        val fix = if (cityKey.isBlank() && !place.byCoords && services.location.permitted)
            runCatching { services.location.current() }.getOrNull() else null
        val coords = when {
            fix != null -> fix.lat to fix.lng
            place.byCoords -> place.latitude?.let { lat -> place.longitude?.let { lng -> lat to lng } }
            else -> eg.rafeeq.app.worship.PrayerCities.coordsOf(place.city)
        }
        val label = when {
            fix != null -> prayerPlace
            place.byCoords -> place.city.orEmpty()
            else -> eg.rafeeq.app.worship.PrayerCities.label(place.city)
        }.takeIf { it.isNotBlank() }
        weather = if (coords == null) null else eg.rafeeq.app.weather.Weather.fetchLocal(coords.first, coords.second, label, System.currentTimeMillis(),
            http = object : eg.rafeeq.app.weather.WeatherHttp { override suspend fun get(url: String) = runCatching { services.http.getJson(url) }.getOrNull() },
            cache = object : eg.rafeeq.app.weather.WeatherCache {
                override fun read() = services.store.get("rafeeq_weather_cache_v2")?.let { runCatching { val o = org.json.JSONObject(it); if (!o.has("temp") || o.optString("label").isBlank() || o.optString("city").isBlank()) null else eg.rafeeq.app.weather.WeatherPayload(o.optInt("temp"), o.optString("label"), o.optString("city"), o.optString("coordTag"), o.optBoolean("isGps"), o.optLong("ts")) }.getOrNull() }
                override fun write(p: eg.rafeeq.app.weather.WeatherPayload) { services.store.set("rafeeq_weather_cache_v2", org.json.JSONObject().put("temp", p.temp).put("label", p.label).put("city", p.city).put("coordTag", p.coordTag).put("isGps", p.isGps).put("ts", p.ts).toString()) }
            },
            resolver = object : eg.rafeeq.app.weather.CityResolver { override suspend fun resolve(lat: Double, lng: Double) = "" }
        )?.let { WeatherNow(it.city, it.temp, it.label) }
    }
    // The dollar is its own effect: a slow/failed weather fetch can never
    // hold it back, and a guest asks with no token (idToken() is null
    // signed out, so no Authorization header is sent).
    LaunchedEffect(Unit) {
        usdRate = eg.rafeeq.app.fx.FxLoader.load(System.currentTimeMillis(),
            cache = object : eg.rafeeq.app.fx.FxCache {
                override fun read() = services.store.get("rafeeq_fx_cache_v4_geneh")?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
                override fun write(snapshotWithTs: org.json.JSONObject) { services.store.set("rafeeq_fx_cache_v4_geneh", snapshotWithTs.toString()) }
            },
            backend = object : eg.rafeeq.app.fx.FxBackend {
                override suspend fun token() = services.auth.idToken()
                override suspend fun get(token: String?) = services.http.getJson("/api/ip?action=exchange_rates_geneh_v1", if (token.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $token"))
            }
        )?.usd
    }
    var searchOpen by remember { mutableStateOf(false) }
    var tourStep by remember { mutableStateOf(-1) }
    HomeScreen(
        prayer = prayerState, prayerPlace = prayerPlace, fastingTitle = fastingTitle, dailyCard = dailyCard,
        cards = group.cards, groupTitle = group.title, userOrder = order, healthFeatures = health, todayRows = rows,
        disabledTabs = remote.disabledIds(health),
        abroadActive = remote.isEnabled("abroad", health),
        worshipActive = remote.isEnabled("worship", health),
        expensesThisMonth = expenses, weather = weather, usdRate = usdRate,
        now = java.util.Date.from(now),
        isPro = showPro && entitlement.pro,
        hijriText = DateText.hijriApiToWords(hijri),
        unreadInbox = eg.rafeeq.app.inbox.InboxStore.unread(eg.rafeeq.app.inbox.InboxStore.load(services.store), eg.rafeeq.app.inbox.InboxStore.seen(services.store)),
        onSaveOrder = { order = it; HomeOrderStore.save(services.store, it) },
        updateBanner = { eg.rafeeq.app.profile.UpdateBanner(services) },
        onOpen = onOpen, onTab = onTab, onAsk = { askOpen = true }, onSearch = { searchOpen = true }, onTour = { tourStep = 0 }, onBell = { onOpen("inbox") }, onSupport = { onOpen("community") },
    )
    // The search box is a screen over the app's own data, opened from the field at the top of the home.
    if (searchOpen) eg.rafeeq.app.search.ui.SearchSheet(
        context = ctx, disabled = remote.disabledIds(health), onOpen = { target -> searchOpen = false; onOpen(target) }, onClose = { searchOpen = false }
    )
    if (tourStep >= 0) eg.rafeeq.app.tutorial.TourDialog(tourStep, { tourStep = it }, { eg.rafeeq.app.tutorial.TourData.markDone(services.store); tourStep = -1 })
    // A real bottom sheet (AskFab.kt), not a transparent Dialog: anchored,
    // scrimmed, swipe-to-dismiss. The live client inside it talks to /api/ai
    // with the signed-in user's ID token, or the hashed-IP guest key when
    // signed out; a failed ask answers from the guide instead.
    if (askOpen) AskRafeeqModalSheet(services, cachedGuide, health) { askOpen = false }
}

