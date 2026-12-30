package eg.rafeeq.app.ui.home

import kotlinx.coroutines.launch
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.runtime.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.HomeOrderStore
import eg.rafeeq.app.storage.HomeLayout
import eg.rafeeq.app.storage.HomeLayoutStore
import eg.rafeeq.app.storage.HomeHintStore

/** Home with its state read from AppServices.store (same legacy keys). The prayer hero reads the cached
 * prayer day (the same cache the worship screen shows), so the countdown and the fasting line are live
 * offline, and every launch also fetches the picked place fresh — Cairo by default, no location
 * permission asked — through the same AlAdhan source the worship screen uses, writing it back to that
 * cache, so home and worship never disagree and the card shows the next prayer, its time and the
 * countdown instead of asking for a city. */
@Composable
fun HomeRoute(services: AppServices, onOpen: (String) -> Unit, onTab: (String) -> Unit) {
    val health = services.flags.healthFeatures
    // Sharing the card of the day from Home, not only from the cards lane (Gemini's 48-shot review, item 19): the
    // card is drawn as a share poster and carries the app's own mark, so the one place a person sees it every day
    // had no way to send it. Same renderer and same file as the lane - one implementation, two doors.
    val shareScope = androidx.compose.runtime.rememberCoroutineScope()
    val account = services.auth.user?.uid
    val revision = HomeOrderStore.revision.collectAsState().value
    val order = remember(services.store, account, revision) { HomeOrderStore.visible(services.store) }
    val layoutVersion = HomeLayoutStore.revision.collectAsState().value
    val savedLayout = remember(services.store, account, layoutVersion) { HomeLayoutStore.read(services.store) }
    val layout = savedLayout ?: HomeLayout()
    var hintSeen by remember { mutableStateOf(HomeHintStore.seen(services.store)) }
    // First session on this install, captured before the effect below marks
    // the hint seen. `isNewUser` was never passed to HomeScreen, so the
    // quick-tour link (and the daily card's new-user rule) never fired for
    // anybody. Gating on the first session, not just `tour_done`, keeps
    // existing users — who never saw the link, so never set the flag —
    // from suddenly counting as new after this fix.
    val firstSession = remember { !HomeHintStore.seen(services.store) }
    // Taught once per install: the flag is written the first time the home draws the hint, not when
    // somebody touches it. hintSeen stays false for the rest of this first run, so the line is
    // readable on the launch that shows it and gone on every cold start after that — including for
    // the person who opened the app twice and never opened edit mode.
    LaunchedEffect(Unit) { if (!HomeHintStore.seen(services.store)) HomeHintStore.mark(services.store) }
    val now = java.time.Instant.ofEpochMilli(homeClock(60_000L) { services.clock().toEpochMilli() })
    val cairoDate = now.atZone(eg.rafeeq.app.worship.PrayerCalendar.EGYPT).toLocalDate()
    val prayerSnapshot = remember(now.epochSecond / 60) { eg.rafeeq.app.worship.ui.WorshipCache.snapshot(services.store) }
    val prayerCalendar = remember(now.epochSecond / 60) { eg.rafeeq.app.worship.ui.WorshipCache.calendar(services.store) }
    // Days fetched by the home itself on launch. They join the cached calendar below and
    // are written back through WorshipCache.saveDays, the one writer the worship screen also uses.
    var fetchedDays by remember { mutableStateOf<List<eg.rafeeq.app.worship.PrayerDay>>(emptyList()) }
    var fetchedSnapshot by remember { mutableStateOf<eg.rafeeq.app.worship.PrayerDay?>(null) }
    var prayerLoadFinished by remember { mutableStateOf(false) }
    var prayerRetry by remember { mutableIntStateOf(0) }
    // The fresh snapshot wins over the cached one: getDatedPrayerState lets the
    // snapshot overwrite today's calendar day, so a stale cached snapshot (another
    // city, another fetch) used to pin the home card a minute away from worship.
    val prayerState = remember(prayerSnapshot, prayerCalendar, fetchedDays, fetchedSnapshot, now.epochSecond / 60) {
        // A fresh location's partial response must not borrow missing days from the old location.
        // WorshipCache.saveDays also replaces the calendar instead of merging different requests.
        eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(
            fetchedSnapshot ?: prayerSnapshot, fetchedDays.takeIf { it.isNotEmpty() } ?: prayerCalendar, now,
        )
    }
    val hijri = prayerCalendar.orEmpty().firstOrNull { it.dateKey == cairoDate.toString() && it.hijri.isNotBlank() }?.hijri
        ?: prayerSnapshot?.takeIf { it.dateKey == cairoDate.toString() && it.hijri.isNotBlank() }?.hijri
        ?: DateText.hijriKey(java.util.Date.from(now))
    val tomorrowHijri = prayerCalendar.orEmpty()
        .firstOrNull { it.dateKey == cairoDate.plusDays(1).toString() && it.hijri.isNotBlank() }?.hijri
        ?: DateText.hijriKey(java.util.Date.from(now.plusSeconds(86_400L)))
    // Today's fast ends at Maghrib: after it, the line must not still say
    // «صيام الخميس» on Thursday evening. Maghrib comes from the same dated
    // prayer day the card renders; with no timings, the next prayer still
    // tells us — Isha next, or tomorrow's Fajr next, means Maghrib passed.
    val nextPrayer = prayerState.next
    val afterMaghrib = prayerState.today
        ?.let { eg.rafeeq.app.worship.PrayerCalendar.prayerInstant(it.dateKey, it.timings["Maghrib"], eg.rafeeq.app.worship.PrayerCalendar.EGYPT) }
        ?.let { !now.isBefore(it) }
        ?: (nextPrayer?.key == "Isha" ||
            (nextPrayer?.key == "Fajr" && nextPrayer.dateKey != prayerState.todayKey))
    // Minute key: `now` already ticks every minute (homeClock above), and
    // keying on it re-runs this block as Maghrib passes, so the line clears
    // on the open screen instead of waiting for a reopen.
    val fastingTitle = remember(hijri, tomorrowHijri, cairoDate, afterMaghrib, now.epochSecond / 60) {
        // Dar al-Ifta gate: Egypt's announced month settles the day, not the calculated calendar.
        val egyptToday = eg.rafeeq.app.worship.HijriEgypt.dayFor(cairoDate.toString())
        val egyptTomorrow = eg.rafeeq.app.worship.HijriEgypt.dayFor(cairoDate.plusDays(1).toString())
        val resolvedHijri = if (egyptToday?.resolved == true) egyptToday.key() else hijri
        val resolvedTomorrow = if (egyptTomorrow?.resolved == true) egyptTomorrow.key() else tomorrowHijri
        val reminder = eg.rafeeq.app.worship.WorshipHelpers.fastingForDay(
            resolvedHijri, now, eg.rafeeq.app.worship.PrayerCalendar.EGYPT,
            unresolved = egyptToday?.resolved != true,
            afterMaghrib = afterMaghrib,
        )
        val title = reminder?.let { HomePrayerText.fastingLine(it.kind, it.title) }
        HomeTime.occasion(
            resolvedHijri, cairoDate.dayOfWeek == java.time.DayOfWeek.FRIDAY, title,
            dateKey = cairoDate.toString(), tomorrowHijri = resolvedTomorrow,
            resolved = egyptToday?.resolved == true,
            tomorrowResolved = egyptTomorrow?.resolved == true,
        )
    }
    val cardContext = androidx.compose.ui.platform.LocalContext.current
    val dailyCard = remember(cairoDate) {
        eg.rafeeq.app.cards.PublishedDailyCards.cardForDay(cardContext, cairoDate.toString())
    }
    val prayerPlace = remember(prayerSnapshot, fetchedSnapshot) {
        fetchedSnapshot?.gov?.takeIf { it.isNotBlank() }
            ?: prayerSnapshot?.gov?.takeIf { it.isNotBlank() }
            ?: eg.rafeeq.app.worship.PrayerCities.label(eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store)).ifBlank { null })
                .ifBlank { HomeProfileChrome.tr("القاهرة") }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // The prayer place, resolved exactly as PrayersScreen resolves it: a device fix
    // only in explicit «حسب موقعي» (auto) mode and only with permission already
    // granted — no permission is ever asked from home — else the picked country /
    // governorate, Cairo when nothing was picked.
    // The same request identity as WorshipScreen. Manual/country picks can be
    // compared synchronously; auto mode waits for the already existing location check.
    fun requestKeyFor(place: eg.rafeeq.app.worship.PrayerPlace): String =
        listOf(place.city, place.latitude, place.longitude, place.method,
            eg.rafeeq.app.worship.AsrSchool.read(services.store),
            eg.rafeeq.app.worship.HighLatitudeRule.read(services.store)).joinToString("|")
    val isAutoWithPermission = services.store.get(eg.rafeeq.app.worship.ui.WorshipCache.CITY_MODE_KEY) == "auto" &&
        services.location.permitted
    val explicitPlace = eg.rafeeq.app.worship.PrayerPicker.resolve(
        services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_KEY).orEmpty(),
        services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_CITY_KEY).orEmpty(),
        eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store)), null,
    )
    var resolvedRequestKey by remember { mutableStateOf<String?>(null) }
    val expectedRequestKey = if (isAutoWithPermission) resolvedRequestKey else requestKeyFor(explicitPlace)
    val cachedRequestKey = services.store.get("rafeeq_prayer_cached_request")
    val prayerCacheWarning = if (HomeRules.cachedPrayerPlaceUnconfirmed(
            prayerState.next != null, cachedRequestKey, expectedRequestKey,
        )) {
        val cachedPlace = (fetchedSnapshot ?: prayerSnapshot)?.gov?.takeIf { it.isNotBlank() }
        if (cachedPlace != null)
            HomeProfileChrome.tr("مواقيت محفوظة لـ {place}، مش مؤكدة للمكان أو الإعدادات المختارة.", mapOf("place" to cachedPlace))
        else HomeProfileChrome.tr("المواقيت المحفوظة مش مؤكدة للمكان أو الإعدادات المختارة.")
    } else null
    suspend fun resolvePlace(): eg.rafeeq.app.worship.PrayerPlace {
        val autoMode = services.store.get(eg.rafeeq.app.worship.ui.WorshipCache.CITY_MODE_KEY) == "auto"
        val fix = if (autoMode && services.location.permitted) services.location.current() else null
        return eg.rafeeq.app.worship.PrayerPicker.resolve(
            services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_KEY).orEmpty(),
            services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_CITY_KEY).orEmpty(),
            eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store)),
            fix,
        )
    }
    // A launch always fetches, cache or no cache — the same rule, place and source
    // as the worship screen, so home and worship can never sit a minute apart on
    // different fetches (Fajr 05:11 home / 05:10 worship, video 2026-12-14). The
    // cache stays on screen while the fetch runs; a failed fetch keeps it
    // (on a first run with no cache the card stays on its preparing line
    // and the next launch retries — report39).
    // Key on the stable Home date rather than the fetched state timezone: a
    // foreign response must not cancel its own cache update.
    LaunchedEffect(prayerRetry, cairoDate) {
        prayerLoadFinished = false
        if (isAutoWithPermission) resolvedRequestKey = null
        run {
            // Muse, 16 Dec: the widget must never say «افتح رفيق عشان نعرف مكانك» while the app
            // itself is already showing a place from cache. Seed it from the cached calendar first;
            // the fresh fetch below overwrites it when it lands, and a failed fetch leaves the
            // widget on the same days the home card is showing.
            val cachedDays = prayerCalendar.orEmpty()
            if (cachedDays.isNotEmpty()) {
                eg.rafeeq.app.widget.PrayerWidgetPush.save(
                    ctx, cachedDays,
                    place = prayerPlace,
                    method = prayerSnapshot?.methodName.orEmpty(),
                    dhikr = eg.rafeeq.app.worship.WorshipData.ADHKAR.map { it.text },
                )
            }
            val place = resolvePlace()
            val source = if (place.byCoords) eg.rafeeq.app.worship.ui.HttpPrayerTimesSource(services.http, true, place.latitude, place.longitude, place.method, eg.rafeeq.app.worship.AsrSchool.read(services.store), eg.rafeeq.app.worship.HighLatitudeRule.read(services.store))
                else eg.rafeeq.app.worship.ui.HttpPrayerTimesSource(services.http, asrSchool = eg.rafeeq.app.worship.AsrSchool.read(services.store), hlRule = eg.rafeeq.app.worship.HighLatitudeRule.read(services.store))
            // A country/GPS pick's date is not necessarily Cairo's date. Reuse only a zone
            // that was validated for this exact selected request, not the previous city's cache.
            val requestKey = requestKeyFor(place)
            resolvedRequestKey = requestKey
            val cachedZone = prayerSnapshot?.timezone?.takeIf {
                services.store.get("rafeeq_prayer_cached_request") == requestKey
            }
            val placeDate = eg.rafeeq.app.worship.PrayerToday.today(now, place, cachedZone)
            val window = eg.rafeeq.app.worship.PrayerMonthWindow.start(placeDate)
            val days = try {
                source.month(place.city, window.year, window.monthValue)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) { null }
            val currentDay = days?.let { eg.rafeeq.app.worship.PrayerCalendarCoverage.currentDay(it, now) }
            if (!days.isNullOrEmpty() && currentDay != null) {
                // Name the place these days are actually for. label(place.city) is "" for a GPS
                // fix (city is null), so the card and widget used to fall back to the stale
                // prayerPlace — «القاهرة» over another city's times. GPS reverse-geocodes like
                // the worship screen; a picked country names country and city.
                val fetchedPlaceLabel = if (place.byCoords && place.city == null && place.latitude != null && place.longitude != null)
                    eg.rafeeq.app.worship.DeviceCity.resolve(services.http, place.latitude, place.longitude)
                else eg.rafeeq.app.worship.PrayerPicker.placeLabel(
                    services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_KEY).orEmpty(),
                    services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_CITY_KEY).orEmpty(),
                    eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store)),
                    fromDevice = false,
                )
                val snapshot = currentDay.copy(gov = fetchedPlaceLabel.ifBlank { prayerPlace })
                fetchedDays = days
                fetchedSnapshot = snapshot
                eg.rafeeq.app.worship.ui.WorshipCache.saveDays(services.store, days, snapshot) { fresh, snap ->
                    eg.rafeeq.app.widget.PrayerWidgetPush.save(
                        ctx, fresh,
                        place = snap?.gov?.takeIf { it.isNotBlank() } ?: prayerPlace,
                        method = snap?.methodName.orEmpty(),
                        dhikr = eg.rafeeq.app.worship.WorshipData.ADHKAR.map { it.text },
                    )
                }
                services.store.set("rafeeq_prayer_cached_request", requestKey)
                // The month that just landed is what the prayer alarms should be built from. Home is the screen the
                // app opens on, and it saved fresh days without ever rebuilding the alarm window: the launch pass
                // ran before this fetch, from whatever was cached, so a stale cache meant a week with no alarms
                // until the next launch or the six-hourly worker — which an OEM battery manager may never run.
                Thread {
                    try {
                        eg.rafeeq.app.notif.NotifReplan.fromStore(
                            ctx.applicationContext,
                            services.store,
                            System.currentTimeMillis(),
                        )
                        eg.rafeeq.app.notif.NotifReplanStatus.clear(services.store)
                    } catch (e: Exception) {
                        android.util.Log.e("RafeeqReplan", "the alarm window could not be rebuilt after the fetch", e)
                        eg.rafeeq.app.notif.NotifReplanStatus.recordFailure(services.store, e.toString())
                    }
                }.start()
            }
            // Even a successful but partial calendar can lack the next prayer.
            // A completed request must not leave an indefinite first-load message.
            prayerLoadFinished = true
        }
    }
    // Remote control pack (local read): disabled tiles hidden, title overrides
    // and the dashboard's home-card order applied (remote.live, item 21 — this
    // call used to omit live=, so applyLiveCards never saw a dashboard order);
    // bundled defaults change nothing until the dashboard publishes. A user's
    // own saved order still wins over the dashboard's inside groups().
    val remote by eg.rafeeq.app.config.RemoteConfigStore.state.collectAsState()
    val english = services.settings.lang == "en"
    val group = remember(order, health, remote, english) {
        HomeModel.groups(health, live = remote.live, remoteLabels = remote.labels(english), disabledTabs = remote.disabledIds(health), userOrder = order, en = english).first()
    }
    val disabledTabs = remember(remote, health) { remote.disabledIds(health) }
    val hasLive = !remote.live?.cards.isNullOrEmpty()
    val shownCards = remember(group, hasLive, disabledTabs, health) {
        HomeModel.guarded(group.cards, hasLive = hasLive, disabledTabs = disabledTabs, health = health)
    }
    // One line, once (main, 28 Dec 2026): when a home comes up with no sections, this says which of the three inputs
    // emptied it instead of leaving the next run to guess.
    LaunchedEffect(Unit) {
        android.util.Log.i(
            "RafeeqHome",
            "cards=${group.cards.size} tiles=${shownCards.size} disabled=${disabledTabs.size} hasLive=$hasLive layoutReadable=${savedLayout != null}",
        )
    }
    val expenseData = ExpensesLog.expensesWidgetData(KvExpenses(services.store), now)
    val spent = expenseData["expSpentNum"]?.toDoubleOrNull()
    val brief = remember(services.store, now.epochSecond / 60, spent, account, layout, remote, english, health) {
        HomeBrief.local(services.store, now, english, spent, layout, remote.disabledIds(health))
    }
    val rows = remember(services.store, now.epochSecond / 60, account, layout, remote, health) {
        val trips = services.store.get("rfq_trips")
        // Only undated legacy errands use the old paperwork row. Skip stale dated trips.
        val legacy = if (layout.visible("services") && remote.isEnabled("services", health) &&
            trips != null && !trips.contains("\"atMillis\"") && !trips.contains("\"date\"")) {
            TodayData.nextTrip(trips)
        } else null
        val cairo = java.time.ZoneId.of("Africa/Cairo")
        val today = now.atZone(cairo).toLocalDate()
        val expiring = if (layout.visible("vault") && remote.isEnabled("vault", health))
            runCatching { eg.rafeeq.app.vault.VaultExpiryReminders.nearest(services.store, today) }.getOrNull() else null
        // Yesterday's spending is a morning line: after noon the day has its own figure on the expenses card.
        val yesterday = if (now.atZone(cairo).hour < 12 && layout.visible("expenses") && remote.isEnabled("expenses", health)) {
            val store = KvExpenses(services.store)
            if (ExpensesLog.loadExpensesState(store, now) is eg.rafeeq.app.storage.Stored.Broken) null
            else ExpensesLog.dailyTotals(ExpensesLog.loadExpenses(store, now), today.toString(), days = 2).firstOrNull()
                ?.total?.takeIf { it > 0.0 }
                ?.let { eg.rafeeq.app.i18n.ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to ExpensesLog.fmtMoney(it))) }
        } else null
        TodayRows(trip = legacy, expiring = expiring, yesterday = yesterday)
    }
    // A store that will not parse is not «0.00 ج.م». The read seam keeps "nothing recorded" and "cannot read it"
    // apart, and on the second the card states no total at all rather than a false one.
    // Their amount formatting, our broken-log guard: a log that will not parse states no amount rather than
    // «0.00», and a zero today is an empty line rather than a figure (review v4 + main, 27 Dec 2026).
    val expenses = if (ExpensesLog.loadExpensesState(KvExpenses(services.store), now) is eg.rafeeq.app.storage.Stored.Broken) null
    else HomeLayoutRules.todayAmount(ExpensesLog.expensesWidgetData(KvExpenses(services.store), now))?.let { amount ->
        if (amount == 0.0) "" else eg.rafeeq.app.i18n.ExpensesChrome.tr("{amount} ج.م",
            mapOf("amount" to ExpensesLog.fmtMoney(amount)))
    }
    val entitlement = services.entitlements
    var showPro by remember(account, entitlement) { mutableStateOf(entitlement.resolved && entitlement.pro) }
    LaunchedEffect(account, entitlement) {
        if (account != null && !entitlement.resolved) showPro = entitlement.refresh()
    }
    var weather by remember { mutableStateOf<WeatherNow?>(null) }
    var usdRate by remember { mutableStateOf<Double?>(null) }
    var usdStale by remember { mutableStateOf(false) }
    var usdUpdatedAt by remember { mutableStateOf<Long?>(null) }
    var usdLoading by remember { mutableStateOf(true) }
    // Weather follows the prayer place, never a hardcoded Cairo: the old
    // null/null call always landed on Cairo's coordinates and label. The
    // place is resolvePlace() — the exact place the prayer card fetched
    // for, device fix only in explicit auto mode with permission already
    // granted, never a prompt from Home (video2). Re-runs when the prayer
    // place changes, e.g. the fresh fetch lands with a new governorate
    // (report39). Coordinates come as a pair: the place's own lat/lng when
    // it carries them, else the picked city's; no coordinates for the
    // place = no strip at all.
    LaunchedEffect(prayerPlace) {
        val place = resolvePlace()
        val coords = place.latitude?.let { lat -> place.longitude?.let { lng -> lat to lng } }
            ?: eg.rafeeq.app.worship.PrayerCities.coordsOf(place.city)
        val label = if (place.byCoords && place.city == null) prayerPlace
            else eg.rafeeq.app.worship.PrayerPicker.placeLabel(
                services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_KEY).orEmpty(),
                services.store.get(eg.rafeeq.app.worship.PrayerPicker.COUNTRY_CITY_KEY).orEmpty(),
                eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store)),
                fromDevice = false,
            ).ifBlank { prayerPlace }
        weather = if (coords == null) null
        else eg.rafeeq.app.weather.Weather.fetchLocal(coords.first, coords.second, label, System.currentTimeMillis(),
            http = object : eg.rafeeq.app.weather.WeatherHttp { override suspend fun get(url: String) = runCatching { services.http.getJson(url) }.getOrNull() },
            cache = object : eg.rafeeq.app.weather.WeatherCache {
                override fun read() = services.store.get("rafeeq_weather_cache_v2")?.let { runCatching { val o = org.json.JSONObject(it); if (!o.has("temp") || o.optString("label").isBlank() || o.optString("city").isBlank()) null else eg.rafeeq.app.weather.WeatherPayload(o.optInt("temp"), o.optString("label"), o.optString("city"), o.optString("coordTag"), o.optBoolean("isGps"), o.optLong("ts")) }.getOrNull() }
                override fun write(p: eg.rafeeq.app.weather.WeatherPayload) { services.store.set("rafeeq_weather_cache_v2", org.json.JSONObject().put("temp", p.temp).put("label", p.label).put("city", p.city).put("coordTag", p.coordTag).put("isGps", p.isGps).put("ts", p.ts).toString()) }
            },
            resolver = object : eg.rafeeq.app.weather.CityResolver { override suspend fun resolve(lat: Double, lng: Double) = "" }
        )?.let { WeatherNow(it.city, it.temp, it.label, stale = it.stale) }
    }
    // The dollar is its own effect: a slow/failed weather fetch can never
    // hold it back, and a guest asks with no token (idToken() is null
    // signed out, so no Authorization header is sent).
    val abroadActive = remote.isEnabled("abroad", health)
    LaunchedEffect(abroadActive) {
        if (!abroadActive) {
            usdLoading = false
            return@LaunchedEffect
        }
        usdLoading = true
        val fx = eg.rafeeq.app.fx.FxLoader.load(System.currentTimeMillis(),
            cache = eg.rafeeq.app.fx.FxWiring.cache(services.store),
            backend = eg.rafeeq.app.fx.FxWiring.backend(services.http, services.auth)
        )
        usdRate = fx?.usd; usdStale = fx?.stale == true; usdUpdatedAt = fx?.updatedAt
        usdLoading = false
    }
    var searchOpen by remember { mutableStateOf(false) }
    var tourStep by remember { mutableStateOf(-1) }
    HomeScreen(
        prayer = prayerState, prayerPlace = prayerPlace, fastingTitle = fastingTitle, dailyCard = dailyCard,
        cards = shownCards, groupTitle = group.title, userOrder = order, healthFeatures = health, todayRows = rows,
        orderHintSeen = hintSeen, onOrderHintSeen = { hintSeen = true; HomeHintStore.mark(services.store) },
        liveBanner = eg.rafeeq.app.config.LiveControlBridge.banner(remote.live, english),
        disabledTabs = remote.disabledIds(health),
        abroadActive = abroadActive,
        worshipActive = remote.isEnabled("worship", health),
        expensesToday = expenses, weather = weather, usdRate = usdRate, usdStale = usdStale, usdUpdatedAt = usdUpdatedAt, usdLoading = usdLoading, prayerNoTimesFailed = HomeRules.prayerUnavailable(prayerLoadFinished, prayerState.next != null),
        onPrayerRetry = { prayerLoadFinished = false; prayerRetry++ },
        prayerCacheWarning = prayerCacheWarning,
        now = java.util.Date.from(now),
        isNewUser = firstSession && !eg.rafeeq.app.tutorial.TourData.done(services.store),
        isPro = showPro && entitlement.pro,
        hijriText = DateText.hijriApiToWords(hijri),
        unreadInbox = eg.rafeeq.app.inbox.InboxStore.unread(eg.rafeeq.app.inbox.InboxStore.load(services.store), eg.rafeeq.app.inbox.InboxStore.seen(services.store)),
        layout = layout, english = english, brief = brief, layoutReadable = savedLayout != null,
        onSaveLayout = { next ->
            synchronized(eg.rafeeq.app.sync.SyncOwner) {
                if (account == services.auth.user?.uid && layoutVersion == HomeLayoutStore.revision.value &&
                    (savedLayout != null || next == HomeLayout()) &&
                    savedLayout == HomeLayoutStore.read(services.store)) {
                    HomeLayoutStore.save(services.store, next)
                }
            }
        },
        onSaveOrder = { next ->
            synchronized(eg.rafeeq.app.sync.SyncOwner) {
                // A restore or account switch during a gesture invalidates its starting layout.
                if (account == services.auth.user?.uid && revision == HomeOrderStore.revision.value &&
                    layoutVersion == HomeLayoutStore.revision.value &&
                    order == HomeOrderStore.visible(services.store)) {
                    HomeOrderStore.choose(services.store, next?.let { HomeLayoutRules.keepHidden(order, it) })
                }
            }
        },
        updateBanner = { eg.rafeeq.app.profile.UpdateBanner(services) },
        onOpen = onOpen, onTab = onTab, onAsk = { AskPill.request() }, onSearch = { searchOpen = true }, onTour = { tourStep = 0 }, onBell = { onOpen("inbox") }, onSupport = { onOpen("community") },
        onShareCard = { card ->
            if (services.exportIo.available()) shareScope.launch {
                runCatching {
                    val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        eg.rafeeq.app.cards.DailyCardShareImage.render(card, eg.rafeeq.app.cards.DailyCardShareImage.Format.STORY, cardContext)
                    }
                    // No room for the whole text as a picture: share the words rather than fail.
                    if (bytes != null) services.exportIo.share(
                        eg.rafeeq.app.cards.DailyCardShareImage.fileName(card, eg.rafeeq.app.cards.DailyCardShareImage.Format.STORY),
                        "image/png", bytes,
                    ) else services.exportIo.share(
                        eg.rafeeq.app.cards.DailyCardShareImage.fileName(card, eg.rafeeq.app.cards.DailyCardShareImage.Format.STORY).removeSuffix(".png") + ".txt",
                        "text/plain", eg.rafeeq.app.cards.DailyCardShareImage.textFor(card).toByteArray(),
                    )
                }
            }
        },
    )
    // The search box is a screen over the app's own data, opened from the field at the top of the home.
    if (searchOpen) eg.rafeeq.app.search.ui.SearchSheet(
        spending = expenses, prayer = prayerState,
        context = ctx, disabled = remote.disabledIds(health), onOpen = { target -> searchOpen = false; onOpen(target) }, onClose = { searchOpen = false }
    )
    if (tourStep >= 0) eg.rafeeq.app.tutorial.TourDialog(tourStep, { tourStep = it }, { eg.rafeeq.app.tutorial.TourData.markDone(services.store); tourStep = -1 })

}

