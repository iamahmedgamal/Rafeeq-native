package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import eg.rafeeq.app.R
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.Alexandria
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.worship.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The five sub-tabs, in the legacy order (Worship.jsx:1116-1117). */
private val TABS = listOf(
    "prayers" to "المواقيت",
    "quran" to "المصحف",
    "adhkar" to "الأذكار",
    "listen" to "الاستماع",
    "tasbih" to "المسبحة"
)

/** Lane A root: the sub-tab strip and the screen for the selected tab. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WorshipScreen(services: AppServices, nav: Nav, onOpenQibla: (() -> Unit)? = null) {
    var tab by remember { mutableStateOf("prayers") }
    // The reader is a full-screen page over the tab, the way legacy opens it (Worship.jsx:396).
    var readerPage by remember { mutableStateOf<Int?>(null) }
    // The new Mushaf module's graph: one instance for the tab and the reader. Its download
    // adapter backs the MushafScreen download block, and its reader is the overlay below.
    val context = LocalContext.current
    val mushafModule = remember(services, context) { eg.rafeeq.app.mushaf.MushafModule.create(context, services) }
    val p = LocalRafeeq.current
    Box(Modifier.fillMaxSize()) {
    ScreenScaffold("العبادات", nav) {
        // One scrolling row: wrapping left «المسبحة» alone on a second line (video,
        // 2026-12-14). The row scrolls instead, so every tab keeps its full label.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()) // edge-gate: allow worship tabs scroll horizontally so every tab keeps its full name instead of «المسبحة» alone on a second row; the half-visible chip at the edge is the scroll cue
                .semantics { contentDescription = "أقسام العبادات" },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TABS.forEach { (id, label) ->
                RfChip(label, selected = tab == id, onClick = { tab = id })
            }
        }
        // Qibla entry lives inside the screen (under the tab strip), not in a lane
        // wrapper above the scaffold header where it pushed the whole screen down.
        if (onOpenQibla != null) {
            // A real entry card, not an empty-looking outlined button: compass
            // dial, what it does, and a chevron — the sweep shot read as a
            // blank card with a title floating in it.
            RfCard(onClick = onOpenQibla) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Canvas(Modifier.size(44.dp)) {
                        val c = Offset(size.width / 2, size.height / 2)
                        drawCircle(color = p.brand, radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
                        drawLine(p.brand, c, Offset(c.x + size.width * 0.22f, c.y - size.height * 0.30f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(p.goldText, c, Offset(c.x - size.width * 0.16f, c.y + size.height * 0.22f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(color = p.nile, radius = 3.dp.toPx(), center = c)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("اتجاه القبلة", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.ExtraBold, color = onInk())
                        MutedText("افتح البوصلة واعرف اتجاه الكعبة من مكانك.")
                    }
                    Text("‹", fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = onAccent())
                }
            }
        }
        when (tab) {
            "prayers" -> PrayersScreen(services, onOpenPage = { readerPage = it; tab = "quran" })
            "adhkar" -> AdhkarScreen(services)
            "tasbih" -> TasbihScreen(services)
            "quran" -> MushafScreen(services, onOpenPage = { readerPage = it }, cache = mushafModule.downloadCache)
            "listen" -> ListenScreen(services, player = remember { MediaListenPlayer(context) })
            else -> Text("", color = onInk())
        }
    }
    // Full screen over the tab: the reader owns the whole page while it is open.
    // The new Mushaf module's reader (SVG downloads, 16 reciters, long-press play,
    // single play/stop toggle). The old worship/ui reader is no longer mounted.
    val rp = readerPage
    if (rp != null) eg.rafeeq.app.mushaf.MushafReaderHost(
        module = mushafModule,
        startPage = rp,
        onClose = { readerPage = null }
    )
    }
}

/** Where prayer times come from. The live implementation fetches AlAdhan timingsByCity; until it is wired the screens read the cache. */
interface PrayerTimesSource {
    suspend fun month(city: String?, year: Int, month: Int): List<PrayerDay>?
}

object NoPrayerTimesSource : PrayerTimesSource {
    override suspend fun month(city: String?, year: Int, month: Int): List<PrayerDay>? = null
}

// ---------------------------------------------------------------- 1. المواقيت

