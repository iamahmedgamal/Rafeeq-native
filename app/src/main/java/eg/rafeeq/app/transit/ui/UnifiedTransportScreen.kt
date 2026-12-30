package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.kit.RfTextAction
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.DateFormat
import eg.rafeeq.app.transit.unified.DepartureOrigin
import eg.rafeeq.app.transit.unified.UnifiedCommercialFreshness
import eg.rafeeq.app.transit.unified.UnifiedBooking
import eg.rafeeq.app.transit.unified.UnifiedDeparture
import eg.rafeeq.app.transit.unified.UnifiedResultOrder
import eg.rafeeq.app.transit.unified.UnifiedMode
import eg.rafeeq.app.transit.unified.UnifiedOperatorResult
import eg.rafeeq.app.transit.unified.UnifiedOperatorStatus
import eg.rafeeq.app.transit.unified.UnifiedPlace
import eg.rafeeq.app.transit.unified.UnifiedPlaceKind
import eg.rafeeq.app.transit.unified.UnifiedSearchQuery
import eg.rafeeq.app.transit.unified.UnifiedSearchResult
import eg.rafeeq.app.transit.unified.UnifiedSeats
import eg.rafeeq.app.transit.unified.UnifiedTransportEngine
import eg.rafeeq.app.transit.unified.UnifiedTripPayload
import eg.rafeeq.app.ui.kit.ArabicDatePicker
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.actionSoftText
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.calmCardAccent
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.warningTime
import eg.rafeeq.trains.CAIRO_ZONE
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import eg.rafeeq.app.ui.theme.RafeeqRadius

private fun unifiedTr(ar: String): String =
    TransitServicesChrome.tr(ar)

private val UnifiedClockFormat =
    DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

private val UnifiedArrivalDateFormat =
    DateTimeFormatter.ofPattern("dd/MM", Locale.ENGLISH)

/**
 * Formatting only. The engine owns the fare and its meaning.
 * No rounding, conversion, minimum-price calculation or arithmetic.
 */
private fun unifiedFareText(value: Double): String =
    BigDecimal.valueOf(value)
        .stripTrailingZeros()
        .toPlainString()

/**
 * A newly submitted request has a new identity, including a retry
 * of exactly the same route and date.
 *
 * This is presentation state, not a second search implementation.
 */
private class UnifiedScreenRequest(
    val query: UnifiedSearchQuery,
)

/**
 * Full-height standalone transport screen.
 *
 * Mount inside Rafeeq's existing theme and a bounded-height parent.
 * This screen owns its LazyColumn; do not put it inside another
 * vertically scrolling container.
 *
 * The engine is the sole owner of:
 * - place resolution and confidence;
 * - operator queries and deadlines;
 * - trip ordering and deduplication;
 * - fares and availability;
 * - booking URLs.
 */
@Composable
fun UnifiedTransportScreen(
    modifier: Modifier = Modifier,
    // الاختيار اللي جاي من مخطط الرحلة (أحمد، ٢١ ديسمبر ٢٠٢٦): نقطة بداية للنموذج، مش بحث تلقائي.
    initialFrom: String = "",
    initialTo: String = "",
    initialDate: java.time.LocalDate? = null,
) {
    val engine = remember { UnifiedTransportEngine() }

    DisposableEffect(engine) {
        onDispose {
            engine.close()
        }
    }

    UnifiedTransportScreen(
        engine = engine,
        initialFrom = initialFrom,
        initialTo = initialTo,
        initialDate = initialDate,
        modifier = modifier,
    )
}

/**
 * Use this overload when the engine is already owned by a ViewModel
 * or another application-level owner.
 *
 * An injected engine is not closed by the screen.
 */
