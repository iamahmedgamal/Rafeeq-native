package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.dawn.DawnAlarmCard

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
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
import eg.rafeeq.app.ui.fusion.FusionLineRow
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.rafeeqCard
import eg.rafeeq.app.share.ShareCards
import eg.rafeeq.app.share.ShareResultButton
import eg.rafeeq.app.worship.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** The five sub-tabs, in the legacy order (Worship.jsx:1116-1117). */
private val TABS get() = listOf(
    "prayers" to WorshipChrome.tr("المواقيت"),
    "quran" to WorshipChrome.tr("المصحف"),
    "adhkar" to WorshipChrome.tr("الأذكار"),
    "listen" to WorshipChrome.tr("الاستماع"),
    "tasbih" to WorshipChrome.tr("المسبحة")
)

/** Lane A root: the sub-tab strip and the screen for the selected tab. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WorshipScreen(services: AppServices, nav: Nav, onOpenQibla: (() -> Unit)? = null, startRoute: String? = null) {
    var tab by rememberSaveable(startRoute) {
        mutableStateOf(when (startRoute) {
            "quran", "resume" -> "quran"
            "adhkar" -> "adhkar"
            "listen" -> "listen"
            else -> "prayers"
        })
    }
    // The reader is a full-screen page over the tab, the way legacy opens it (Worship.jsx:396).
    // Keep an open reader across activity recreation (e.g. a settings
    // round-trip); network changes never intentionally clear this state.
    var readerPage by rememberSaveable(startRoute) {
        mutableStateOf<Int?>(if (startRoute == "resume") {
            WirdResumeReader.wirdResumePage(KvWorship(services.store), services.clock()).takeIf { it in 1..604 }
        } else null)
    }
    // Bookmarks are written by the reader (a full-screen overlay over this tab) and read by the
    // mushaf home under it. The home's read is a plain value in composition, so without a key it
    // kept the list it had before the reader opened and a fresh mark never showed (2026-12-15).
    var bookmarksVersion by remember { mutableStateOf(0) }
    // The new Mushaf module's graph: one instance for the tab and the reader. Its download
    // adapter backs the MushafScreen download block, and its reader is the overlay below.
    val context = LocalContext.current
    val mushafModule = remember(services, context) { eg.rafeeq.app.mushaf.MushafModule.create(context, services) }
    Box(Modifier.fillMaxSize()) {
    ScreenScaffold(WorshipChrome.tr("صلاتك"), nav) {
        WorshipNavigation(tab, onSelect = { tab = it })
        when (tab) {
            // Fusion (Ahmed, 2026-12-18 design reset): prayer times run the
            // full width, 16dp from both edges — ScreenScaffold already
            // insets lg (16dp) start and end. The old 64dp FAB lane on the
            // physical right squeezed the whole tab left of centre; it is
            // gone. The FAB itself is unchanged (44dp visual in a 48dp
            // target, bottom-right) and the scaffold's bottom clearance
            // still lets the last row scroll clear of it.
            // Ahmed confirmed the removal on 2026-12-18 14:42 after
            // seeing the before/after: «مش عايز زحزحة والعرض يكون
            // كامل» — no whole-screen FAB lane anywhere, full width
            // with 16dp on both sides, bottom clearance only. Do not
            // restore a side lane here.
            "prayers" -> Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(FusionTokens.gap),
            ) {
                PrayersScreen(services, onOpenQibla = onOpenQibla, onOpenPage = { readerPage = it; tab = "quran" })
            }
            "adhkar" -> AdhkarScreen(services)
            "tasbih" -> TasbihScreen(services)
            "quran" -> MushafScreen(services, onOpenPage = {
                readerPage = it
            }, cache = mushafModule.downloadCache, bookmarksVersion = bookmarksVersion, audio = mushafModule.audio())
            "listen" -> ListenScreen(services, player = remember { ListenPlayback.obtain(context) })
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
        onClose = { readerPage = null; bookmarksVersion += 1 }
    )
    }
}

/** Worship's five destinations: one compact, branded navigation surface, not Material filter pills. */
@Composable
private fun WorshipNavigation(selectedTab: String, onSelect: (String) -> Unit) {
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(RafeeqRadius.control)
    val dark = LocalIsDark.current
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(shape).background(rafeeqCard())
            .border(1.dp, if (dark) p.nightLine else p.line, shape)
            .selectableGroup()
            .padding(4.dp)
    ) {
        val scale = LocalDensity.current.fontScale
        // Five tiles only when each is wide enough for the longest label («المواقيت»). At 320dp the
        // row has ~280dp, so five tiles are ~56dp and every label broke mid-word («المواقي/ت»,
        // «الاستما/ع» — Ahmed's 320dp frame, 27 Dec). Under 66dp a tile, the row goes 3 + 2 instead.
        val columns = when {
            maxWidth / 5 >= 66.dp && scale < 1.3f -> 5
            scale >= 1.5f -> 2
            else -> 3
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TABS.chunked(columns).forEach { tabs ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    tabs.forEach { (id, label) ->
                        val active = id == selectedTab
                        val ink = if (active) p.brandText else onInk()
                        val tile = RoundedCornerShape(RafeeqRadius.small)
                        Column(
                            Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                                .clip(tile).background(if (active) p.brand.copy(alpha = if (dark) 0.25f else 0.10f) else Color.Transparent)
                                .selectable(selected = active, role = Role.Tab, onClick = { onSelect(id) })
                                .padding(horizontal = 3.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (id == "tasbih") {
                                Canvas(Modifier.size(20.dp)) {
                                    val radius = size.minDimension * 0.34f
                                    for (i in 0 until 8) {
                                        val angle = i * kotlin.math.PI / 4.0
                                        drawCircle(ink, size.minDimension * 0.075f,
                                            center + Offset((kotlin.math.cos(angle) * radius).toFloat(), (kotlin.math.sin(angle) * radius).toFloat()))
                                    }
                                }
                            } else {
                                val icon = when (id) {
                                    "prayers" -> R.drawable.rf_clock
                                    "quran" -> R.drawable.rf_prayer_book_open
                                    "adhkar" -> R.drawable.rf_prayer_book_text
                                    else -> R.drawable.rf_prayer_radio
                                }
                                Icon(painterResource(icon), null, Modifier.size(20.dp), tint = ink)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(label, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp),
                                color = ink, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center, maxLines = 1)
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.width(18.dp).height(2.dp).clip(RoundedCornerShape(50))
                                .background(if (active) p.brandText else Color.Transparent))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Qibla entry, inside the prayers tab after the next-prayer card. It used to
 * sit between the tab strip and every tab's content, so Mushaf, adhkar,
 * listening and tasbih all opened under a compass card that was not theirs.
 */
@Composable
private fun QiblaEntryCard(onOpenQibla: () -> Unit) {
    val p = LocalRafeeq.current
    // Fusion line row (>=65dp, 16dp sides) on the panel surface: radius
    // the card colour and hairline RfCard draws.
    FusionLineRow(
        title = WorshipChrome.tr("اتجاه القبلة"),
        subtitle = WorshipChrome.tr("افتح البوصلة واعرف اتجاه الكعبة من مكانك."),
        modifier = Modifier
            .clip(RoundedCornerShape(FusionTokens.panelRadius))
            .background(rafeeqCard())
            .border(
                1.dp,
                if (LocalIsDark.current) p.nightLine else p.line,
                RoundedCornerShape(FusionTokens.panelRadius),
            ),
        onClick = onOpenQibla,
        leading = {
            Canvas(Modifier.size(44.dp)) {
                val c = Offset(size.width / 2, size.height / 2)
                drawCircle(color = p.brandText, radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
                drawLine(p.brand, c, Offset(c.x + size.width * 0.22f, c.y - size.height * 0.30f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                drawLine(p.goldText, c, Offset(c.x - size.width * 0.16f, c.y + size.height * 0.22f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(color = p.nile, radius = 3.dp.toPx(), center = c)
            }
        },
        trailing = {
            // AutoMirrored forward chevron: left in Arabic, right in English.
            Icon(painterResource(if (LocalLayoutDirection.current == LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right), null, tint = onAccent(), modifier = Modifier.size(20.dp))
        },
    )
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
fun PrayersScreen(services: AppServices, source: PrayerTimesSource? = null, onOpenQibla: (() -> Unit)? = null, onOpenPage: ((Int) -> Unit)? = null) {
    val kv = remember { KvWorship(services.store) }
    val store = services.store
    var gpsFix by remember { mutableStateOf<eg.rafeeq.app.core.GeoFix?>(null) }
    var gpsEnableError by remember { mutableStateOf("") }
    // GPS only when the person explicitly chose «حسب موقعي» (mode "auto").
    // A fresh install defaults to Cairo; it must not silently adopt the
    // device fix (an emulator's California) as the prayer place.
    // State, not a one-time read: picking «حسب موقعي» or a governorate below must flip the
    // permission panel and the place line in this same visit, not only after re-entering.
    var autoMode by remember { mutableStateOf(store.get(WorshipCache.CITY_MODE_KEY) == "auto") }
    LaunchedEffect(autoMode) { if (autoMode && services.location.permitted) gpsFix = services.location.current() }
    val scope = rememberCoroutineScope()
    var cityKey by remember { mutableStateOf(WorshipCache.cityPreference(kv)) }
    // The country pick rides on the web app's own keys, so a store carried over from the old app resumes on it.
    var countryKey by remember { mutableStateOf(store.get(PrayerPicker.COUNTRY_KEY).orEmpty()) }
    // Asr by shadow length: Shafi'i (the majority, Egypt's table) unless the person picks Hanafi.
    var asrSchool by remember { mutableStateOf(AsrSchool.read(store)) }
    // How the night is divided where the sun never reaches the Fajr/Isha angle (HighLatitude.kt).
    var hlRule by remember { mutableStateOf(HighLatitudeRule.read(store)) }
    var countryCity by remember { mutableStateOf(store.get(PrayerPicker.COUNTRY_CITY_KEY).orEmpty()) }
    // Which place the times are for, resolved exactly as the web's prayerLocation resolves it: a picked country
    // brings its own method and coordinates, a device fix brings the fix and no method, an Egyptian governorate
    // takes the city-name path. A country pick travels the coordinate path, so it never meets the Cairo-only check.
    val place = PrayerPicker.resolve(countryKey, countryCity, cityKey, gpsFix)
    val times: PrayerTimesSource = source ?: remember(services.http, place, asrSchool, hlRule) {
        if (place.byCoords) HttpPrayerTimesSource(services.http, true, place.latitude, place.longitude, place.method, asrSchool, hlRule)
        else HttpPrayerTimesSource(services.http, asrSchool = asrSchool, hlRule = hlRule)
    }
    val p = LocalRafeeq.current
    var tick by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var refreshRequest by remember { mutableStateOf(0) }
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
            else -> WorshipChrome.tr("القاهرة")
        }
    }

    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val now: Instant = remember(tick) { services.clock() }

    val widgetContext = LocalContext.current
    // The widget is fed from the same writer the cache uses, so it can never show a day the cache does not hold.
    fun pushWidget(days: List<PrayerDay>, snap: PrayerDay?) {
        eg.rafeeq.app.widget.PrayerWidgetPush.save(
            widgetContext, days,
            // gov is filled by an effect and can still be blank when the first fetch lands;
            // the card's own place label (Cairo by default) is the fallback, never "".
            place = snap?.gov?.takeIf { it.isNotBlank() } ?: gov.ifBlank {
                PrayerPicker.placeLabel(countryKey, countryCity, cityKey, fromDevice = gpsFix != null)
            },
            method = snap?.methodName.orEmpty(),
            dhikr = WorshipData.ADHKAR.map { it.text },
        )
    }

    // Take the request label synchronously from the actual request, never from the previous city's async effect.
    val selectedPlace = when {
        countryKey.isNotBlank() && countryKey != "EG" -> PrayerPicker.placeLabel(countryKey, countryCity, cityKey, false)
        place.byCoords -> WorshipChrome.tr("حسب موقع الجهاز")
        else -> PrayerCities.label(place.city ?: "Cairo")
    }
    val locationKey = listOf(place.city, place.latitude, place.longitude, place.method, asrSchool, hlRule).joinToString("|")
    val cacheLocationKey = "rafeeq_prayer_cached_request"
    var cachedLocation by remember { mutableStateOf(kv.get(cacheLocationKey)) }
    val cachedMatches = cachedLocation == locationKey

    suspend fun refresh() {
        refreshing = true
        failed = false
        val today = PrayerToday.today(now, place, snapshot?.timezone?.takeIf { cachedMatches })
        val window = PrayerMonthWindow.start(today)
        val days = try {
            times.month(place.city, window.year, window.monthValue)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { null }
        refreshing = false
        val currentDay = days?.let { PrayerCalendarCoverage.currentDay(it, now) }
        if (days.isNullOrEmpty() || currentDay == null) {
            failed = true
        } else {
            calendar = days
            snapshot = currentDay.copy(gov = selectedPlace)
            WorshipCache.saveDays(kv, days, snapshot) { fresh, snap -> pushWidget(fresh, snap) }
            kv.set(cacheLocationKey, locationKey)
            cachedLocation = locationKey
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
    LaunchedEffect(place, asrSchool, hlRule, refreshRequest) { if (PrayerLaunch.fetches(calendar.size)) refresh() }

    val state = WorshipHelpers.getDatedPrayerState(snapshot, calendar, now)
    // Hoisted out of the card below: the travel note after the prayer rows reads it too.
    val displayGov = snapshot?.gov.orEmpty().ifBlank { selectedPlace }
    val showCachedLocationWarning = (snapshot != null || calendar.isNotEmpty()) && !cachedMatches
    val todayLog = log[state.todayKey] ?: emptyMap()
    val doneCount = PrayerCalendar.PRAYER_KEYS.count { todayLog[it] == true }

    // «الأفق» (30 Dec): the next prayer is the screen's hero, a dial on the mosque photograph, above the card that
    // holds the place, the method and the date.
    state.next?.let { next -> state.progress?.let { progress ->
        PrayerDialHero(
            label = next.label,
            time = PrayerCalendar.formatPrayerTime(next.time, key = next.key),
            target = next.at.toEpochMilli(),
            elapsed = progress.pct.coerceIn(0, 100) / 100f,
            prayed = doneCount,
            hijri = snapshot?.let { WorshipDateFormat.hijriApiToWords(it.hijri) },
            onElapsed = { tick++ },
        ) { services.clock().toEpochMilli() }
    } }
    RfCard {
        // No second copy of the failure here: the single ErrorStateCompact
        // below (message + «جرّب تاني») is the one place that says it.

        var controlsOpen by rememberSaveable { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                // «القاهرة · هيئة المساحة» must read complete: at 320dp the row's one line
                // ellipsised it to «هيئة المساح…» (Ahmed's 320dp frame, 27 Dec). It wraps after
                // the «·» onto a second line instead, and the full method stays in the note
                // under the prayer rows.
                listOf(
                    displayGov.ifBlank { WorshipChrome.tr("القاهرة") },
                    methodLabel(state.today?.methodId).ifBlank { WorshipChrome.tr("الهيئة المصرية العامة للمساحة") }
                        .replace(WorshipChrome.tr("الهيئة المصرية العامة للمساحة"), WorshipChrome.tr("هيئة المساحة"))
                ).joinToString(" · "),
                modifier = Modifier.weight(1f),
                fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
                maxLines = 2, softWrap = true, overflow = androidx.compose.ui.text.style.TextOverflow.Clip
            )
            Spacer(Modifier.width(8.dp))
            // «غيّر المكان» is the kit's small secondary action with the place mark on it (Muse, 22 Dec):
            // 48dp, radius 13, icon 16, label 13/600. It sat on the date's line as bare text with a ▾ glyph;
            // the mark makes it a control at a glance and the row keeps one shape.
            // «تغيير» and not «غيّر المكان» (Gemini's 48-shot review, item 6): the four-word label took about
            // 125dp out of a row that also has to hold the place line, so at 320 the place clipped to «هيئة الـ…».
            // The pin icon already says what is being changed, and the whole label stays in the action's own
            // accessibility name below.
            eg.rafeeq.app.ui.kit.RfAction(
                text = if (controlsOpen) WorshipChrome.tr("اقفل") else WorshipChrome.tr("تغيير"),
                onClick = { controlsOpen = !controlsOpen },
                family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                small = true,
                iconRes = R.drawable.rf_transport_map_pin,
            )
        }
        if (showCachedLocationWarning) {
            MutedText(WorshipChrome.tr("المواقيت دي محفوظة من آخر تحديث ومش مؤكدة للمكان والإعدادات المختارة: {place}", mapOf("place" to selectedPlace)))
        }
        // Hijri + date inside the header card (brief 464 item 16): it floated as a bare
        // muted line between the Qibla card and the rows card. One line, in the
        // card it belongs to; the rows header keeps its own day label.
        snapshot?.let { snap ->
            val hijri = WorshipDateFormat.hijriApiToWords(snap.hijri)
            val readable = WorshipDateFormat.arabicDate(snap.date)
            val line = listOfNotNull(hijri.takeIf { it.isNotBlank() }, readable).joinToString(" · ")
            if (line.isNotBlank()) MutedText(line)
        }
        // The last alarm rebuild failed (main, 24 Dec): the phone may have no alarms this week, and until now
        // nothing on any screen said so. One muted line, where the person is already looking at prayer times.
        if (eg.rafeeq.app.notif.NotifReplanStatus.failedReason(store) != null) {
            MutedText(WorshipChrome.tr("آخر محاولة لبناء منبهات الصلاة فشلت — التطبيق هيجرّب تاني لما تفتحه. لو المنبهات مش شغالة، اتأكد من إذن المنبهات الدقيقة."))
        }
        if (controlsOpen) {
        // 1.2 place picker, in the web app's own shape (Worship.jsx:1449-1485): a country select that always shows,
        // a city select for a country that ships a city list, a plain note for one that does not, and the governorate
        // select for Egypt alone. Same labels, same aria-labels, same order of options.
        var countryMenu by remember { mutableStateOf(false) }
        var countryCityMenu by remember { mutableStateOf(false) }
        val countryOptions = remember { PrayerPicker.countryOptions() }
        ExposedDropdownMenuBox(expanded = countryMenu, onExpandedChange = { countryMenu = it }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = WorshipChrome.tr("دولة مواقيت الصلاة") }) {
            OutlinedTextField(
                value = countryOptions.firstOrNull { it.first == countryKey }?.second ?: countryOptions.first().second,
                onValueChange = {}, readOnly = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenu) },
                modifier = Modifier.fillMaxWidth().menuAnchor(),
                colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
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
                            autoMode = true
                            kv.set(WorshipCache.CITY_MODE_KEY, "auto")
                            kv.set(WorshipCache.CITY_KEY, "Cairo")
                            // Ask for location only now, when the person actually turns GPS mode on.
                            scope.launch { if (services.location.requestPermission()) gpsFix = services.location.current() }
                        } else {
                            gpsFix = null
                            // «country» is the web's own mode for a picked country; Egypt keeps the manual city mode.
                            autoMode = false
                            kv.set(WorshipCache.CITY_MODE_KEY, if (code == "EG") "manual" else "country")
                            if (code == "EG") kv.set(WorshipCache.CITY_KEY, "Cairo")
                        }
                    })
                }
            }
        }
        if (PrayerPicker.showsCities(countryKey)) {
            val countryCities = remember(countryKey) { PrayerPicker.cityOptions(countryKey) }
            ExposedDropdownMenuBox(expanded = countryCityMenu, onExpandedChange = { countryCityMenu = it }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = WorshipChrome.tr("مدينة مواقيت الصلاة جوه الدولة") }) {
                OutlinedTextField(
                    value = countryCities.firstOrNull { it.first == countryCity }?.second ?: countryCities.firstOrNull()?.second.orEmpty(),
                    onValueChange = {}, readOnly = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryCityMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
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
            MutedText(WorshipChrome.tr("البلد دي معروضة بمدينتها الأكبر، مفيش قايمة مدن ليها."))
        }
        if (PrayerPicker.showsGovernorates(countryKey)) {
            // The governorate select: legacy is a <select> (Worship.jsx:1253, aria-label «مدينة مواقيت الصلاة») and so
            // is this. Twenty-odd cities as chips pushed the times down the card, and a select cuts no label.
            var cityMenu by remember { mutableStateOf(false) }
            val cityOptions = listOf("" to WorshipChrome.tr("حسب موقعي")) + PrayerCities.CITIES
            // Item 25: the field showed «حسب موقعي» and the menu's first row said it again, one above the other. The
            // field names the state now («موقعي الحالي»); the row keeps the words of the choice itself.
            val cityFieldText = if (cityKey.isBlank()) (if (autoMode) WorshipChrome.tr("موقعي الحالي") else WorshipChrome.tr("القاهرة")) else cityOptions.firstOrNull { it.first == cityKey }?.second ?: WorshipChrome.tr("القاهرة")
            ExposedDropdownMenuBox(expanded = cityMenu, onExpandedChange = { cityMenu = it }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = WorshipChrome.tr("مدينة مواقيت الصلاة") }) {
                OutlinedTextField(
                    value = cityFieldText,
                    onValueChange = {}, readOnly = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = RafeeqType.caption),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityMenu) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
                )
                ExposedDropdownMenu(expanded = cityMenu, onDismissRequest = { cityMenu = false }) {
                    cityOptions.forEach { (key, chipLabel) ->
                        DropdownMenuItem(text = { Text(chipLabel, fontSize = RafeeqType.body) }, onClick = {
                            cityMenu = false
                            cityKey = key
                            if (key.isEmpty()) {
                                autoMode = true
                                kv.set(WorshipCache.CITY_MODE_KEY, "auto")
                                kv.set(WorshipCache.CITY_KEY, "Cairo")
                                // Ask for location only now, when the person actually turns GPS mode on.
                                scope.launch {
                                    if (services.location.requestPermission()) gpsFix = services.location.current()
                                }
                            } else {
                                autoMode = false
                                kv.set(WorshipCache.CITY_MODE_KEY, "manual")
                                kv.set(WorshipCache.CITY_KEY, key)
                                gpsFix = null
                            }
                        })
                    }
                }
            }
        }
        // Asr school, explicit: the default is Shafi'i exactly as before; Hanafi moves Asr to
        // shadow factor 2. Picking clears the cached days first, so no Shafi'i day can be shown
        // (or scheduled, or pushed to the widget) under a Hanafi pick while the fetch runs.
        Text(WorshipChrome.tr("وقت العصر"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
        MutedText(WorshipChrome.tr("الافتراضي شافعي زي جدول مصر. لو بتتبع المذهب الحنفي، العصر بيبدأ لما ظل الحاجة يبقى ضعف طولها، وبيتأخر عن الافتراضي."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AsrSchool.entries.forEach { school ->
                RfChip(school.label, selected = asrSchool == school, onClick = {
                    if (asrSchool != school) {
                        asrSchool = school
                        AsrSchool.save(store, school)
                        kv.remove(WorshipCache.SNAPSHOT_KEY)
                        kv.remove(WorshipCache.CALENDAR_KEY)
                        snapshot = null
                        calendar = emptyList()
                    }
                })
            }
        }
        MutedText(asrSchool.note)
        // High-latitude rule, explicit like Asr: it only ever touches a day the provider could
        // not answer for. Picking clears the cached days first, so no day divided by the old
        // rule is shown or scheduled under the new pick while the fetch runs.
        Text(WorshipChrome.tr("قاعدة خطوط العرض العالية"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
        MutedText(WorshipChrome.tr("في البلاد اللي الشمس فيها مش بتوصل لزاوية الفجر والعشاء (زي شمال أوروبا في الصيف)، الليل بيتقسم بقاعدة منشورة. القاعدة بتتطبق على الأيام اللي المزوّد مش قادر يحسبها بس."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HighLatitudeRule.entries.forEach { rule ->
            RfChip(rule.label, selected = hlRule == rule, onClick = {
                if (hlRule != rule) {
                    hlRule = rule
                    HighLatitudeRule.save(store, rule)
                    kv.remove(WorshipCache.SNAPSHOT_KEY)
                    kv.remove(WorshipCache.CALENDAR_KEY)
                    snapshot = null
                    calendar = emptyList()
                }
            })
        }
        }
        MutedText(hlRule.note + WorshipChrome.tr(" بتوصي بيها ") + hlRule.source + ".")
        }
        // 1.3 governorate + timezone
        val tz = state.timezone
        // Built from the parts that exist: in auto mode there is no city name, and joining a blank one left a
        // separator with nothing in front of it ("· توقيت مصر").
        // A cached snapshot from an earlier GPS fix must not rename the
        // default Cairo place (the «كاليفورنيا · توقيت مصر» line).
        val tzLine = listOfNotNull(
            displayGov.takeIf { it.isNotBlank() },
            (if (tz == "Africa/Cairo") WorshipChrome.tr("توقيت مصر") else tz).takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        // The header row above already names the place and the Egyptian method, and the
        // method line under the prayer rows states the calculation method in full, so
        // neither is repeated inside the card. The timezone line stays only when it
        // says something the header does not: a place outside Egypt.
        if (tz != "Africa/Cairo" && tzLine.isNotBlank()) MutedText(tzLine)
        // Worship.jsx:1264-1266, native wording only: the browser sentences describe a browser we are not.
        val placeName = displayGov.ifBlank { WorshipChrome.tr("القاهرة") }
        val panels = prayerPermissionPanels(
            cityChosen = cityKey.isNotBlank() || !autoMode, hasFix = gpsFix != null,
            location = services.location.state, notifications = services.notifPermission.state
        )
        if (panels.locationRefused || panels.locationNotGranted) {
            if (panels.locationRefused) {
                // R55: the control says what pressing it does. The instruction to the reader belongs in the
                // sentence above it, not on the button.
                RfAmberNote(
                    WorshipChrome.tr("صلاحية الموقع مقفولة، فبنعرض مواقيت {place} ومش متظبطة على مكانك. افتح الإعدادات وفعّل الموقع.", mapOf("place" to (placeName))),
                    WorshipChrome.tr("افتح الإعدادات")
                ) { services.appSettings.openLocationSettings() }
            } else {
                // R55: an ungranted permission is a button a person can press, labelled «اسمح». The underlined
                // line it used to be read as a footnote, and a footnote is not a permission request.
                RfAmberNote(
                    WorshipChrome.tr("صلاحية الموقع مش متاحة، فبنعرض مواقيت {place}.", mapOf("place" to (placeName))),
                    WorshipChrome.tr("اسمح")
                ) {
                    scope.launch {
                        gpsEnableError = ""
                        val fix = if (services.location.requestPermission()) services.location.current() else null
                        if (fix != null) gpsFix = fix else gpsEnableError = WorshipChrome.tr("تعذر تحديد موقعك حالياً.")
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
                WorshipChrome.tr("الإشعارات مقفولة، فتنبيه الأذان ومواقيت الصلاة مش هيوصلك. افتح الإعدادات وفعّل الإشعارات."),
                WorshipChrome.tr("افتح الإعدادات")
            ) { services.appSettings.openNotificationSettings() }
        }
        // The Fajr alarm's switch (28 Dec): the screen that has to be satisfied before the alarm stops had no
        // way in - it compiled and could never be reached. The permissions are asked inside the card, at the
        // moment the switch is turned on.
        //
        // Behind the flag until the verification ladder is in the same tree (main, 28 Dec 2026): the card reached
        // main without it, and a switch that asks for the camera and exact alarms and then leads to a check nobody
        // has seen is worse than no switch. DawnFeatureTest holds this guard and the flag together.
        if (eg.rafeeq.app.dawn.DawnFeature.CARD_VISIBLE) DawnAlarmCard(services.store)
    }

    if (onOpenQibla != null) QiblaEntryCard(onOpenQibla)

    // 1.9 / 1.10 refresh line
    // One sentence per state, never both: with nothing on screen the card's own line is the whole message;
    // a failed refresh only gets the compact row when there are times already showing that it failed to replace.
    val hasTimes = !state.today?.timings.isNullOrEmpty()
    if (refreshing) {
        LoadingState(WorshipChrome.tr("جارٍ تحديث المواقيت..."))
    } else if (failed && hasTimes) {
        ErrorStateCompact(WorshipChrome.tr("المواقيت ما اتحدثتش."), onRetry = { refreshRequest++ }, retryLabel = WorshipChrome.tr("جرّب تاني"))
    } else if (PrayerRefreshLine.showsNoTimesLine(failed, hasTimes)) {
        // Nothing on screen to replace, so the person is told why the card is empty instead of being shown an
        // empty card with no explanation.
        ErrorStateCompact(PrayerRefreshLine.NO_TIMES, onRetry = { refreshRequest++ }, retryLabel = PrayerRefreshLine.RETRY)
    }

    // A day the high-latitude rule could not put in order prints no clock at all, like the web:
    // the warning stands where the times would be, and nothing is scheduled for it either.
    val timesUsable = state.today?.let { HighLatitude.dayUsable(it) } ?: false
    state.today?.timeWarning?.takeIf { it.isNotBlank() }?.let { warning ->
        MutedText(warning + WorshipChrome.tr(" مش هيتعرض وقت ولا هيتبعت تنبيه ولا أذان على اليوم ده."))
    }

    // 1.12 the prayer rows, six of them: sunrise is listed with the prayers but is not one of the five fard.
    // Fusion panel (radius 18, 16dp sides) at the scaffold's full width:
    // 16dp from both screen edges, no lane, no leftward shift.
    val anyShownTime = timesUsable && PrayerCalendar.TIMES_LIST.any { (key, _) ->
        PrayerCalendar.formatPrayerTime(state.today?.timings?.get(key)) != "\u2014"
    }
    // With no usable day the single error/loading line above is the whole
    // message; an empty rows card would repeat it a second and third time.
    // Zero gap inside the times panel: six 52dp rows (not 65dp — six
    // Fusion rows made the panel 390dp+ of mostly air) stack directly,
    // the next-prayer wash carrying the separation.
    if (anyShownTime) eg.rafeeq.app.ui.kit.RfCard(modifier = Modifier.fillMaxWidth()) {
        // The table says which day it is (review, 19 Dec): after Isha the next day is the one a person is looking
        // for, and a table of six times with no day on it cannot be checked against anything.
        val tableDay = state.today?.dateKey
        val cairoToday = java.time.LocalDate.now(PrayerCalendar.EGYPT)
        val dayLabel = tableDay?.let { key ->
            // No year on this line (Gemini's 48-shot review, item 6): «النهارده · 24 ديسمبر 2026» in a row that
            // already says «مواقيت الصلاة» was the widest thing in the header and clipped at 320, and the year is
            // the one part of it nobody is checking - the rows are today's and tomorrow's by definition.
            val date = (eg.rafeeq.app.worship.WorshipDateFormat.arabicDate(key) ?: key)
                .replace(Regex("\\s*\\d{4}$"), "")
            when (key) {
                cairoToday.plusDays(1).toString() -> WorshipChrome.tr("بكرة · {d}", mapOf("d" to date))
                cairoToday.toString() -> WorshipChrome.tr("النهارده · {d}", mapOf("d" to date))
                else -> date
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(R.drawable.rf_clock), null, Modifier.size(16.dp), tint = onAccent())
            Text(WorshipChrome.tr("مواقيت الصلاة"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
            if (!dayLabel.isNullOrBlank()) Text(dayLabel, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = onInk().copy(alpha = 0.7f), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        PrayerCalendar.TIMES_LIST.forEachIndexed { index, (key, label) ->
            // A hairline between rows (review, 19 Dec): six rows in one panel with nothing between them read as one
            // block of text, and the eye had no line to follow across to the time.
            if (index > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(if (LocalIsDark.current) p.nightLine else p.line))
            val time = if (timesUsable) state.today?.timings?.get(key) else null
            // The key alone is not enough: after Isha the next prayer is TOMORROW's Fajr, and matching by key
            // marked today's passed Fajr at 5:13 while the card above said «بكرة 5:14» (Ahmed's screenshot, 21 Dec).
            // Only the upcoming one is marked — never one that has already passed.
            val isNext = state.next?.key == key &&
                (state.next?.dateKey == null || state.next?.dateKey == state.todayKey)
            // A 52dp row, not FusionLineRow's >=65dp: six of those made
            // this panel dominate the tab. Still above the 48dp floor,
            // one title size for name and time alike (Ahmed's rule for
            // this list), next prayer marked by the wash below.
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(if (isNext) p.mintWash.copy(alpha = if (LocalIsDark.current) 0.18f else 0.55f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // One size and weight for every row, name and time alike
                // (Ahmed: morning and evening rows looked like different
                // fonts — the time was 20sp against the name's 16sp, and the
                // next prayer was ExtraBold against SemiBold/Bold, so the
                // "different" row moved through the day). The next prayer is
                // marked by its background and accent colour only.
                // «الأفق» (30 Dec): each prayer carries its mark from today's log - a filled check once prayed, an
                // empty ring before. Sunrise is not a prayer and keeps the ring's width blank so the names align.
                val prayedIt = key in PrayerCalendar.PRAYER_KEYS && todayLog[key] == true
                Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .then(when {
                        key !in PrayerCalendar.PRAYER_KEYS -> Modifier
                        prayedIt -> Modifier.background(eg.rafeeq.app.ui.kit.Hz.accent)
                        else -> Modifier.border(1.5.dp, eg.rafeeq.app.ui.kit.Hz.line, androidx.compose.foundation.shape.CircleShape)
                    }), contentAlignment = Alignment.Center) {
                    if (prayedIt) Icon(painterResource(R.drawable.rf_check), null, Modifier.size(16.dp), tint = eg.rafeeq.app.ui.kit.Hz.onAccent)
                }
                Text(label, Modifier.weight(1f), fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.SemiBold, color = onInk())
                val shown = PrayerCalendar.formatPrayerTime(time, key = key)
                if (shown != "\u2014") Text(shown, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.SemiBold, color = if (isNext) onAccent() else onInk())
            }
        }
    }


    // Share today's times as a clean card with the download link (Ahmed, 2026-12-17).
    // Only when the times on screen are usable — never share a blank or warned day.
    if (timesUsable && hasTimes) {
        ShareResultButton(WorshipChrome.tr("شارك المواقيت"), kind = "prayer") {
            val dateLabel = snapshot?.let {
                listOf(
                    WorshipDateFormat.hijriApiToWords(it.hijri),
                    WorshipDateFormat.arabicDate(it.date),
                ).filterNotNull().filter { part -> part.isNotBlank() }.joinToString(" · ")
            } ?: ""
            ShareCards.prayer(
                place = displayGov,
                dateLabel = dateLabel,
                times = PrayerCalendar.TIMES_LIST.map { (key, label) ->
                    label to PrayerCalendar.formatPrayerTime(state.today?.timings?.get(key), key = key)
                },
                english = eg.rafeeq.app.i18n.Strings.lang == "en",
            )
        }
    }

    // 1.13 / 1.14 the two notes legacy keeps collapsed under the card (Worship.jsx:1281 and :1289)
    val placeNameEarly = displayGov.ifBlank { WorshipChrome.tr("موقعك") }
    val tzRaw = state.timezone
    val tzText = if (tzRaw == "Africa/Cairo") WorshipChrome.tr("توقيت مصر (Africa/Cairo)") else tzRaw
    RfDisclosure(WorshipChrome.tr("الصلاة في السفر")) {
        MutedText(
            WorshipChrome.tr(
                "المواقيت دي محسوبة لـ{place} · {tz}. لو مسافر بره مصر، اختار «حسب موقعي» من القايمة فوق واسمح بصلاحية الموقع، والمواقيت هتتظبط على مكانك الحالي حسب طريقة البلد اللي إنت فيها.",
                mapOf("place" to placeNameEarly, "tz" to tzText)
            )
        )
        // Polish (2026-12-10): the Dar Al-Ifta link lived here — it is listed in
        // «مصادر المعلومات» in «حسابي» now; the guidance text stays.
    }
    // Item 13 (2026-12-09): the method stays on the screen, the source name does not — sources live only
    // in «مصادر المعلومات» in «حسابي».
    MutedText(
        WorshipChrome.tr("المواقيت حسب طريقة {method}", mapOf("method" to methodLabel(state.today?.methodId).ifBlank { WorshipChrome.tr("الهيئة المصرية العامة للمساحة") })) + ". " +
            WorshipChrome.tr("قارن المواقيت بأذان مسجدك المحلي.")
    )


    // 1.15 fasting reminder
    val egyptDay = eg.rafeeq.app.worship.HijriEgypt.dayFor(
        java.time.Instant.ofEpochMilli(now.toEpochMilli()).atZone(PrayerCalendar.EGYPT).toLocalDate().toString()
    )
    // Today's fast ends at Maghrib (same rule as HomeRoute): after it the
    // card must not still say «صيام الخميس» on Thursday evening. Maghrib
    // comes from today's dated prayer day; with no timings, the next
    // prayer still tells us — Isha next, or tomorrow's Fajr next, means
    // Maghrib has passed.
    val nextPrayer = state.next
    val afterMaghrib = state.today
        ?.let { PrayerCalendar.prayerInstant(it.dateKey, it.timings["Maghrib"], PrayerCalendar.EGYPT) }
        ?.let { !now.isBefore(it) }
        ?: (nextPrayer?.key == "Isha" ||
            (nextPrayer?.key == "Fajr" && nextPrayer.dateKey != state.todayKey))
    val fasting = WorshipHelpers.fastingForDay(
        if (egyptDay?.resolved == true) egyptDay.key() else snapshot?.hijri ?: "",
        now, PrayerCalendar.EGYPT, unresolved = egyptDay?.resolved != true,
        afterMaghrib = afterMaghrib,
    )
    if (fasting != null) {
        RfCard {
            Text(fasting.title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
            MutedText(fasting.detail)
        }
    }

    // 1.16 khatma planner
    SectionTitle(WorshipChrome.tr("منظم ختمة القرآن"))
    RfCard {
        // Worship.jsx:1300 - a <select> of "ختمة N يوماً", not chips.
        var planMenu by remember { mutableStateOf(false) }
        androidx.compose.material3.ExposedDropdownMenuBox(expanded = planMenu, onExpandedChange = { planMenu = it }) {
            // A field in the app's own shape, not a Material default (main, 23 Dec: Ahmed's words for these
            // controls were «ازرار ديفولت»). Same anatomy as the transit place field: card fill, one hairline,
            // 12dp corners, the chevron at the end. The dropdown still anchors to it through menuAnchor().
            Box(
                Modifier.fillMaxWidth().menuAnchor().heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(rafeeqCard())
                    .border(1.dp, if (LocalIsDark.current) eg.rafeeq.app.ui.theme.LocalRafeeq.current.nightLine else eg.rafeeq.app.ui.theme.LocalRafeeq.current.line, RoundedCornerShape(RafeeqRadius.control))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        WorshipChrome.tr("ختمة {days} يوماً", mapOf("days" to (khatmaPlan))),
                        Modifier.weight(1f),
                        fontSize = RafeeqType.caption,
                        // The field's value reads as text, in the theme's own text colour (main, 24 Dec: «ختمة 30
                        // يومًا» was washed out on the dark card). `ink` is the LIGHT theme's text colour - #123F46
                        // on a #0F292D card - so the value looked disabled in dark mode. Paper on dark, ink on light,
                        // the same pair every other field in this file uses.
                        color = if (LocalIsDark.current) eg.rafeeq.app.ui.theme.LocalRafeeq.current.paper
                                else eg.rafeeq.app.ui.theme.LocalRafeeq.current.ink,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Icon(
                        painterResource(eg.rafeeq.app.R.drawable.rf_chevron_down), null,
                        Modifier.size(16.dp),
                        tint = eg.rafeeq.app.ui.theme.LocalRafeeq.current.muted,
                    )
                }
            }
            ExposedDropdownMenu(
                expanded = planMenu,
                onDismissRequest = { planMenu = false },
                modifier = Modifier.background(rafeeqCard()),
            ) {
                Khatma.PLANS.forEach { days ->
                    DropdownMenuItem(text = { Text(WorshipChrome.tr("ختمة {days} يوماً", mapOf("days" to (days))), color = onInk()) }, onClick = {
                        planMenu = false; khatmaPlan = days; WorshipCache.saveKhatmaPlan(store, days)
                    })
                }
            }
        }
        MutedText(WorshipChrome.tr("الورد اليومي: {pages} صفحة في اليوم (حوالي {per} صفحات بعد كل صلاة).", mapOf("pages" to (Khatma.pagesPerDay(khatmaPlan)), "per" to (Khatma.pagesPerSalah(khatmaPlan)))))
        val page = WirdResumeReader.readWirdResume(kv, now)?.page ?: 1
        MutedText(WorshipChrome.tr("تقدمك الحالي: صفحة {page} من {total} ({pct}%)", mapOf("page" to page, "total" to Khatma.TOTAL_PAGES, "pct" to Khatma.progressPercent(page))) + ".")
        if (page in 2 until Khatma.TOTAL_PAGES) {
            // The plan re-spread from where the reader actually is, so a missed day is not a lost plan.
            val today = LocalDate.parse(state.todayKey)
            val re = Khatma.rebalance(page, today.plusDays(khatmaPlan - 1L), today)
            MutedText(WorshipChrome.tr("لو كملت من صفحة {page}: فاضل {left} صفحة، يعني {pages} صفحة في اليوم خلال {days} يوم من النهارده (حوالي {per} بعد كل صلاة).",
                mapOf("page" to page, "left" to re.pagesLeft, "pages" to re.perDay, "days" to re.daysLeft, "per" to re.perSalah)))
        }
        val todayKey = state.todayKey
        val marked = todayKey in khatmaDays
        // Marked is a state, not a second primary action: the wash + border +
        // selected semantics carry it (shape by function), so the button stops
        // shouting the same primary fill before and after the portion is done.
        eg.rafeeq.app.ui.kit.RfAction(
            text = if (marked) WorshipChrome.tr("✓ خلّصت ورد النهاردة") else WorshipChrome.tr("علّم إني خلّصت ورد النهاردة"),
            onClick = {
                khatmaDays = if (marked) khatmaDays - todayKey else Khatma.trim(khatmaDays + todayKey)
                WorshipCache.saveKhatmaDays(store, khatmaDays)
            },
            modifier = Modifier.fillMaxWidth(),
            family = if (marked) eg.rafeeq.app.ui.kit.RfActionFamily.Secondary else eg.rafeeq.app.ui.kit.RfActionFamily.Primary,
            selected = marked,
        )
        val streak = Khatma.streak(khatmaDays, LocalDate.parse(todayKey))
        if (streak > 0) MutedText(if (streak == 1) WorshipChrome.tr("{n} يوم ورا بعض", mapOf("n" to streak)) else WorshipChrome.tr("{n} أيام ورا بعض", mapOf("n" to streak)))
        // Worship.jsx:1316 - an optional daily reminder: the time field, «إلغاء» once one is set, and a note
        // when the notification could not be scheduled.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MutedText(WorshipChrome.tr("تذكير يومي اختياري"))
            // System action, not a hand-drawn box + underlined text (shape by function):
            // 48dp small secondary for the time, quiet for cancelling it.
            eg.rafeeq.app.ui.kit.RfAction(
                text = if (khatmaRemind.isEmpty()) WorshipChrome.tr("اضغط لتحديد الوقت") else khatmaRemind,
                onClick = { pickTime = true },
                family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                small = true,
            )
            if (khatmaRemind.isNotEmpty()) {
                eg.rafeeq.app.ui.kit.RfAction(
                    text = WorshipChrome.tr("إلغاء"),
                    onClick = {
                        khatmaRemind = ""
                        WorshipCache.saveKhatmaRemind(store, "")
                        services.notifier.cancel(KhatmaReminder.NOTIF_ID)
                        remindNote = ""
                    },
                    family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet,
                    small = true,
                )
            }
        }
        if (remindNote.isNotEmpty()) MutedText(remindNote)
        if (pickTime) {
            val start = KhatmaReminder.parse(khatmaRemind) ?: java.time.LocalTime.of(20, 0)
            val picker = androidx.compose.material3.rememberTimePickerState(
                initialHour = start.hour, initialMinute = start.minute, is24Hour = true
            )
            // A picker is not a confirmation: the app's picker panel, not Material's AlertDialog (main, 22 Dec).
            eg.rafeeq.app.ui.kit.RfPickerDialog(
                open = pickTime,
                title = WorshipChrome.tr("وقت التذكير اليومي"),
                onDismiss = { pickTime = false },
                content = { androidx.compose.material3.TimePicker(state = picker) },
                actions = {
                    eg.rafeeq.app.ui.kit.RfAction(
                        text = WorshipChrome.tr("تم"),
                        onClick = {
                            // Latin digits: the stored key is parsed with a Latin regex (see AndroidDailyNotifier).
                            val time = "%02d:%02d".format(java.util.Locale.US, picker.hour, picker.minute)
                            khatmaRemind = time
                            WorshipCache.saveKhatmaRemind(store, time)
                            val ok = services.notifier.scheduleDaily(
                                KhatmaReminder.NOTIF_ID, picker.hour, picker.minute, KhatmaReminder.TITLE, KhatmaReminder.BODY
                            )
                            remindNote = if (ok) "" else KhatmaReminder.UNSCHEDULED_NOTE
                            pickTime = false
                        },
                    )
                    eg.rafeeq.app.ui.kit.RfAction(
                        text = WorshipChrome.tr("إلغاء"),
                        onClick = { pickTime = false },
                        family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet,
                    )
                },
            )
        }
    }


    // 1.16b «كمّل وردك» — moved from Home (brief item 7, 2026-12-10): the resume card lives on the
    // prayer screen now, as its own standalone card. Same state Home read (WirdResumeReader over the
    // same store keys), same rule (shown only when the person has read something), same label; the tap
    // opens the reader directly at the resume page instead of dropping the person on the worship lane.
    val wirdResume = WirdResumeReader.readWirdResume(kv, now)
    if (wirdResume != null) {
        val wirdLabel = WirdResumeReader.wirdResumeLabel(wirdResume) +
            (wirdResume.audio?.takeIf { it.page == wirdResume.page }?.let { WorshipChrome.tr(" · آخر تلاوة آية {n}", mapOf("n" to (it.ayah))) } ?: "")
        RfCard {
            Row(
                Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget)
                    .clickable(role = Role.Button) { onOpenPage?.invoke(wirdResume.page) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(WorshipChrome.tr("كمّل وردك"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
                    Text(wirdLabel, fontSize = RafeeqType.caption, color = onInk().copy(alpha = 0.6f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Icon(painterResource(if (LocalLayoutDirection.current == LayoutDirection.Rtl) R.drawable.rf_chevron_left else R.drawable.rf_chevron_right), null, tint = onAccent(), modifier = Modifier.size(16.dp))
            }
        }
    }

    // 1.17 prayer log
    SectionTitle(WorshipChrome.tr("متابعة صلوات اليوم"))
    RfCard {
        // Worship.jsx:1329 - all five are on screen at once, as icon-over-label buttons in one row; a
        // scrolling row pushed العشاء off the edge, where nobody would look for it.
        // The template already says «من 5 صلوات», so x is the count alone: it read «0 / 5 من 5 صلوات»
            // (review of build 533, 27 Dec).
            Text(WorshipChrome.tr("{x} من 5 صلوات", mapOf("x" to ltr("$doneCount"))), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onInk())
        // Five cells share the row, and at 320dp a 12sp «المغرب» in a fifth of it broke between «المغر» and «ب»
        // (review of build 533, 27 Dec). The gap and the label give way before the word does: under 56dp a cell the
        // row closes up to 4dp and the label drops to 11sp, which is the size it last fitted at.
        val review = eg.rafeeq.app.core.rememberReviewMoment()
        BoxWithConstraints {
            val narrowCells = maxWidth / 5 < 56.dp
            val cellGap = if (narrowCells) 4.dp else 8.dp
            val cellLabel = if (narrowCells) 11.sp else RafeeqType.caption
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(cellGap)) {
                for ((key, label) in PrayerCalendar.PRAYER_LIST) {
                    val on = todayLog[key] == true
                    val line = if (on) p.brand else if (LocalIsDark.current) p.nightLine else p.line
                    val fill = if (on) p.brand else (if (LocalIsDark.current) p.night else p.paper)
                    val tint = if (on) p.paper else onInk()
                    Column(
                        // The unmarked fill is paper, which is the card surface itself
                        // in the light theme (Roles.cardSurface): without the hairline
                        // the five cells had no boundary and only the icon said where
                        // one prayer ended. Selected is announced, not colour-only.
                        Modifier.weight(1f).heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control))
                            .background(fill)
                            .border(1.dp, if (on) p.brand else if (LocalIsDark.current) p.nightLine else p.line, RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control))
                            .semantics { selected = on }
                            .clickable(role = Role.Button) {
                                val day = (log[state.todayKey] ?: emptyMap()).toMutableMap()
                                day[key] = !on
                                log = log + (state.todayKey to day)
                                WorshipCache.savePrayerLog(store, log)
                                // The fifth prayer of the day ticked: the good moment for the Play rating sheet.
                                if (!on && PrayerCalendar.PRAYER_LIST.all { (k, _) -> day[k] == true }) review()
                            }
                            .padding(vertical = 8.dp, horizontal = 1.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painterResource(if (on) R.drawable.rf_check_circle_2 else R.drawable.rf_expenses_circle),
                            contentDescription = null, modifier = Modifier.size(16.dp), tint = if (on) p.paper else line
                        )
                        // Two lines are allowed, but a word may never split: the size above is chosen so
                        // «المغرب» fits its cell whole at 320dp (review of build 533, 27 Dec).
                        Text(label, fontSize = cellLabel, fontWeight = FontWeight.Bold, color = tint, maxLines = 2, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        // Worship.jsx:1343 - the month grid lives inside this card, collapsed, and carries no header of
        // its own: the summary line is the whole label.
        RfDisclosure(WorshipChrome.tr("سجل الشهر الحالي")) { MonthGrid(log, state.todayKey) }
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
                        // An empty day is paper on the paper card: the hairline is
                        // its only boundary (filled days already carry their fill).
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(RafeeqRadius.small)).background(color)
                            .then(if (cell.done == 0) Modifier.border(1.dp, if (dark) p.nightLine else p.line, RoundedCornerShape(RafeeqRadius.small)) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${cell.day}", fontSize = RafeeqType.caption, color = textColor, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(4.dp)) // month-grid rows: this Column has no spacedBy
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

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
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
    // Auto-advance (Ahmed's standing rule): finishing a dhikr scrolls the next
    // one into view, so the reader never hunts for where they stopped. The
    // countdown itself is unchanged («متبقي N» down to «تم»).
    val advanceScope = rememberCoroutineScope()
    val cardRequesters = remember { mutableMapOf<String, BringIntoViewRequester>() }
    fun requesterFor(id: String): BringIntoViewRequester =
        cardRequesters.getOrPut(id) { BringIntoViewRequester() }
    val total = WorshipData.ADHKAR.count { it.cat == cat }
    val completed = query.isBlank() && filtered.isNotEmpty() && filtered.all { (counts[it.id] ?: 0) >= it.count }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(WorshipChrome.tr("ابحث في الأذكار أو الاستخارة أو السفر..."), fontSize = RafeeqType.body) },
        colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
    )
    // Legacy wraps all nine categories (Worship.jsx:1368), but at 320dp that puts the first dhikr at the
    // halfway point of the screen on a tab people open to read. Compact row instead: the first three plus
    // whichever category is selected - never hiding what you are looking at - and «المزيد» for the rest.
    if (allCats) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in WorshipData.ADHKAR_CATS) {
                RfChip(WorshipChrome.tr(c), selected = query.isBlank() && cat == c, onClick = { cat = c; query = "" })
            }
            RfChip(WorshipChrome.tr("أقل"), selected = false, onClick = { allCats = false })
        }
    } else {
        // Use real chip measurement instead of predicting width with a different text style.
        // At narrow widths or large font scales, wrap rather than clipping the overflow action.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val shown = (listOf(cat) + WorshipData.ADHKAR_CATS.filter { it != cat }).take(2)
            for (c in shown) RfChip(WorshipChrome.tr(c), selected = query.isBlank() && cat == c, onClick = { cat = c; query = "" })
            RfChip(WorshipChrome.tr("المزيد"), selected = false, onClick = { allCats = true })
        }
    }

    if (completed) {
        RfCard {
            Text(WorshipChrome.tr("تقبّل الله! أتممت جميع «{cat}» اليوم", mapOf("cat" to (WorshipChrome.tr(cat)))), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = onAccent())
            MutedText(WorshipChrome.tr("جعلها الله في ميزان حسناتك وحفظك بحفظه."))
        }
    }

    if (filtered.isEmpty()) {
        EmptyState(WorshipChrome.tr("مفيش أذكار مطابقة"), WorshipChrome.tr("جرّب كلمة تانية أو صنف تاني"), art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH)
        return
    }

    for ((index, d) in filtered.withIndex()) {
        val done = (counts[d.id] ?: 0).coerceAtMost(d.count)
        val remaining = (d.count - done).coerceAtLeast(0)
        RfCard(modifier = Modifier.bringIntoViewRequester(requesterFor(d.id))) {
            // Item 13 (2026-12-10): the hadith reference lives only in «مصادر المعلومات» — no source beside the row.
            Text(d.cat, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onAccent())
            Text(d.text, fontSize = RafeeqType.title, color = onInk())
            // Worship.jsx:1397 - the counter on one side and the reset at the far end, nothing between them:
            // a second counter next to the first read as a score that never moves.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RfButton(
                    if (remaining == 0) WorshipChrome.tr("تم") else WorshipChrome.tr("متبقي {n}", mapOf("n" to (remaining))),
                    enabled = remaining > 0,
                    onClick = {
                        counts = counts + (d.id to (done + 1))
                        WorshipCache.saveDhikrCounts(store, todayKey, counts)
                        if (remaining == 1) {
                            // Just finished: bring the next dhikr in this list
                            // into view after a beat, so «تم» is seen first.
                            val next = filtered.getOrNull(index + 1)
                            if (next != null) advanceScope.launch {
                                delay(350)
                                runCatching { requesterFor(next.id).bringIntoView() }
                            }
                        }
                    }
                )
                // Worship.jsx:1398-1410 - «بطاقة الذكر (صورة)»: a PNG of this dhikr handed to the share sheet.
                // Shown only when the export seam can actually share, so the control never appears and does
                // nothing; the label is legacy's, unchanged.
                if (services.exportIo.available()) {
                    val scope = rememberCoroutineScope()
                    eg.rafeeq.app.ui.kit.RfAction(WorshipChrome.tr("بطاقة الذكر (صورة)"), {
                        scope.launch {
                            val bytes = DhikrCardImage.render(
                                DhikrCardImage.Spec(d.cat, d.text, d.ref, d.count)
                            )
                            services.exportIo.share(DhikrCardImage.fileName(d.id), "image/png", bytes)
                        }
                    }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet)
                }
                }
                // A mis-tap on a religious counter has to be correctable, so the reset is always there and
                // does its work without a confirmation dialog.
                Icon(
                    painterResource(R.drawable.rf_prayer_rotate_ccw), contentDescription = WorshipChrome.tr("إعادة"),
                    // 48dp target, 18dp glyph (15dp padding inside).
                    modifier = Modifier.size(FusionTokens.minTarget).clickable {
                        counts = counts + (d.id to 0)
                        WorshipCache.saveDhikrCounts(store, todayKey, counts)
                    }.padding(15.dp),
                    tint = if (done > 0) onInk() else p.line
                )
            }
        }
    }
    MutedText(WorshipChrome.tr("{total} ذكر في «{cat}»", mapOf("total" to (total), "cat" to (cat))))
}

// ---------------------------------------------------------------- 5. المسبحة

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
    // The tasbih carries its own dhikr (Ahmed's standing rule), remembered across launches.
    val tasbihDhikr = listOf("سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "لَا إِلَهَ إِلَّا اللَّهُ", "أَسْتَغْفِرُ اللَّهَ", "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ")
    var dhikr by remember { mutableStateOf(kv.get("tasbeeh_dhikr")?.takeIf { it in tasbihDhikr } ?: tasbihDhikr[0]) }

    RfCard {
        // Worship.jsx:1419 - the label, the target and the reset all live in the card's header row; the big
        // control below is a circle, not a full-width pill, so it reads as something you press repeatedly.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(WorshipChrome.tr("المسبحة الإلكترونية"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onInk().copy(alpha = 0.6f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Legacy's control is a <select> (Worship.jsx:1421); three chips did not fit the header at
                // 320dp and pushed the reset off the card.
                Icon(
                    painterResource(R.drawable.rf_prayer_rotate_ccw), contentDescription = WorshipChrome.tr("تصفير"),
                    modifier = Modifier.size(FusionTokens.minTarget).clickable {
                        count = 0
                        kv.set(WorshipCache.TASBEEH_COUNT_KEY, "0")
                    }.padding(15.dp),
                    tint = onInk()
                )
            }
        }
        // The targets live in the card, always visible, and the target appears exactly once on the screen: in the
        // chip that is the control. A floating menu could not be photographed by the render harness, so a state
        // that only existed in a popup could never be reviewed; a header that also printed the number said the
        // same thing twice.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in tasbihDhikr) {
                RfChip(d, selected = dhikr == d, onClick = { dhikr = d; kv.set("tasbeeh_dhikr", d) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in listOf(33, 100, 1000)) {
                RfChip(WorshipChrome.tr("هدف {n}", mapOf("n" to (t))), selected = target == t, onClick = {
                    target = t
                    kv.set(WorshipCache.TASBEEH_TARGET_KEY, t.toString())
                })
            }
        }
        Spacer(Modifier.height(12.dp)) // + RfCard gap = 20dp before the circle
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(176.dp).clip(RoundedCornerShape(50))
                    .background(p.brand)
                    .border(4.dp, p.mint, RoundedCornerShape(50))
                    .clickable {
                        count += 1
                        haptic.performHapticFeedback(if (count % target == 0) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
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
                        count.toString(),
                        fontSize = RafeeqType.display,
                        fontWeight = FontWeight.Bold,
                        color = p.paper,
                        fontFamily = Alexandria,
                        style = androidx.compose.ui.text.TextStyle(localeList = androidx.compose.ui.text.intl.LocaleList("ar"))
                    )
                    Text(dhikr, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.mint)
                    Text(WorshipChrome.tr("اضغط للتسبيح"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.mint)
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
    // brandText, not raw brand, as text/icon accent on light cards.
    return if (LocalIsDark.current) p.brandLight else p.brandText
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

@Composable
private fun NextPrayerClock(label: String, target: Long, urgent: Boolean, onElapsed: () -> Unit, clock: () -> Long) {
    val p = LocalRafeeq.current
    val now = eg.rafeeq.app.ui.home.homeClock(1_000L, clock)
    LaunchedEffect(target, now >= target) { if (now >= target) onElapsed() }
    val timer = eg.rafeeq.app.ui.home.HomeTime.countdown(now, target).padStart(8, '0')
    val name: @Composable () -> Unit = {
        Text(label, fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = onInk())
    }
    val time: @Composable () -> Unit = {
        // The clock gets the same one-line label it got on Home (Ahmed, 24 Dec, D6-06 and D4-07): a bare 08:08:38
        // beside a prayer name does not say what it counts to. Same words, same dictionary entry as the home card.
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                eg.rafeeq.app.i18n.HomeProfileChrome.tr("فاضل على الأذان"),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                // Readable, not decorative (main, 25 Dec, from the independent review, item 8): mint at 85% on this
                // card measured 1.37-1.54:1 in the light theme - the label all but disappeared. mutedText is the
                // palette's secondary-text role: 5.80:1 on white in the light theme and 8.63:1 on the dark card.
                fontWeight = FontWeight.Medium, color = p.mutedText,
            )
            Text(timer, fontSize = RafeeqType.heading, fontWeight = FontWeight.SemiBold,
                color = if (urgent) p.warning else onAccent(),
                style = androidx.compose.ui.text.TextStyle(
                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
                    fontFeatureSettings = "tnum",
                ))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth.value < 290f * androidx.compose.ui.platform.LocalDensity.current.fontScale) {
            Column(Modifier.fillMaxWidth()) { name(); time() }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { name() }
                time()
            }
        }
    }
}