// Material3's time picker is still marked experimental; the dialog is the native stand-in for legacy's
// <input type="time">, hint and all.
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PrayersScreen(services: AppServices, source: PrayerTimesSource? = null, onOpenPage: ((Int) -> Unit)? = null) {
    val kv = remember { KvWorship(services.store) }
    val store = services.store
    var gpsFix by remember { mutableStateOf<eg.rafeeq.app.core.GeoFix?>(null) }
    var gpsEnableError by remember { mutableStateOf("") }
    // GPS only when the person explicitly chose «حسب موقعي» (mode "auto").
    // A fresh install defaults to Cairo; it must not silently adopt the
    // device fix (an emulator's California) as the prayer place.
    val autoMode = store.get(WorshipCache.CITY_MODE_KEY) == "auto"
    LaunchedEffect(autoMode) { if (autoMode && services.location.permitted) gpsFix = services.location.current() }
    val scope = rememberCoroutineScope()
    var cityKey by remember { mutableStateOf(WorshipCache.cityPreference(kv)) }
    // The country pick rides on the web app's own keys, so a store carried over from the old app resumes on it.
    var countryKey by remember { mutableStateOf(store.get(PrayerPicker.COUNTRY_KEY).orEmpty()) }
    var countryCity by remember { mutableStateOf(store.get(PrayerPicker.COUNTRY_CITY_KEY).orEmpty()) }
    // Which place the times are for, resolved exactly as the web's prayerLocation resolves it: a picked country
    // brings its own method and coordinates, a device fix brings the fix and no method, an Egyptian governorate
    // takes the city-name path. A country pick travels the coordinate path, so it never meets the Cairo-only check.
    val place = PrayerPicker.resolve(countryKey, countryCity, cityKey, gpsFix)
    val times: PrayerTimesSource = source ?: remember(services.http, place) {
        if (place.byCoords) HttpPrayerTimesSource(services.http, true, place.latitude, place.longitude, place.method)
        else HttpPrayerTimesSource(services.http)
    }
    val p = LocalRafeeq.current
    var tick by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(WorshipCache.snapshot(store)) }
    var calendar by remember { mutableStateOf(WorshipCache.calendar(store)) }
    var log by remember { mutableStateOf(WorshipCache.prayerLog(store)) }
    var khatmaDays by remember { mutableStateOf(WorshipCache.khatmaDays(store)) }
    var khatmaPlan by remember { mutableStateOf(WorshipCache.khatmaPlan(store)) }
    var khatmaRemind by remember { mutableStateOf(WorshipCache.khatmaRemind(store)) }
    var remindNote by remember { mutableStateOf("") }
    var pickTime by remember { mutableStateOf(false) }
    // What the times are computed for (Worship.jsx:1262). Manual mode: the chosen city's name. GPS mode:
    // the reverse-geocoded device city, or «حسب موقع الجهاز» when that lookup finds nothing.
    var gov by remember { mutableStateOf("") }
    LaunchedEffect(cityKey, countryKey, countryCity, gpsFix) {
        val fix = gpsFix
        gov = when {
            countryKey.isNotEmpty() && countryKey != "EG" -> PrayerPicker.placeLabel(countryKey, countryCity, cityKey, false)
            cityKey.isNotBlank() -> PrayerCities.label(cityKey)
            fix != null -> eg.rafeeq.app.worship.DeviceCity.resolve(services.http, fix.lat, fix.lng)
            // No explicit GPS choice and no chosen city: the default place is Cairo.
            else -> "القاهرة"
        }
    }

    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val now: Instant = remember(tick) { services.clock() }

    val widgetContext = LocalContext.current
    // The widget is fed from the same writer the cache uses, so it can never show a day the cache does not hold.
    fun pushWidget(days: List<PrayerDay>, snap: PrayerDay?) {
        eg.rafeeq.app.widget.PrayerWidgetPush.save(
            widgetContext, days,
            place = snap?.gov ?: gov,
            method = snap?.methodName.orEmpty(),
            dhikr = WorshipData.ADHKAR.map { it.text },
        )
    }

    suspend fun refresh() {
        refreshing = true
        failed = false
        val today = PrayerToday.today(now, place, snapshot?.timezone)
        val window = PrayerMonthWindow.start(today)
        val days = try {
            times.month(place.city, window.year, window.monthValue)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { null }
        refreshing = false
        if (days.isNullOrEmpty()) {
            if (snapshot == null && calendar.isEmpty()) failed = true
        } else {
            calendar = days
            snapshot = (days.firstOrNull { it.dateKey == today.toString() } ?: days.firstOrNull())?.let { day ->
                day.copy(gov = gov.ifBlank { PrayerCities.label(cityKey.ifBlank { "Cairo" }) })
            }
            WorshipCache.saveDays(kv, days, snapshot) { fresh, snap -> pushWidget(fresh, snap) }
            // Fresh days are the only moment the alarm window can be rebuilt from real times rather than the cache
            // it already held. Off the main thread: the planner reads the store and sets the alarms.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                eg.rafeeq.app.notif.NotifReplan.fromStore(widgetContext, kv, services.clock().toEpochMilli())
            }
        }
    }
    // A launch always fetches, cache or no cache: cached days are the offline fallback, not a reason to skip.
    // Keyed on the place, not Unit: picking another city/country (or a GPS fix
    // arriving) used to leave the old place's times on screen until the tab was
    // re-entered. The effect cancels the previous fetch when the place changes.
    LaunchedEffect(place) { if (PrayerLaunch.fetches(calendar.size)) refresh() }

    val state = WorshipHelpers.getDatedPrayerState(snapshot, calendar, now)
    // Hoisted out of the card below: the travel note after the prayer rows reads it too.
    val displayGov = if (!autoMode && (countryKey.isEmpty() || countryKey == "EG")) gov.ifBlank { "القاهرة" }
        else snapshot?.gov.orEmpty().ifBlank { gov }
    val todayLog = log[state.todayKey] ?: emptyMap()
    val doneCount = PrayerCalendar.PRAYER_KEYS.count { todayLog[it] == true }

    RfCard {
        // 1.1 next prayer + countdown + progress
        val next = state.next
        val progress = state.progress
        if (next != null && progress != null) {
            val urgent = progress.minsLeft <= 15
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    next.label, fontSize = RafeeqType.title, fontWeight = FontWeight.ExtraBold,
                    color = onInk(), modifier = Modifier.weight(1f), maxLines = 1, softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                // Worship.jsx:1239: the countdown itself turns amber inside the last quarter hour, not only the bar.
                Text(
                    WorshipDateFormat.remainingAr(progress.minsLeft), fontSize = RafeeqType.title, fontWeight = FontWeight.ExtraBold,
                    color = if (urgent) p.warning else onAccent(), maxLines = 1, softWrap = false
                )
            }
            Spacer(Modifier.height(8.dp))
            // The shared bar, same as the home prayer card: gold fills with
            // the time already gone (pct), Mint is what is left.
            PrayerProgressBar(
                elapsedFraction = progress.pct.coerceIn(0, 100) / 100f,
                description = "الوقت المتبقي حتى صلاة ${next.label}",
            )
        } else {
            MutedText("المواقيت لسه ما وصلتش.")
        }
        Spacer(Modifier.height(10.dp))

        var controlsOpen by rememberSaveable { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { controlsOpen = !controlsOpen }, verticalAlignment = Alignment.CenterVertically) {
            Text(
                // The chosen place and its method, not a hardcoded Cairo: with
                // another city or country picked this line used to lie.
                listOf(
                    displayGov.ifBlank { "القاهرة" },
                    methodLabel(state.today?.methodId).ifBlank { "الطريقة المصرية" }
                ).joinToString(" · "),
                // Weight, not intrinsic width, and wrap to a second line: the
                // one-line ellipsis clipped «الهيئة المصرية العامة للمساحة»
                // mid-name («للمس..») while «غيّر المكان» kept its space.
                modifier = Modifier.weight(1f),
                fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            // The chevron sits beside the place it expands, with its job named:
            // alone at the far edge it read as a stray glyph (sweep 04-worship).
            Spacer(Modifier.width(6.dp))
            Text(if (controlsOpen) "▴" else "▾", fontSize = RafeeqType.body, color = onAccent())
            Spacer(Modifier.width(4.dp))
            MutedText(if (controlsOpen) "اقفل" else "غيّر المكان")
        }
        if (controlsOpen) {
        // 1.2 place picker, in the web app's own shape (Worship.jsx:1449-1485): a country select that always shows,
        // a city select for a country that ships a city list, a plain note for one that does not, and the governorate
        // select for Egypt alone. Same labels, same aria-labels, same order of options.
        var countryMenu by remember { mutableStateOf(false) }
        var countryCityMenu by remember { mutableStateOf(false) }
        val countryOptions = remember { PrayerPicker.countryOptions() }
        ExposedDropdownMenuBox(expanded = countryMenu, onExpandedChange = { countryMenu = it }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "دولة مواقيت الصلاة" }) {
            OutlinedTextField(
                value = countryOptions.firstOrNull { it.first == countryKey }?.second ?: countryOptions.first().second,
                onValueChange = {}, readOnly = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenu) },
                modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(expanded = countryMenu, onDismissRequest = { countryMenu = false }) {
                countryOptions.forEach { (code, label) ->
                    DropdownMenuItem(text = { Text(label, fontSize = RafeeqType.body) }, onClick = {
                        countryMenu = false
                        countryKey = code
                        countryCity = ""
                        store.set(PrayerPicker.COUNTRY_KEY, code)
                        store.set(PrayerPicker.COUNTRY_CITY_KEY, "")
                        cityKey = ""
                        if (code.isEmpty()) {
                            kv.set(WorshipCache.CITY_MODE_KEY, "auto")
                            kv.set(WorshipCache.CITY_KEY, "Cairo")
                            // Ask for location only now, when the person actually turns GPS mode on.
                            scope.launch { if (services.location.requestPermission()) gpsFix = services.location.current() }
                        } else {
                            gpsFix = null
                            // «country» is the web's own mode for a picked country; Egypt keeps the manual city mode.
                            kv.set(WorshipCache.CITY_MODE_KEY, if (code == "EG") "manual" else "country")
                            if (code == "EG") kv.set(WorshipCache.CITY_KEY, "Cairo")
                        }
                    })
                }
            }
        }
        if (PrayerPicker.showsCities(countryKey)) {
            Spacer(Modifier.height(6.dp))
            val countryCities = remember(countryKey) { PrayerPicker.cityOptions(countryKey) }
            ExposedDropdownMenuBox(expanded = countryCityMenu, onExpandedChange = { countryCityMenu = it }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "مدينة مواقيت الصلاة جوه الدولة" }) {
                OutlinedTextField(
                    value = countryCities.firstOrNull { it.first == countryCity }?.second ?: countryCities.firstOrNull()?.second.orEmpty(),
                    onValueChange = {}, readOnly = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryCityMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(expanded = countryCityMenu, onDismissRequest = { countryCityMenu = false }) {
                    countryCities.forEach { (cityAr, label) ->
                        DropdownMenuItem(text = { Text(label, fontSize = RafeeqType.body) }, onClick = {
                            countryCityMenu = false
                            countryCity = cityAr
                            store.set(PrayerPicker.COUNTRY_CITY_KEY, cityAr)
                        })
                    }
                }
            }
        }
        if (PrayerPicker.showsNoCityListNote(countryKey)) {
            Spacer(Modifier.height(6.dp))
            MutedText("البلد دي معروضة بمدينتها الأكبر، مفيش قايمة مدن ليها.")
        }
        if (PrayerPicker.showsGovernorates(countryKey)) {
            Spacer(Modifier.height(6.dp))
            // The governorate select: legacy is a <select> (Worship.jsx:1253, aria-label «مدينة مواقيت الصلاة») and so
            // is this. Twenty-odd cities as chips pushed the times down the card, and a select cuts no label.
            var cityMenu by remember { mutableStateOf(false) }
            val cityOptions = listOf("" to "حسب موقعي") + PrayerCities.CITIES
            // Item 25: the field showed «حسب موقعي» and the menu's first row said it again, one above the other. The
            // field names the state now («موقعي الحالي»); the row keeps the words of the choice itself.
            val cityFieldText = if (cityKey.isBlank()) (if (autoMode) "موقعي الحالي" else "القاهرة") else cityOptions.firstOrNull { it.first == cityKey }?.second ?: "القاهرة"
            ExposedDropdownMenuBox(expanded = cityMenu, onExpandedChange = { cityMenu = it }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "مدينة مواقيت الصلاة" }) {
                OutlinedTextField(
                    value = cityFieldText,
                    onValueChange = {}, readOnly = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(expanded = cityMenu, onDismissRequest = { cityMenu = false }) {
                    cityOptions.forEach { (key, chipLabel) ->
                        DropdownMenuItem(text = { Text(chipLabel, fontSize = RafeeqType.body) }, onClick = {
                            cityMenu = false
                            cityKey = key
                            if (key.isEmpty()) {
                                kv.set(WorshipCache.CITY_MODE_KEY, "auto")
                                kv.set(WorshipCache.CITY_KEY, "Cairo")
                                // Ask for location only now, when the person actually turns GPS mode on.
                                scope.launch {
                                    if (services.location.requestPermission()) gpsFix = services.location.current()
                                }
                            } else {
                                kv.set(WorshipCache.CITY_MODE_KEY, "manual")
                                kv.set(WorshipCache.CITY_KEY, key)
                                gpsFix = null
                            }
                        })
                    }
                }
            }
        }
        }
        Spacer(Modifier.height(6.dp))
        // 1.3 governorate + timezone
        val tz = state.timezone
        // Built from the parts that exist: in auto mode there is no city name, and joining a blank one left a
        // separator with nothing in front of it ("· توقيت مصر").
        // A cached snapshot from an earlier GPS fix must not rename the
        // default Cairo place (the «كاليفورنيا · توقيت مصر» line).
        val tzLine = listOfNotNull(
            displayGov.takeIf { it.isNotBlank() },
            (if (tz == "Africa/Cairo") "توقيت مصر" else tz).takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        // The header row above already names the place and the Egyptian method, and the
        // method line under the prayer rows states the calculation method in full, so
        // neither is repeated inside the card. The timezone line stays only when it
        // says something the header does not: a place outside Egypt.
        if (tz != "Africa/Cairo" && tzLine.isNotBlank()) MutedText(tzLine)
        // Worship.jsx:1264-1266, native wording only: the browser sentences describe a browser we are not.
        val placeName = displayGov.ifBlank { "القاهرة" }
        val panels = prayerPermissionPanels(
            cityChosen = cityKey.isNotBlank() || !autoMode, hasFix = gpsFix != null,
            location = services.location.state, notifications = services.notifPermission.state
        )
        if (panels.locationRefused || panels.locationNotGranted) {
            if (panels.locationRefused) {
                // R55: the control says what pressing it does. The instruction to the reader belongs in the
                // sentence above it, not on the button.
                RfAmberNote(
                    "صلاحية الموقع مقفولة، فبنعرض مواقيت $placeName ومش متظبطة على مكانك. افتح الإعدادات وفعّل الموقع.",
                    "افتح الإعدادات"
                ) { services.appSettings.openLocationSettings() }
            } else {
                // R55: an ungranted permission is a button a person can press, labelled «اسمح». The underlined
                // line it used to be read as a footnote, and a footnote is not a permission request.
                RfAmberNote(
                    "صلاحية الموقع مش متاحة، فبنعرض مواقيت $placeName.",
                    "اسمح"
                ) {
                    scope.launch {
                        gpsEnableError = ""
                        val fix = if (services.location.requestPermission()) services.location.current() else null
                        if (fix != null) gpsFix = fix else gpsEnableError = "تعذر تحديد موقعك حالياً."
                    }
                }
            }
        }
        // Worship.jsx:1267 - the lookup failed after the tap.
        if (gpsEnableError.isNotEmpty()) {
            Text(gpsEnableError, fontSize = RafeeqType.caption, color = p.failure, modifier = Modifier.padding(bottom = 8.dp))
        }
        if (panels.notificationsRefused) {
            RfAmberNote(
                "الإشعارات مقفولة، فتنبيه الأذان ومواقيت الصلاة مش هيوصلك. افتح الإعدادات وفعّل الإشعارات.",
                "افتح الإعدادات"
            ) { services.appSettings.openNotificationSettings() }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 1.9 / 1.10 refresh line
    // One sentence per state, never both: with nothing on screen the card's own line is the whole message;
    // a failed refresh only gets the compact row when there are times already showing that it failed to replace.
    val hasTimes = !state.today?.timings.isNullOrEmpty()
    if (refreshing && hasTimes) {
        LoadingState("جاري تحديث المواقيت...")
    } else if (failed && hasTimes) {
        ErrorStateCompact("المواقيت ما اتحدثتش.", onRetry = { scope.launch { refresh() } }, retryLabel = "جرّب تاني")
    } else if (PrayerRefreshLine.showsNoTimesLine(failed, hasTimes)) {
        // Nothing on screen to replace, so the person is told why the card is empty instead of being shown an
        // empty card with no explanation.
        ErrorStateCompact(PrayerRefreshLine.NO_TIMES, onRetry = { scope.launch { refresh() } }, retryLabel = PrayerRefreshLine.RETRY)
    }

    // 1.11 hijri + date
    if (snapshot != null) {
        val hijri = WorshipDateFormat.hijriApiToWords(snapshot!!.hijri)
        val readable = WorshipDateFormat.arabicDate(snapshot!!.date)
        val line = listOfNotNull(hijri.takeIf { it.isNotBlank() }, readable).joinToString(" · ")
        if (line.isNotBlank()) MutedText(line)
        Spacer(Modifier.height(8.dp))
    }

    // 1.12 the prayer rows, six of them: sunrise is listed with the prayers but is not one of the five fard
    RfCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(R.drawable.lucide_clock), null, Modifier.size(16.dp), tint = onAccent())
            Text("مواقيت الصلاة", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
        }
        for ((key, label) in PrayerCalendar.TIMES_LIST) {
            val time = state.today?.timings?.get(key)
            val isNext = state.next?.key == key
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isNext) p.mintWash.copy(alpha = if (LocalIsDark.current) 0.18f else 0.55f) else Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // One size and weight for every row, name and time alike
                // (Ahmed: morning and evening rows looked like different
                // fonts — the time was 20sp against the name's 16sp, and the
                // next prayer was ExtraBold against SemiBold/Bold, so the
                // "different" row moved through the day). The next prayer is
                // marked by its background and accent colour only.
                Text(label, Modifier.weight(1f), fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = onInk(), maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val shown = PrayerCalendar.formatPrayerTime(time)
                if (shown != "\u2014") Text(shown, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = if (isNext) onAccent() else onInk(), maxLines = 1, softWrap = false)
            }
        }
        // Breathing room under the last row so it never sits flush against
        // the card edge / tab bar at the resting scroll position.
        Spacer(Modifier.height(10.dp))
    }

    Spacer(Modifier.height(10.dp))

    // 1.13 / 1.14 the two notes legacy keeps collapsed under the card (Worship.jsx:1281 and :1289)
    val placeNameEarly = displayGov.ifBlank { "موقعك" }
    val tzRaw = state.timezone
    val tzText = if (tzRaw == "Africa/Cairo") "توقيت مصر (Africa/Cairo)" else tzRaw
    RfDisclosure("الصلاة في السفر") {
        MutedText(
            "المواقيت دي محسوبة على: $placeNameEarly · $tzText. لو مسافر برة مصر، اختار «حسب موقعي» من القايمة فوق " +
                "واسمح بصلاحية الموقع، والمواقيت هتتظبط على مكانك الحالي حسب طريقة البلد اللي انت فيها."
        )
        // Polish (2026-12-10): the Dar Al-Ifta link lived here — it is listed in
        // «مصادر المعلومات» in «حسابي» now; the guidance text stays.
    }
    // Item 13 (2026-12-09): the method stays on the screen, the source name does not — sources live only
    // in «مصادر المعلومات» in «حسابي».
    MutedText(
        "المواقيت حسب طريقة ${methodLabel(state.today?.methodId).ifBlank { "الطريقة المصرية" }}. " +
            "قارن المواقيت بأذان مسجدك المحلي."
    )

    Spacer(Modifier.height(10.dp))

    // 1.15 fasting reminder
    val fasting = WorshipHelpers.getFastingReminder(snapshot?.hijri ?: "", now, PrayerCalendar.EGYPT)
    if (fasting != null) {
        RfCard {
            Text(fasting.title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
            MutedText(fasting.detail)
        }
        Spacer(Modifier.height(10.dp))
    }

    // 1.16 khatma planner
    SectionTitle("منظم ختمة القرآن")
    RfCard {
        // Worship.jsx:1300 - a <select> of "ختمة N يوماً", not chips.
        var planMenu by remember { mutableStateOf(false) }
        androidx.compose.material3.ExposedDropdownMenuBox(expanded = planMenu, onExpandedChange = { planMenu = it }) {
            OutlinedTextField(
                value = "ختمة $khatmaPlan يوماً",
                onValueChange = {},
                readOnly = true,
                trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded = planMenu) },
                modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(expanded = planMenu, onDismissRequest = { planMenu = false }) {
                Khatma.PLANS.forEach { days ->
                    DropdownMenuItem(text = { Text("ختمة $days يوماً") }, onClick = {
                        planMenu = false; khatmaPlan = days; WorshipCache.saveKhatmaPlan(store, days)
                    })
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        MutedText("الورد اليومي: ${Khatma.pagesPerDay(khatmaPlan)} صفحة يومياً (حوالي ${Khatma.pagesPerSalah(khatmaPlan)} صفحات بعد كل صلاة).")
        val page = WirdResumeReader.readWirdResume(kv, now)?.page ?: 1
        MutedText("تقدمك الحالي: صفحة $page من ${Khatma.TOTAL_PAGES} (${ltr("${Khatma.progressPercent(page)}%")}).")
        Spacer(Modifier.height(6.dp))
        val todayKey = state.todayKey
        val marked = todayKey in khatmaDays
        RfButton(
            if (marked) "✓ خلّصت ورد النهاردة" else "علّم إني خلّصت ورد النهاردة",
            onClick = {
                khatmaDays = if (marked) khatmaDays - todayKey else Khatma.trim(khatmaDays + todayKey)
                WorshipCache.saveKhatmaDays(store, khatmaDays)
            }
        )
        val streak = Khatma.streak(khatmaDays, LocalDate.parse(todayKey))
        if (streak > 0) MutedText("$streak ${if (streak == 1) "يوم" else "أيام"} ورا بعض")
        // Worship.jsx:1316 - an optional daily reminder: the time field, «إلغاء» once one is set, and a note
        // when the notification could not be scheduled.
        Spacer(Modifier.height(6.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MutedText("تذكير يومي اختياري")
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, p.line, RoundedCornerShape(10.dp))
                    .clickable { pickTime = true }.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    if (khatmaRemind.isEmpty()) "اضغط لتحديد الوقت" else khatmaRemind,
                    fontSize = RafeeqType.caption,
                    fontWeight = if (khatmaRemind.isEmpty()) FontWeight.Normal else FontWeight.Bold,
                    color = if (khatmaRemind.isEmpty()) onInk().copy(alpha = 0.6f) else onInk(),
                    modifier = Modifier.semantics {
                        contentDescription = "وقت التذكير اليومي"
                    }
                )
            }
            if (khatmaRemind.isNotEmpty()) {
                Text(
                    "إلغاء",
                    fontSize = RafeeqType.caption,
                    fontWeight = FontWeight.Bold,
                    color = p.brand,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    modifier = Modifier.clickable {
                        khatmaRemind = ""
                        WorshipCache.saveKhatmaRemind(store, "")
                        services.notifier.cancel(KhatmaReminder.NOTIF_ID)
                        remindNote = ""
                    }.padding(vertical = 4.dp)
                )
            }
        }
        if (remindNote.isNotEmpty()) MutedText(remindNote)
        if (pickTime) {
            val start = KhatmaReminder.parse(khatmaRemind) ?: java.time.LocalTime.of(20, 0)
            val picker = androidx.compose.material3.rememberTimePickerState(
                initialHour = start.hour, initialMinute = start.minute, is24Hour = true
            )
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pickTime = false },
                title = { Text("وقت التذكير اليومي", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold) },
                text = { androidx.compose.material3.TimePicker(state = picker) },
                confirmButton = {
                    Text(
                        "تم",
                        fontSize = RafeeqType.body,
                        fontWeight = FontWeight.Bold,
                        color = p.brand,
                        modifier = Modifier.clickable {
                            val time = "%02d:%02d".format(picker.hour, picker.minute)
                            khatmaRemind = time
                            WorshipCache.saveKhatmaRemind(store, time)
                            val ok = services.notifier.scheduleDaily(
                                KhatmaReminder.NOTIF_ID, picker.hour, picker.minute, KhatmaReminder.TITLE, KhatmaReminder.BODY
                            )
                            remindNote = if (ok) "" else KhatmaReminder.UNSCHEDULED_NOTE
                            pickTime = false
                        }.padding(8.dp)
                    )
                },
                dismissButton = {
                    Text("إلغاء", fontSize = RafeeqType.body, modifier = Modifier.clickable { pickTime = false }.padding(8.dp))
                }
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    // 1.16b «كمّل وردك» — moved from Home (brief item 7, 2026-12-10): the resume card lives on the
    // prayer screen now, as its own standalone card. Same state Home read (WirdResumeReader over the
    // same store keys), same rule (shown only when the person has read something), same label; the tap
    // opens the reader directly at the resume page instead of dropping the person on the worship lane.
    val wirdResume = WirdResumeReader.readWirdResume(kv, now)
    if (wirdResume != null) {
        val wirdLabel = WirdResumeReader.wirdResumeLabel(wirdResume) +
            (wirdResume.audio?.takeIf { it.page == wirdResume.page }?.let { " · آخر تلاوة آية ${it.ayah}" } ?: "")
        RfCard {
            Row(
                Modifier.fillMaxWidth().clickable { onOpenPage?.invoke(wirdResume.page) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("كمّل وردك", fontSize = RafeeqType.body, fontWeight = FontWeight.ExtraBold, color = onInk())
                    Text(wirdLabel, fontSize = RafeeqType.caption, color = onInk().copy(alpha = 0.6f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Icon(painterResource(R.drawable.lucide_chevron_left), null, tint = onAccent(), modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    // 1.17 prayer log
    SectionTitle("متابعة صلوات اليوم")
    RfCard {
        // Worship.jsx:1329 - all five are on screen at once, as icon-over-label buttons in one row; a
        // scrolling row pushed العشاء off the edge, where nobody would look for it.
        Text("${ltr("$doneCount / 5")} فروض", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((key, label) in PrayerCalendar.PRAYER_LIST) {
                val on = todayLog[key] == true
                val line = if (on) p.brand else p.line
                val fill = if (on) p.brand else (if (LocalIsDark.current) p.night else p.paper)
                val tint = if (on) p.paper else onInk()
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(fill)
                        .clickable {
                            val day = (log[state.todayKey] ?: emptyMap()).toMutableMap()
                            day[key] = !on
                            log = log + (state.todayKey to day)
                            WorshipCache.savePrayerLog(store, log)
                        }
                        .padding(vertical = 8.dp, horizontal = 1.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painterResource(if (on) R.drawable.lucide_check_circle_2 else R.drawable.lucide_circle),
                        contentDescription = null, modifier = Modifier.size(16.dp), tint = if (on) p.paper else line
                    )
                    // Two lines, not one: five cells share the row, and a 12sp «المغرب» in a fifth of 320dp
                    // would otherwise lose a letter it used to fit at 11sp.
                    Text(label, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = tint, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        // Worship.jsx:1343 - the month grid lives inside this card, collapsed, and carries no header of
        // its own: the summary line is the whole label.
        RfDisclosure("سجل الشهر الحالي") { MonthGrid(log, state.todayKey) }
    }
}

@Composable
private fun MonthGrid(log: Map<String, Map<String, Boolean>>, todayKey: String) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val today = runCatching { LocalDate.parse(todayKey) }.getOrNull() ?: return
    val month = WorshipHelpers.getMonthPrayerCalendar(log, today.year, today.monthValue - 1)
    Column(Modifier.fillMaxWidth()) {
        val pad = List(month.startWeekday) { null } + month.cells
        for (week in pad.chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (cell in week) {
                    if (cell == null) { Box(Modifier.weight(1f).height(34.dp)); continue }
                    val color = when {
                        cell.done >= 5 -> p.brand
                        cell.done > 0 -> p.mint
                        else -> if (dark) p.night2 else p.paper
                    }
                    val textColor = when {
                        cell.done >= 5 -> p.paper
                        cell.done > 0 -> onInk()
                        else -> onInk()
                    }
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(8.dp)).background(color),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${cell.day}", fontSize = RafeeqType.caption, color = textColor, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

// ---------------------------------------------------------------- 3. الأذكار

/** The adhkar tab is a plain column: ScreenScaffold owns the one scroll. A second
 *  verticalScroll here nested inside it and fought the outer scroll for every gesture. */
@Composable
fun AdhkarScreen(services: AppServices, initialAllCategories: Boolean = false) {
    AdhkarBody(services, initialAllCategories)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AdhkarBody(services: AppServices, initialAllCategories: Boolean = false) {
    val kv = remember { KvWorship(services.store) }
    val store = services.store
    val p = LocalRafeeq.current
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(WorshipData.ADHKAR_CATS.first()) }
    // The category-open state is reachable only by tapping «المزيد», so a render needs a seam to start there.
    var allCats by remember { mutableStateOf(initialAllCategories) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); tick++ } }
    val todayKey = remember(tick) { PrayerCalendar.localDateKey(services.clock(), PrayerCalendar.EGYPT) }
    // Keyed on the day: left open across midnight, yesterday's counts used to
    // carry into today and then be saved under today's key.
    var counts by remember(todayKey) { mutableStateOf(WorshipCache.dhikrCounts(store, todayKey)) }

    // Worship.jsx:811 - a search runs across every category (text, reference and category name); only with
    // no search does the chosen category decide what is listed.
    val filtered = remember(query, cat) {
        val q = normalizeArabicSearch(query)
        WorshipData.ADHKAR.filter { d ->
            if (q.isNotEmpty()) {
                // The texts are vocalised («اللَّهُمَّ») and people type plain
                // («اللهم»): a raw contains found nothing for most searches.
                normalizeArabicSearch(d.text).contains(q) ||
                    normalizeArabicSearch(d.ref).contains(q) ||
                    normalizeArabicSearch(d.cat).contains(q)
            } else {
                d.cat == cat
            }
        }
    }
    val total = WorshipData.ADHKAR.count { it.cat == cat }
    val completed = query.isBlank() && filtered.isNotEmpty() && filtered.all { (counts[it.id] ?: 0) >= it.count }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("ابحث في الأذكار أو الاستخارة أو السفر...", fontSize = RafeeqType.body) }
    )
    Spacer(Modifier.height(8.dp))
    // Legacy wraps all nine categories (Worship.jsx:1368), but at 320dp that puts the first dhikr at the
    // halfway point of the screen on a tab people open to read. Compact row instead: the first three plus
    // whichever category is selected - never hiding what you are looking at - and «المزيد» for the rest.
    if (allCats) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in WorshipData.ADHKAR_CATS) {
                RfChip(c, selected = query.isBlank() && cat == c, onClick = { cat = c; query = "" })
            }
            RfChip("أقل", selected = false, onClick = { allCats = false })
        }
    } else {
        // The overflow control is never alone on a line: chips are measured at the real width and only as
        // many categories are shown as fit beside it, so a long name cannot push it onto its own line.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val gap = 6.dp
            val gapPx = with(LocalDensity.current) { gap.toPx() }
            val chipChromePx = with(LocalDensity.current) { 26.dp.toPx() } // 12dp padding each side + border
            fun widthOf(label: String): Float = measurer.measure(
                androidx.compose.ui.text.AnnotatedString(label),
                style = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
            ).size.width + chipChromePx
            val avail = constraints.maxWidth.toFloat()
            val ordered = listOf(cat) + WorshipData.ADHKAR_CATS.filter { it != cat }
            val shown = ArrayList<String>()
            var used = widthOf("المزيد")
            for (c in ordered) {
                val w = widthOf(c) + if (shown.isEmpty()) 0f else gapPx
                if (shown.isEmpty() || used + w <= avail) { shown += c; used += w } else break
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (c in shown) RfChip(c, selected = query.isBlank() && cat == c, onClick = { cat = c; query = "" })
                RfChip("المزيد", selected = false, onClick = { allCats = true })
            }
        }
    }
    Spacer(Modifier.height(8.dp))

    if (completed) {
        RfCard {
            Text("تقبّل الله! أتممت جميع «$cat» اليوم", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onAccent())
            MutedText("جعلها الله في ميزان حسناتك وحفظك بحفظه.")
        }
        Spacer(Modifier.height(8.dp))
    }

    if (filtered.isEmpty()) {
        EmptyState("مفيش أذكار مطابقة", "جرّب كلمة تانية أو صنف تاني")
        return
    }

    for (d in filtered) {
        val done = (counts[d.id] ?: 0).coerceAtMost(d.count)
        val remaining = (d.count - done).coerceAtLeast(0)
        RfCard {
            // Item 13 (2026-12-10): the hadith reference lives only in «مصادر المعلومات» — no source beside the row.
            Text(d.cat, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onAccent())
            Spacer(Modifier.height(6.dp))
            Text(d.text, fontSize = RafeeqType.title, color = onInk())
            Spacer(Modifier.height(10.dp))
            // Worship.jsx:1397 - the counter on one side and the reset at the far end, nothing between them:
            // a second counter next to the first read as a score that never moves.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RfButton(
                    if (remaining == 0) "تم" else "متبقي $remaining",
                    enabled = remaining > 0,
                    onClick = {
                        counts = counts + (d.id to (done + 1))
                        WorshipCache.saveDhikrCounts(store, todayKey, counts)
                    }
                )
                // Worship.jsx:1398-1410 - «بطاقة الذكر (صورة)»: a PNG of this dhikr handed to the share sheet.
                // Shown only when the export seam can actually share, so the control never appears and does
                // nothing; the label is legacy's, unchanged.
                if (services.exportIo.available()) {
                    val scope = rememberCoroutineScope()
                    TextButton(onClick = {
                        scope.launch {
                            val bytes = DhikrCardImage.render(
                                DhikrCardImage.Spec(d.cat, d.text, d.ref, d.count)
                            )
                            services.exportIo.share(DhikrCardImage.fileName(d.id), "image/png", bytes)
                        }
                    }) {
                        Text("بطاقة الذكر (صورة)", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onAccent())
                    }
                }
                }
                // A mis-tap on a religious counter has to be correctable, so the reset is always there and
                // does its work without a confirmation dialog.
                Icon(
                    painterResource(R.drawable.lucide_rotate_ccw), contentDescription = "إعادة",
                    modifier = Modifier.size(18.dp).clickable {
                        counts = counts + (d.id to 0)
                        WorshipCache.saveDhikrCounts(store, todayKey, counts)
                    },
                    tint = if (done > 0) onInk() else p.line
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    MutedText("$total ذكر في «$cat»")
}

// ---------------------------------------------------------------- 5. المسبحة

@Composable
fun TasbihScreen(services: AppServices) {
    val kv = remember { KvWorship(services.store) }
    val store = services.store
    val p = LocalRafeeq.current
    val haptic = LocalHapticFeedback.current
    var target by remember {
        mutableStateOf(kv.get(WorshipCache.TASBEEH_TARGET_KEY)?.toIntOrNull()?.takeIf { it in listOf(33, 100, 1000) } ?: 33)
    }
    var count by remember { mutableStateOf((kv.get(WorshipCache.TASBEEH_COUNT_KEY)?.toIntOrNull() ?: 0).coerceAtLeast(0)) }

    RfCard {
        // Worship.jsx:1419 - the label, the target and the reset all live in the card's header row; the big
        // control below is a circle, not a full-width pill, so it reads as something you press repeatedly.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("المسبحة الإلكترونية", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onInk().copy(alpha = 0.6f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Legacy's control is a <select> (Worship.jsx:1421); three chips did not fit the header at
                // 320dp and pushed the reset off the card.
                Icon(
                    painterResource(R.drawable.lucide_rotate_ccw), contentDescription = "تصفير",
                    modifier = Modifier.size(18.dp).clickable {
                        count = 0
                        kv.set(WorshipCache.TASBEEH_COUNT_KEY, "0")
                    },
                    tint = onInk()
                )
            }
        }
        // The targets live in the card, always visible, and the target appears exactly once on the screen: in the
        // chip that is the control. A floating menu could not be photographed by the render harness, so a state
        // that only existed in a popup could never be reviewed; a header that also printed the number said the
        // same thing twice.
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in listOf(33, 100, 1000)) {
                RfChip("هدف ${ArabicNumerals.of(t)}", selected = target == t, onClick = {
                    target = t
                    kv.set(WorshipCache.TASBEEH_TARGET_KEY, t.toString())
                })
            }
        }
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(176.dp).clip(RoundedCornerShape(50))
                    .background(p.brand)
                    .border(4.dp, p.mint, RoundedCornerShape(50))
                    .clickable {
                        count += 1
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        kv.set(WorshipCache.TASBEEH_COUNT_KEY, count.toString())
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Bold, not ExtraBold: the app ships 400/500/600/700 only, so 800 was synthesised and the Arabic-Indic
                    // zero came out as a box in the render. 700 is a real face and has the glyph.
                    // A bare Arabic-Indic digit is a neutral run, so a shaper can resolve it to the Latin face and
                    // draw a notdef box. Naming the Arabic family and the Arabic locale keeps the run on the face
                    // that actually carries U+0660.
                    Text(
                        ArabicNumerals.of(count),
                        fontSize = RafeeqType.display,
                        fontWeight = FontWeight.Bold,
                        color = p.paper,
                        fontFamily = Alexandria,
                        style = androidx.compose.ui.text.TextStyle(localeList = androidx.compose.ui.text.intl.LocaleList("ar"))
                    )
                    Text("اضغط للتسبيح", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.mint)
                }
            }
            // The target line that used to sit here said what the header already says, so it is gone: the
            // header carries the target, and the chips below the header are where it changes.
        }
    }
}