@Composable
fun UnifiedTransportScreen(
    engine: UnifiedTransportEngine,
    modifier: Modifier = Modifier,
    initialFrom: String = "",
    initialTo: String = "",
    initialDate: java.time.LocalDate? = null,
) {
    CompositionLocalProvider(
        // The app direction, not a forced RTL (21 Dec, Muse): forcing Rtl here laid out the English build
        // right-to-left. Theme.kt already provides Ltr for lang == "en" and Rtl otherwise.
        LocalLayoutDirection provides androidx.compose.ui.platform.LocalLayoutDirection.current,
    ) {
        UnifiedTransportContent(
            engine = engine,
            modifier = modifier,
            initialFrom = initialFrom,
            initialTo = initialTo,
            initialDate = initialDate,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun UnifiedTransportContent(
    engine: UnifiedTransportEngine,
    modifier: Modifier = Modifier,
    initialFrom: String = "",
    initialTo: String = "",
    initialDate: java.time.LocalDate? = null,
) {
    val p = LocalRafeeq.current

    var fromText by rememberSaveable {
        mutableStateOf(initialFrom)
    }

    var toText by rememberSaveable {
        mutableStateOf(initialTo)
    }

    var fromIsStop by rememberSaveable {
        mutableStateOf(false)
    }

    var toIsStop by rememberSaveable {
        mutableStateOf(false)
    }

    var dateIso by rememberSaveable {
        mutableStateOf(
            (initialDate ?: LocalDate.now(CAIRO_ZONE)).toString(),
        )
    }

    val selectedDate = remember(dateIso) {
        LocalDate.parse(dateIso)
    }

    var showDatePicker by rememberSaveable {
        mutableStateOf(false)
    }

    // The three chips above the results (main, 24 Dec): the date the search is for, a departure time floor, and the
    // one order the list is sorted by. -1 is "any time", the same sentinel the intercity board uses, so the state
    // survives a save and a restore without a nullable Int in rememberSaveable.
    var sortMode by rememberSaveable { mutableStateOf(UnifiedResultOrder.Mode.Nearest) }
    var departAfter by rememberSaveable { mutableStateOf(-1) }
    var availableOnly by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    val afterMinutes = departAfter.takeIf { it >= 0 }

    var request by remember(engine) {
        mutableStateOf<UnifiedScreenRequest?>(null)
    }

    var result by remember(engine) {
        mutableStateOf<UnifiedSearchResult?>(null)
    }

    var collectionFailed by remember(engine) {
        mutableStateOf(false)
    }

    // Said in words when the keyboard's ✓ was pressed on half a query (main, 25 Dec, item 4): the field that is
    // still empty, named, instead of an empty result that looks like «no trips».
    var emptyFieldNotice by remember(engine) {
        mutableStateOf<String?>(null)
    }

    val listState = rememberLazyListState()

    /*
     * Editing the form cancels the active collection.
     * Results for one route must never sit beneath another route.
     */
    fun clearSearch() {
        request = null
        result = null
        collectionFailed = false
    }

    fun submitSearch() {
        // The keyboard's ✓ is the system's, not ours - it cannot be greyed out (main, 25 Dec, from the 48-shot
        // review, item 4). What we can do is refuse to search on half a query: with either field blank nothing is
        // submitted, and the screen says which one is missing instead of opening an empty result.
        if (fromText.isBlank() || toText.isBlank()) {
            emptyFieldNotice = if (fromText.isBlank()) {
                unifiedTr("اكتب محطة القيام الأول")
            } else {
                unifiedTr("اكتب محطة الوصول الأول")
            }
            return
        }
        emptyFieldNotice = null
        result = null
        collectionFailed = false

        request = UnifiedScreenRequest(
            UnifiedSearchQuery(
                from = UnifiedPlace(
                    name = fromText.trim(),
                    kind = if (fromIsStop) {
                        UnifiedPlaceKind.STOP
                    } else {
                        UnifiedPlaceKind.CITY
                    },
                ),
                to = UnifiedPlace(
                    name = toText.trim(),
                    kind = if (toIsStop) {
                        UnifiedPlaceKind.STOP
                    } else {
                        UnifiedPlaceKind.CITY
                    },
                ),
                date = selectedDate,
            ),
        )
    }

    /*
     * Only a deliberate submission starts a search.
     *
     * LaunchedEffect cancels the previous Flow collection on a
     * changed request, without waiting for every operator to answer.
     *
     * Each emission replaces the previous presentation snapshot; availability filtering below is presentation-only.
     */
    LaunchedEffect(engine, request) {
        val active = request ?: return@LaunchedEffect

        try {
            engine.search(
                from = active.query.from,
                to = active.query.to,
                date = active.query.date,
            ).collect { snapshot ->
                if (request === active) {
                    result = snapshot
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (request === active) {
                collectionFailed = true
            }
        }
    }

    val snapshot = result
    // Expire using a local clock only; no network refresh and no background collector.
    var showAt by remember(snapshot) { mutableStateOf(Instant.now()) }
    LaunchedEffect(snapshot) {
        while (snapshot != null) {
            val now = Instant.now()
            showAt = now
            val next = snapshot.departures.asSequence()
                .filter { UnifiedCommercialFreshness.isCurrent(it, now) }
                .mapNotNull { it.readAt?.plusSeconds(UnifiedCommercialFreshness.MAX_AGE_SECONDS) }
                .minOrNull() ?: break
            kotlinx.coroutines.delay(java.time.Duration.between(now, next).toMillis().coerceAtLeast(1))
        }
    }
    val currentDepartures = remember(snapshot, showAt) {
        snapshot?.departures.orEmpty().map { UnifiedCommercialFreshness.forDisplay(it, showAt) }
    }

    // The one order and the departure-time floor (main, 24 Dec). Computed here, above the LazyColumn: its item scope
    // is not a composable context, so a remember inside items() does not compile.
    val orderedDepartures = remember(currentDepartures, showAt, availableOnly, afterMinutes, sortMode) {
            UnifiedResultOrder.apply(
                rows = if (availableOnly) currentDepartures.filter {
                     UnifiedCommercialFreshness.isConfirmedAvailable(it, showAt)
                 } else currentDepartures,
                after = afterMinutes,
                mode = sortMode,
                keys = UnifiedResultOrder.Keys(
                    minutesOfDay = { d -> d.departure?.let { it.hour * 60 + it.minute } },
                    durationMinutes = { d -> d.durationMinutes },
                    fare = { d -> d.fareEgp },
                    operator = { d -> d.operatorNameAr },
                ),
            )
    }
    val submitted = request != null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = RafeeqSpacing.md,
            end = RafeeqSpacing.md,
            top = RafeeqSpacing.md,
            bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(
            RafeeqSpacing.md,
        ),
    ) {

        item(key = "unified-search-form") {
            UnifiedSearchForm(
                fromText = fromText,
                toText = toText,
                fromIsStop = fromIsStop,
                toIsStop = toIsStop,
                selectedDate = selectedDate,
                onFromChanged = {
                    clearSearch()
                    fromText = it
                },
                onToChanged = {
                    clearSearch()
                    toText = it
                },
                onFromKindChanged = {
                    clearSearch()
                    fromIsStop = it
                },
                onToKindChanged = {
                    clearSearch()
                    toIsStop = it
                },
                onSwap = {
                    clearSearch()

                    val oldFromText = fromText
                    val oldFromIsStop = fromIsStop

                    fromText = toText
                    fromIsStop = toIsStop

                    toText = oldFromText
                    toIsStop = oldFromIsStop
                },
                onDateClick = {
                    showDatePicker = true
                },
                onSearch = {
                    submitSearch()
                },
            )
            emptyFieldNotice?.let { notice ->
                Text(
                    notice,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.xs),
                    fontSize = RafeeqType.caption,
                    color = LocalRafeeq.current.danger,
                )
            }
        }

        item(key = "door-to-door-journey") {
            DoorToDoorJourney(selectedDate, orderedDepartures) { station ->
                clearSearch()
                fromText = station
                fromIsStop = true
            }
        }

        item(key = "local-access-legs") {
            LocalAccessLegs()
        }

        if (!submitted) {
            item(key = "unified-idle") {
                UnifiedIdleCard()
            }
        }

        if (
            submitted &&
            snapshot == null &&
            !collectionFailed
        ) {
            item(key = "unified-starting") {
                // Skeletons, not a bare spinner (22 Dec, the night's plan): the card that stood here was one 22dp
                // circle and a sentence, so on a slow connection the screen had no shape and read as a hang. This
                // is the same LoadingState every other list in the app already uses (services, schools, products,
                // offices), so the transport tab stops being the odd one out and the rows that are coming are
                // already drawn while each company answers.
                eg.rafeeq.app.ui.kit.LoadingState(unifiedTr("بنبدأ البحث عن الرحلات…"))
            }
        }

        if (snapshot != null) {

            item(key = "unified-results-heading") {
                UnifiedResultsHeading(
                    result = snapshot,
                    collectionFailed = collectionFailed,
                )
            }

            item(key = "unified-filters") {
                UnifiedFilterRow(
                    dateLabel = DateFormat.travelDay(selectedDate, LocalDate.now(CAIRO_ZONE)),
                    onDateClick = { showDatePicker = true },
                    afterMinutes = afterMinutes,
                    onAfterClick = { showTimePicker = true },
                    mode = sortMode,
                    availableOnly = availableOnly,
                    onAvailableClick = { availableOnly = !availableOnly },
                    onModeSelected = { sortMode = it },
                )
                if (sortMode == UnifiedResultOrder.Mode.Balanced) {
                    UnifiedMutedText(unifiedTr("التوازن بين السعر والمدة المعلنين بالتساوي؛ الرحلات ببيانات ناقصة في الآخر."))
                }
            }

            val comparison = eg.rafeeq.app.transit.unified.UnifiedModeCompare.of(orderedDepartures)
            if (comparison.isNotEmpty()) {
                item(key = "unified-mode-compare") { UnifiedModeCompareCard(comparison) }
            }

            /*
             * The engine supplies operator states separately from
             * departures. Render every state, in its supplied order,
             * as an independent row in this same LazyColumn.
             *
             * An unmatched or failed company never disappears just
             * because another company's departures are available.
             */
            items(
                items = snapshot.operators,
                key = { operator ->
                    "unified-operator:${operator.operatorId}"
                },
                contentType = { "unified-operator" },
            ) { operator ->
                UnifiedOperatorStateRow(
                    operator = operator,
                    onRetry = {
                        submitSearch()
                    },
                )
            }

            if (snapshot.hasDepartures) {

                item(key = "unified-departures-heading") {
                    Column(
                        verticalArrangement =
                            Arrangement.spacedBy(4.dp),
                    ) {
                        UnifiedHeading(
                            text = unifiedTr("الرحلات"),
                        )

                        UnifiedMutedText(
                            text = unifiedTr(
                                "المواعيد بتوقيت القاهرة. السعر والمقاعد ممكن يتغيّروا وقت الحجز.",
                            ),
                        )
                    }
                }
            }

            /*
             * The engine's list, ordered by the one rule in UnifiedResultOrder (main, 24 Dec) and filtered by the
             * departure-time floor the chip sets. That object replaced the copy inside UnifiedDepartures.kt, which
             * nothing called. Still no distinctBy, grouping, fare arithmetic, availability inference or source
             * lookup: the rows are the engine's rows, only their order and the time floor are the screen's.
             */
            items(
                items = orderedDepartures,
                key = { departure ->
                    "unified-trip:${departure.id}"
                },
                contentType = { "unified-departure" },
            ) { departure ->
                // Cards used to jump when a refresh reordered the list (21 Dec): the item itself now
                // animates to its new place, through the kit spec so reduced motion snaps.
                Box(
                    Modifier.animateItemPlacement(
                        animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE),
                    ),
                ) {
                    UnifiedDepartureCard(
                        departure = departure,
                        commercialExpired = departure.origin == DepartureOrigin.LIVE &&
                            !UnifiedCommercialFreshness.isCurrent(departure, showAt),
                    )
                }
            }

            if (snapshot.hasDepartures && orderedDepartures.isEmpty()) {
                item(key = "unified-filter-empty") {
                    RfCard {
                        if (availableOnly) {
                            UnifiedMutedText(unifiedTr("مفيش رحلات معروضة للبيع بالاختيارات دي"))
                            UnifiedMutedText(unifiedTr("التوافر غير مؤكد — مش معناه إن التذاكر نفدت"))
                            RfButtonSecondary(unifiedTr("الكل"), onClick = { availableOnly = false })
                        } else {
                            UnifiedMutedText(unifiedTr("مفيش رحلات بعد الوقت اللي اخترته."))
                        }
                        if (departAfter >= 0) RfButtonSecondary(unifiedTr("أي وقت"), onClick = { departAfter = -1 })
                    }
                }
            }

            if (
                snapshot.isComplete &&
                !snapshot.hasDepartures &&
                !collectionFailed
            ) {
                item(key = "unified-empty") {
                    UnifiedEmptyCard(
                        hasPartialCoverage =
                            snapshot.hasPartialCoverage,
                        onRetry = {
                            submitSearch()
                        },
                    )
                }
            }
        }

        if (collectionFailed) {
            item(key = "unified-collection-failure") {
                RfCard {
                    Column(
                        verticalArrangement =
                            Arrangement.spacedBy(
                                RafeeqSpacing.sm,
                            ),
                    ) {
                        Text(
                            text = unifiedTr(
                                "البحث ما اكتملش",
                            ),
                            color = p.warningTime,
                            fontSize = RafeeqType.title,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                            fontWeight = FontWeight.Bold,
                        )

                        UnifiedMutedText(
                            text = unifiedTr(
                                "حصلت مشكلة أثناء قراءة الرحلات. أي نتائج وصلت بالفعل لسه ظاهرة.",
                            ),
                        )

                        RfButtonSecondary(
                            text = unifiedTr("جرّب تاني"),
                            onClick = {
                                submitSearch()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = (afterMinutes ?: (8 * 60)) / 60,
            initialMinute = (afterMinutes ?: (8 * 60)) % 60,
            is24Hour = true,
        )
        // A picker is not a confirmation: the app's own panel, the same one the intercity board opens (main, 22 Dec).
        eg.rafeeq.app.ui.kit.RfPickerDialog(
            open = showTimePicker,
            title = unifiedTr("القيام بعد"),
            onDismiss = { showTimePicker = false },
            content = { TimePicker(state = timeState) },
            actions = {
                eg.rafeeq.app.ui.kit.RfTextAction(unifiedTr("اختار"), {
                    departAfter = timeState.hour * 60 + timeState.minute
                    showTimePicker = false
                })
                eg.rafeeq.app.ui.kit.RfTextAction(unifiedTr("أي وقت"), {
                    departAfter = -1
                    showTimePicker = false
                })
                eg.rafeeq.app.ui.kit.RfTextAction(unifiedTr("إلغاء"), { showTimePicker = false })
            },
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli(),

            selectableDates = object : SelectableDates {
                override fun isSelectableDate(
                    utcTimeMillis: Long,
                ): Boolean {
                    val day = Instant
                        .ofEpochMilli(utcTimeMillis)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()

                    return !day.isBefore(
                        LocalDate.now(CAIRO_ZONE),
                    )
                }
            },
        )

        DatePickerDialog(
            onDismissRequest = {
                showDatePicker = false
            },
            confirmButton = {
                RfTextAction(
                    unifiedTr("اختار"),
                    {
                        pickerState.selectedDateMillis
                            ?.let { millis ->
                                val day = Instant
                                    .ofEpochMilli(millis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()

                                if (day != selectedDate) {
                                    clearSearch()
                                    dateIso = day.toString()
                                }
                            }

                        showDatePicker = false
                    },
                    enabled = pickerState.selectedDateMillis != null,
                )
            },
            dismissButton = {
                RfTextAction(
                    unifiedTr("إلغاء"),
                    { showDatePicker = false },
                )
            },
        ) {
            ArabicDatePicker(
                state = pickerState,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Search form
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun UnifiedSearchForm(
    fromText: String,
    toText: String,
    fromIsStop: Boolean,
    toIsStop: Boolean,
    selectedDate: LocalDate,
    onFromChanged: (String) -> Unit,
    onToChanged: (String) -> Unit,
    onFromKindChanged: (Boolean) -> Unit,
    onToKindChanged: (Boolean) -> Unit,
    onSwap: () -> Unit,
    onDateClick: () -> Unit,
    onSearch: () -> Unit,
) {
    val p = LocalRafeeq.current

    val hasBothInputs =
        fromText.isNotBlank() && toText.isNotBlank()

    RfCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(
                RafeeqSpacing.sm,
            ),
        ) {

            // Rafeeq's existing Nile header treatment.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                    .background(p.nile)
                    .padding(
                        horizontal = RafeeqSpacing.md,
                        vertical = RafeeqSpacing.md,
                    ),
            ) {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = unifiedTr("من مكان لمكان"),
                        color = p.paper,
                        fontSize = RafeeqType.heading,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.heading),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics {
                            heading()
                        },
                    )

                    Text(
                        text = unifiedTr(
                            "القطارات وأتوبيسات السفر في بحث واحد.",
                        ),
                        color = p.paper,
                        fontSize = RafeeqType.label,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                    )
                }
            }

            UnifiedPlaceField(
                label = unifiedTr("منين؟"),
                text = fromText,
                isStop = fromIsStop,
                onTextChanged = onFromChanged,
                onKindChanged = onFromKindChanged,
                onPick = { picked -> onFromChanged(picked); if (toText.isNotBlank()) onSearch() },
                imeAction = androidx.compose.ui.text.input.ImeAction.Next,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.sm,
                ),
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = p.dividerLine,
                )

                TransitSwapButton(
                    unifiedTr("بدّل القيام والوصول"),
                    // Nothing to swap while both fields are empty (Gemini's 48-shot review, item 12): a lit round
                    // button over two empty fields promises an action that does nothing.
                    // Both fields, not either (main, 25 Dec): with one side empty there is nothing to swap, and a
                    // lit round button over an empty field promises an action that does nothing.
                    enabled = fromText.isNotBlank() && toText.isNotBlank(),
                ) {
                    onSwap()
                }

                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = p.dividerLine,
                )
            }

            UnifiedPlaceField(
                label = unifiedTr("رايح فين؟"),
                text = toText,
                isStop = toIsStop,
                onTextChanged = onToChanged,
                onKindChanged = onToKindChanged,
                onPick = { picked -> onToChanged(picked); if (fromText.isNotBlank()) onSearch() },
                imeAction = androidx.compose.ui.text.input.ImeAction.Search,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                    .background(p.actionSoft)
                    .border(
                        width = 1.dp,
                        color = p.dividerLine,
                        shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card),
                    )
                    .clickable(
                        role = Role.Button,
                        onClick = onDateClick,
                    )
                    .padding(
                        horizontal = RafeeqSpacing.md,
                        vertical = RafeeqSpacing.sm,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.sm,
                ),
            ) {
                Text(
                    text = unifiedTr("يوم السفر"),
                    color = p.mutedText,
                    fontSize = RafeeqType.label,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                )

                Text(
                    text = DateFormat.travelDay(
                        selectedDate,
                        LocalDate.now(CAIRO_ZONE),
                    ),
                    color = p.actionSoftText,
                    fontWeight = FontWeight.Bold,
                    fontSize = eg.rafeeq.app.ui.theme.RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(15.sp),
                    modifier = Modifier.weight(1f),
                )

                Icon(
                    painter = painterResource(
                        R.drawable.rf_chevron_down,
                    ),
                    contentDescription = null,
                    tint = p.brandText,
                    modifier = Modifier.size(16.dp),
                )
            }

            if (!hasBothInputs) {
                UnifiedMutedText(
                    text = unifiedTr(
                        "اكتب مكان القيام والوصول عشان نعرض الرحلات.",
                    ),
                )
            }

            /*
             * A pending search never disables this form.
             * Another submission replaces the active collection.
             */
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                    .background(
                        if (hasBothInputs) {
                            p.brand
                        } else {
                            p.actionSoft
                        },
                    )
                    .then(
                        if (hasBothInputs) {
                            Modifier
                        } else {
                            Modifier.border(
                                width = 1.dp,
                                color = p.dividerLine,
                                shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card),
                            )
                        },
                    )
                    .clickable(
                        enabled = hasBothInputs,
                        role = Role.Button,
                        onClick = onSearch,
                    )
                    .padding(
                        horizontal = RafeeqSpacing.md,
                        vertical = RafeeqSpacing.sm,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = unifiedTr("اعرض الرحلات"),
                    color = if (hasBothInputs) {
                        Color.White
                    } else {
                        p.mutedText
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                )
            }
        }
    }
}

@Composable
private fun UnifiedPlaceField(
    label: String,
    text: String,
    isStop: Boolean,
    onTextChanged: (String) -> Unit,
    onKindChanged: (Boolean) -> Unit,
    onPick: ((String) -> Unit)? = null,
    imeAction: androidx.compose.ui.text.input.ImeAction = androidx.compose.ui.text.input.ImeAction.Done,
) {
    val p = LocalRafeeq.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(
            RafeeqSpacing.xs,
        ),
    ) {
        // The kit's field, not a raw OutlinedTextField (main, 22 Dec): the unified search is the screen that gets
        // RfField first, so its radius, label and placeholder come from one place instead of being retyped here.
        eg.rafeeq.app.ui.kit.RfField(
            value = text,
            onValueChange = onTextChanged,
            modifier = Modifier.fillMaxWidth(),
            label = label,
            placeholder = if (isStop) unifiedTr("اسم المحطة") else unifiedTr("اسم المدينة"),
            singleLine = true,
            // «منين؟» sends the person to «رايح فين؟» and «رايح فين؟» runs the search (Gemini's 48-shot review,
            // item 5): both fields used to say «تم», which closed the keyboard on a form that was not finished.
            // autoCorrect off (Gemini's 48-shot review, item 5): the field takes station and city names, and the
            // keyboard was correcting «Shobra» to «Shoves». The parameter is `autoCorrect` because this project
            // sits on compose-bom 2024.06.00 (Foundation 1.6.8), where `autoCorrectEnabled` does not exist yet.
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                imeAction = imeAction,
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                autoCorrect = false,
            ),
        )

        // Suggestions come from the bundled station catalogue and nowhere else (main, 24 Dec): two letters
        // minimum, six at most, names that begin with the typed letters first. Nothing is remembered or sent
        // anywhere, and an empty result hides the list instead of saying «no results» above the keyboard.
        if (isStop) {
            val suggestions = eg.rafeeq.trains.EnrStations.suggest(text)
            if (suggestions.isNotEmpty()) {
                RfCard {
                    Column(Modifier.fillMaxWidth()) {
                        suggestions.forEach { station ->
                            Text(
                                station.ar,
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) {
                                        if (onPick != null) onPick(station.ar) else onTextChanged(station.ar)
                                    }
                                    .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                color = p.onCardText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                RafeeqSpacing.sm,
            ),
        ) {
            RfChip(
                text = unifiedTr("المدينة كلها"),
                selected = !isStop,
                onClick = {
                    onKindChanged(false)
                },
            )

            RfChip(
                text = unifiedTr("محطة محددة"),
                selected = isStop,
                onClick = {
                    onKindChanged(true)
                },
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Initial and search-level states
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun UnifiedIdleCard() {
    RfCard {
        Column(
            verticalArrangement = Arrangement.spacedBy(
                RafeeqSpacing.sm,
            ),
        ) {
            UnifiedHeading(
                text = unifiedTr("اختار رحلتك"),
            )

            UnifiedMutedText(
                text = unifiedTr(
                    "اكتب المدينة لو عايز تشوف محطاتها المتاحة، أو اختار محطة محددة لو عارف هتركب منين.",
                ),
            )

            UnifiedMutedText(
                text = unifiedTr(
                    "كل شركة هتظهر بنتيجتها، ولو مقدرناش نطابق محطة هنقولك السبب.",
                ),
            )
        }
    }
}

@Composable
private fun UnifiedResultsHeading(
    result: UnifiedSearchResult,
    collectionFailed: Boolean,
) {
    val p = LocalRafeeq.current
    val query = result.query

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(
            RafeeqSpacing.xs,
        ),
    ) {
        Text(
            text = "${query.from.name} ${routeArrow()} ${query.to.name}",
            fontSize = RafeeqType.heading,
            lineHeight = RafeeqType.lineHeight(RafeeqType.heading),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics {
                heading()
            },
        )

        UnifiedMutedText(
            text = DateFormat.travelDay(
                query.date,
                LocalDate.now(CAIRO_ZONE),
            ),
        )

        if (result.isLoading && !collectionFailed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.sm,
                ),
            ) {
                eg.rafeeq.app.ui.kit.RfSpinner(size = 16, color = p.calmCardAccent)

                Text(
                    text = unifiedTr(
                        "الرحلات بتظهر أول ما كل شركة ترد.",
                    ),
                    fontSize = RafeeqType.label,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                    color = p.calmCardAccent,
                    modifier = Modifier.weight(1f),
                )
            }
        } else if (result.hasPartialCoverage) {
            Text(
                text = unifiedTr(
                    "النتائج مش كاملة — راجع حالة كل جهة تحت.",
                ),
                color = p.warningTime,
                fontSize = RafeeqType.label,
                lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun UnifiedEmptyCard(
    hasPartialCoverage: Boolean,
    onRetry: () -> Unit,
) {
    RfCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(
                RafeeqSpacing.md,
            ),
        ) {
            UnifiedHeading(
                text = if (hasPartialCoverage) {
                    unifiedTr("مقدرناش نأكد رحلة دلوقتي")
                } else {
                    unifiedTr("مفيش رحلات ظهرت للبحث ده")
                },
            )

            UnifiedMutedText(
                text = if (hasPartialCoverage) {
                    unifiedTr(
                        "في جهات مقدرناش نجيب نتيجتها. ده مش معناه إن مفيش مواصلات بين المكانين.",
                    )
                } else {
                    unifiedTr(
                        "جرّب يوم تاني أو اختار مدينة بدل محطة محددة. عدم ظهور رحلات مش تأكيد إن الخط موقوف.",
                    )
                },
            )

            RfButtonSecondary(
                text = unifiedTr("جرّب البحث تاني"),
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Operator states
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedOperatorStateRow(
    operator: UnifiedOperatorResult,
    onRetry: () -> Unit,
) {
    val p = LocalRafeeq.current

    val statusLabel = when (operator.status) {
        UnifiedOperatorStatus.LOADING ->
            unifiedTr("جارٍ البحث")

        UnifiedOperatorStatus.RESULTS ->
            unifiedTr("وصلت الرحلات")

        UnifiedOperatorStatus.EMPTY ->
            unifiedTr("مفيش رحلات في الرد")

        UnifiedOperatorStatus.UNMATCHED ->
            unifiedTr("المحطة مش مؤكدة")

        UnifiedOperatorStatus.PARTIAL ->
            unifiedTr("نتيجة جزئية")

        UnifiedOperatorStatus.FAILED ->
            unifiedTr("تعذّر البحث")

        UnifiedOperatorStatus.TIMED_OUT ->
            unifiedTr("ما ردّتش في الوقت المتاح")
    }

    val statusColor = when (operator.status) {
        UnifiedOperatorStatus.LOADING ->
            p.calmCardAccent

        UnifiedOperatorStatus.RESULTS ->
            p.calmCardAccent

        UnifiedOperatorStatus.EMPTY ->
            p.mutedText

        UnifiedOperatorStatus.UNMATCHED,
        UnifiedOperatorStatus.PARTIAL,
        UnifiedOperatorStatus.FAILED,
        UnifiedOperatorStatus.TIMED_OUT ->
            p.warningTime
    }

    RfCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(
                RafeeqSpacing.sm,
            ),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.sm,
                ),
                verticalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.xs,
                ),
            ) {
                Text(
                    text = operator.operatorNameAr,
                    fontSize = eg.rafeeq.app.ui.theme.RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(15.sp),
                    fontWeight = FontWeight.Bold,
                )

                Row(
                    verticalAlignment =
                        Alignment.CenterVertically,
                    horizontalArrangement =
                        Arrangement.spacedBy(6.dp),
                ) {
                    if (
                        operator.status ==
                        UnifiedOperatorStatus.LOADING
                    ) {
                        eg.rafeeq.app.ui.kit.RfSpinner(size = 15, color = statusColor)
                    }

                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = RafeeqType.label,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            /*
             * These are the engine's explanations, verbatim.
             * Do not replace a matching refusal with "no service".
             */
            operator.issues.forEach { issue ->
                Text(
                    text = issue.messageAr,
                    color = p.warningTime,
                    fontSize = RafeeqType.label,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                )
            }

            operator.emptyMessageAr?.let { message ->
                UnifiedMutedText(
                    text = message,
                )
            }

            when (operator.status) {
                UnifiedOperatorStatus.FAILED,
                UnifiedOperatorStatus.TIMED_OUT,
                UnifiedOperatorStatus.PARTIAL -> {
                    /*
                     * The engine provides a whole-search entry point.
                     * The label makes clear that this retries the search,
                     * not a nonexistent per-operator endpoint.
                     */
                    RfTextAction(
                        unifiedTr("جرّب البحث كله تاني"),
                        onRetry,
                    )
                }

                UnifiedOperatorStatus.LOADING,
                UnifiedOperatorStatus.RESULTS,
                UnifiedOperatorStatus.EMPTY,
                UnifiedOperatorStatus.UNMATCHED -> Unit
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Departure cards
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnifiedDepartureCard(
    departure: UnifiedDeparture,
    commercialExpired: Boolean,
) {
    val p = LocalRafeeq.current
    val uri = LocalUriHandler.current

    var bookingFailed by remember(departure.id) {
        mutableStateOf(false)
    }

    val booking = departure.booking

    fun openBooking() {
        bookingFailed = false

        runCatching {
            runCatching { uri.openUri(booking.url) }
        }.onFailure {
            bookingFailed = true
        }
    }

    // «الأفق» (30 Dec): a departure is a ticket - who runs it on the stub, the times and the fare under the tear.
    eg.rafeeq.app.ui.kit.HorizonTicket(header = {

            // Operator, mode and source-provided trip identification.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.sm,
                ),
                verticalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.xs,
                ),
            ) {
                UnifiedOperatorBadge(
                    text = departure.operatorNameAr,
                )

                UnifiedModePill(
                    text = when (departure.mode) {
                        UnifiedMode.TRAIN ->
                            unifiedTr("قطار")

                        UnifiedMode.BUS ->
                            unifiedTr("أتوبيس سفر")
                    },
                )

                when (val payload = departure.payload) {
                    is UnifiedTripPayload.Rail -> {
                        UnifiedModePill(
                            text = unifiedTr("قطار") +
                                " " +
                                ltr(payload.train.number),
                        )

                        payload.train.typeAr?.let { type ->
                            UnifiedModePill(
                                text = type,
                            )
                        }
                    }

                    is UnifiedTripPayload.Coach -> {
                        payload.trip.className?.let { name ->
                            UnifiedModePill(
                                text = name,
                            )
                        }
                    }
                }
            }
    }) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(
                RafeeqSpacing.md,
            ),
        ) {

            // Times are the visual anchor, as on Rafeeq's bus board.
            UnifiedDepartureTimes(
                departure = departure.departure,
                arrival = departure.arrival,
                icon = if (departure.mode == UnifiedMode.BUS) eg.rafeeq.app.R.drawable.rf_transport_bus else eg.rafeeq.app.R.drawable.rf_transport_train,
                durationMinutes = departure.durationMinutes,
            )

            // Actual boarding and alighting names returned by the engine.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.sm,
                ),
            ) {
                Text(
                    text = departure.fromName,
                    fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )

                Text(
                    text = routeArrow(),
                    color = p.mutedText,
                    fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                )

                Text(
                    text = departure.toName,
                    fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.sm,
                ),
                verticalArrangement = Arrangement.spacedBy(
                    RafeeqSpacing.xs,
                ),
            ) {
                // The duration rides the rail between the two times now; only its absence is said here.
                if (departure.durationMinutes == null) UnifiedMutedText(
                    text = unifiedTr("المدة غير متاحة"),
                )

                // No timetable pill here (P3, 22 Dec): the muted line under the
                // fare row already says the time comes from the timetable and
                // that price/availability are confirmed on the official booking
                // page — the pill repeated the first half of that sentence as a
                // badge on the same card.
            }

            /*
             * No fare is displayed when fareEgp is null.
             * No seat number is displayed unless the engine supplied
             * UnifiedSeats.Count.
             */
            if (
                departure.fareEgp != null ||
                departure.seats != UnifiedSeats.Unknown ||
                (departure.origin == DepartureOrigin.LIVE && !commercialExpired)
            ) {
                HorizontalDivider(
                    color = p.dividerLine,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        RafeeqSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(
                        RafeeqSpacing.sm,
                    ),
                ) {
                    departure.fareEgp?.let { fare ->
                        UnifiedFare(
                            fareEgp = fare,
                            startingPrice =
                                departure.fareIsStartingPrice,
                        )
                    }

                    UnifiedSeatLabel(
                        seats = departure.seats,
                    )
                }
            }

            if (commercialExpired) {
                UnifiedMutedText(unifiedTr("آخر قراءة قديمة أو وقتها غير معروف. السعر والمقاعد لازم يتأكدوا من الحجز الرسمي."))
            } else if (
                departure.origin ==
                DepartureOrigin.TIMETABLE
            ) {
                UnifiedMutedText(
                    text = unifiedTr(
                        "الموعد موجود في الجدول. السعر والتوافر يتأكدوا من الحجز الرسمي.",
                    ),
                )
            }

            when (booking.kind) {
                UnifiedBooking.Kind.BOOK -> {
                    RfButton(
                        text = unifiedTr("احجز أونلاين ↗"),
                        onClick = {
                            openBooking()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                UnifiedBooking.Kind.CHECK_OFFICIAL -> {
                    RfButtonSecondary(
                        text = unifiedTr(
                            "راجع الحجز الرسمي ↗",
                        ),
                        onClick = {
                            openBooking()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (bookingFailed) {
                Text(
                    text = unifiedTr(
                        "مقدرناش نفتح موقع الحجز. جرّب تاني.",
                    ),
                    color = p.warningTime,
                    fontSize = RafeeqType.label,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.label),
                )
            }
        }
    }
}

@Composable
private fun UnifiedDepartureTimes(
    departure: LocalDateTime?,
    arrival: LocalDateTime?,
    icon: Int = eg.rafeeq.app.R.drawable.rf_transport_train,
    durationMinutes: Int? = null,
) {
    val p = LocalRafeeq.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            RafeeqSpacing.sm,
        ),
    ) {
        UnifiedTimeColumn(
            label = unifiedTr("قيام"),
            time = departure,
            modifier = Modifier.weight(1f),
        )

        eg.rafeeq.app.ui.kit.HorizonRail(
            icon = icon,
            caption = durationMinutes?.let { minutes ->
                TransitServicesChrome.tr("المدة: {minutes} دقيقة", mapOf("minutes" to ltr(minutes.toString())))
            },
            modifier = Modifier.weight(1.2f),
        )

        UnifiedTimeColumn(
            label = unifiedTr("وصول"),
            time = arrival,
            modifier = Modifier.weight(1f),
            end = true,
        )
    }

    /*
     * Present the actual arrival date instead of inferring how many
     * days the journey spans.
     */
    if (
        arrival != null &&
        departure != null &&
        arrival.toLocalDate() != departure.toLocalDate()
    ) {
        UnifiedNoticePill(
            text = TransitServicesChrome.tr(
                "الوصول يوم {date}",
                mapOf(
                    "date" to ltr(
                        arrival.format(
                            UnifiedArrivalDateFormat,
                        ),
                    ),
                ),
            ),
        )
    }
}

@Composable
private fun UnifiedTimeColumn(
    label: String,
    time: LocalDateTime?,
    modifier: Modifier = Modifier,
    end: Boolean = false,
) {
    val p = LocalRafeeq.current

    Column(
        modifier = modifier,
        horizontalAlignment = if (end) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            color = p.mutedText,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )

        if (time != null) {
            Text(
                text = ltr(
                    time.format(UnifiedClockFormat),
                ),
                fontSize = eg.rafeeq.app.ui.theme.RafeeqType.display,
                lineHeight = RafeeqType.lineHeight(28.sp),
                fontWeight = FontWeight.Bold,
            )
        } else {
            Text(
                text = unifiedTr("غير مذكور"),
                color = p.mutedText,
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun UnifiedFare(
    fareEgp: Double,
    startingPrice: Boolean,
) {
    val p = LocalRafeeq.current

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = if (startingPrice) {
                unifiedTr("السعر يبدأ من")
            } else {
                unifiedTr("السعر")
            },
            color = p.mutedText,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = ltr(
                    unifiedFareText(fareEgp),
                ),
                color = p.calmCardAccent,
                fontSize = RafeeqType.heading,
                lineHeight = RafeeqType.lineHeight(RafeeqType.heading),
                fontWeight = FontWeight.Bold,
            )

            Spacer(
                modifier = Modifier.width(5.dp),
            )

            Text(
                text = unifiedTr("ج.م"),
                color = p.calmCardAccent,
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun UnifiedSeatLabel(
    seats: UnifiedSeats,
) {
    val p = LocalRafeeq.current

    when (seats) {
        is UnifiedSeats.Count -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(p.actionSoft)
                    .padding(
                        horizontal = RafeeqSpacing.md,
                        vertical = RafeeqSpacing.sm,
                    ),
            ) {
                Text(
                    text = TransitServicesChrome.tr(
                        "المقاعد المتبقية: {count}",
                        mapOf(
                            "count" to ltr(
                                seats.remaining.toString(),
                            ),
                        ),
                    ),
                    color = p.actionSoftText,
                    fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        UnifiedSeats.AvailableWithoutCount -> {
            UnifiedModePill(
                text = unifiedTr("متاح بدون عدد معلن"),
            )
        }

        UnifiedSeats.SoldOut -> {
            UnifiedNoticePill(
                text = unifiedTr("نفدت المقاعد"),
            )
        }

        UnifiedSeats.CounterZero -> {
            UnifiedNoticePill(
                text = unifiedTr(
                    "العداد رجع صفر — اتأكد في الحجز",
                ),
            )
        }

        UnifiedSeats.Unknown -> {
            // Unknown is neither zero nor sold out. Do not imply inventory was omitted by the UI.
            UnifiedNoticePill(text = unifiedTr("التوافر غير مؤكد"))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared visual elements
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun UnifiedOperatorBadge(
    text: String,
) {
    val p = LocalRafeeq.current

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(p.statusBadgeFill)
            .border(
                width = 1.dp,
                color = p.statusBadgeBorder,
                shape = RoundedCornerShape(999.dp),
            )
            .padding(
                horizontal = RafeeqSpacing.md,
                vertical = 6.dp,
            ),
    ) {
        Text(
            text = text,
            color = p.statusBadgeText,
            fontSize = RafeeqType.label,
            lineHeight = RafeeqType.lineHeight(RafeeqType.label),
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun UnifiedModePill(
    text: String,
) {
    val p = LocalRafeeq.current

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(p.actionSoft)
            .padding(
                horizontal = RafeeqSpacing.md,
                vertical = 6.dp,
            ),
    ) {
        Text(
            text = text,
            color = p.calmCardAccent,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun UnifiedNoticePill(
    text: String,
) {
    val p = LocalRafeeq.current

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(RafeeqRadius.control))
            .background(p.goldSurface)
            .padding(
                horizontal = RafeeqSpacing.md,
                vertical = RafeeqSpacing.sm,
            ),
    ) {
        Text(
            text = text,
            color = p.goldText,
            fontSize = RafeeqType.label,
            lineHeight = RafeeqType.lineHeight(RafeeqType.label),
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun UnifiedHeading(
    text: String,
) {
    Text(
        text = text,
        fontSize = eg.rafeeq.app.ui.theme.RafeeqType.title,
        lineHeight = RafeeqType.lineHeight(17.sp),
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics {
            heading()
        },
    )
}

@Composable
private fun UnifiedMutedText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val p = LocalRafeeq.current

    Text(
        text = text,
        color = p.mutedText,
        fontSize = RafeeqType.label,
        lineHeight = RafeeqType.lineHeight(RafeeqType.label),
        modifier = modifier,
    )
}

@Composable
private fun UnifiedModeCompareCard(lines: List<eg.rafeeq.app.transit.unified.UnifiedModeCompare.Line>) {
    RfCard {
        UnifiedHeading(unifiedTr("قطر ولا أتوبيس؟"))
        lines.forEach { line ->
            val name = if (line.mode == eg.rafeeq.app.transit.unified.UnifiedMode.TRAIN) unifiedTr("القطر") else unifiedTr("الأتوبيس")
            val fare = line.fromFare?.let {
                TransitServicesChrome.tr("من {fare} ج.م", mapOf("fare" to java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString()))
            } ?: unifiedTr("السعر مش معلن")
            val time = line.shortestMinutes?.let {
                TransitServicesChrome.tr("أسرع رحلة {h} س {m} د", mapOf("h" to it / 60, "m" to it % 60))
            } ?: unifiedTr("المدة مش معلنة")
            Column {
                Text(name, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = LocalRafeeq.current.brandText)
                UnifiedMutedText("$fare · $time")
            }
        }
    }
}

/**
 * The three chips above the results (main, 24 Dec): the travel day, the departure-time floor, and the one order the
 * list is sorted by. They control the trips list and nothing else - the eight section tiles are not filters.
 *
 * The date is display, not a second picker: the value comes from the screen's own date and the chip opens the picker
 * the screen already has. The fourth option is explicitly a price/duration tradeoff, not a claim of universally best.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedFilterRow(
    dateLabel: String,
    onDateClick: () -> Unit,
    afterMinutes: Int?,
    onAfterClick: () -> Unit,
    mode: UnifiedResultOrder.Mode,
    availableOnly: Boolean,
    onAvailableClick: () -> Unit,
    onModeSelected: (UnifiedResultOrder.Mode) -> Unit,
) {
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    fun label(value: UnifiedResultOrder.Mode) = when (value) {
        UnifiedResultOrder.Mode.Fastest -> unifiedTr("الترتيب: الأسرع")
        UnifiedResultOrder.Mode.Cheapest -> unifiedTr("الترتيب: الأرخص")
        UnifiedResultOrder.Mode.Nearest -> unifiedTr("الترتيب: الأقرب في المغادرة")
        UnifiedResultOrder.Mode.Balanced -> unifiedTr("الترتيب: توازن السعر والمدة")
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            eg.rafeeq.app.ui.kit.RfFilterValue(text = dateLabel, onClick = onDateClick)
            eg.rafeeq.app.ui.kit.RfFilterValue(
                text = eg.rafeeq.app.transit.DepartAfterText.label(afterMinutes) {
                    UnifiedResultOrder.clockLabel(it)
                },
                onClick = onAfterClick,
            )
            eg.rafeeq.app.ui.kit.RfFilterValue(text = label(mode), onClick = { sortOpen = !sortOpen })
            RfChip(text = unifiedTr("المتاح بس"), selected = availableOnly, onClick = onAvailableClick)
        }
        if (sortOpen) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UnifiedResultOrder.Mode.values().forEach { option ->
                    RfChip(label(option), selected = option == mode, onClick = {
                        onModeSelected(option)
                        sortOpen = false
                    })
                }
            }
        }
    }
}