// ---------------------------------------------------------------- helpers

/** Text colour that reads on both themes: the palette's ink on paper, its paper on night. */
@androidx.compose.runtime.Composable
private fun onInk(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.paper else p.ink
}

/** Accent that keeps contrast in the dark theme. */
@androidx.compose.runtime.Composable
private fun onAccent(): androidx.compose.ui.graphics.Color {
    val p = LocalRafeeq.current
    return if (LocalIsDark.current) p.brandLight else p.brand
}



/**
 * Search normalisation for the adhkar list: strip tashkeel and tatweel, unify
 * alef/ya/ta-marbuta forms, so plain typing matches the vocalised texts.
 */
internal fun normalizeArabicSearch(text: String): String {
    val out = StringBuilder(text.length)
    for (ch in text) {
        when {
            ch in '\u064B'..'\u0652' || ch == '\u0670' || ch == '\u0640' -> Unit
            ch == 'إ' || ch == 'أ' || ch == 'آ' || ch == 'ٱ' -> out.append('ا')
            ch == 'ى' -> out.append('ي')
            ch == 'ة' -> out.append('ه')
            ch == 'ؤ' -> out.append('و')
            ch == 'ئ' -> out.append('ي')
            else -> out.append(ch.lowercaseChar())
        }
    }
    return out.toString().trim()
}
