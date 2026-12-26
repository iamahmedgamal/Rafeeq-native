package eg.rafeeq.trains

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Trains ViewModel — owns the search (one route + one day for the whole tab,
 * ported from the React trains tab: before the React fix, the day board and the
 * catalogue search each had their own pickers and two answers on one screen
 * could be about two different journeys) and the [TrainsUiState] machine.
 *
 * State rules:
 * - Loading → Live | Empty | Failed. Failed keeps the last good board when one
 *   exists (shown under the error, with the date-free "نسخة محفوظة" chip).
 * - Seat checks are per-train, on tap only, never on mount and never on a
 *   timer: a count nobody asked for is a count that is already old.
 * - No source line or source date is ever put into a UI state: provenance
 *   travels in the models for the Sources tab only (Ahmed's rule).
 * - Availability states (Instinct, 2026-12-09, applied as-is): seat checks
 *   return Available / SoldOut / Uncertain as distinct states — a train
 *   missing from the ENR answer is Uncertain ([SeatAvailability.NotFound]),
 *   never sold out; only a returned count of 0 is sold out. No live GPS and
 *   no GTFS-Realtime exist on ENR's side either, so there is no map and no
 *   vehicle location anywhere in this tab; tracking is the rider's own phone
 *   GPS only (see [followTrip]). Intercity-bus availability is wired at the
 *   repository / API seam. Intercity-bus availability is live direct from the
 *   operators now (GoBus / HighJet / SuperJet / BlueBus, no relay — solved
 *   2026-12-10); White Bus has no API and the public-sector companies are a
 *   handoff.
 * - The default route is Cairo → Alexandria, today — the same default the
 *   React tab opens on.
 */
class TrainsViewModel(
    private val repository: TrainsRepository,
    private val crowdReports: CrowdReportStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow<TrainsUiState>(TrainsUiState.Idle)
    val uiState: StateFlow<TrainsUiState> = _uiState.asStateFlow()

    private val _from = MutableStateFlow(EnrStations.findById("606534187276566625")) // القاهرة
    val from: StateFlow<EnrStation?> = _from.asStateFlow()

    private val _to = MutableStateFlow(EnrStations.findById("606535384603557938")) // الإسكندرية
    val to: StateFlow<EnrStation?> = _to.asStateFlow()

    /**
     * The day the tab opens on. Same-day sales close in the evening (the live read of 19 Dec came back empty after
     * Maghrib), so from 19:00 the tab opens on tomorrow and says why — a tab that opens on a day whose sale has
     * closed shows an empty list and reads as broken. Any date the person picks still wins.
     */
    private val _date = MutableStateFlow(defaultTravelDate())
    val date: StateFlow<LocalDate> = _date.asStateFlow()

    /** Class filter chips: only the classes THIS answer actually carries. */
    private val _classesPresent = MutableStateFlow<List<String>>(emptyList())
    val classesPresent: StateFlow<List<String>> = _classesPresent.asStateFlow()

    private val _selectedClass = MutableStateFlow("")
    val selectedClass: StateFlow<String> = _selectedClass.asStateFlow()

    private val _availableOnly = MutableStateFlow(false)
    val availableOnly: StateFlow<Boolean> = _availableOnly.asStateFlow()

    /** Per-train seat check, keyed "$number|$departIso". One open at a time. */
    private val _seatChecks = MutableStateFlow<Map<String, SeatAvailability>>(emptyMap())
    val seatChecks: StateFlow<Map<String, SeatAvailability>> = _seatChecks.asStateFlow()

    private val _seatCheckBusy = MutableStateFlow<Set<String>>(emptySet())
    val seatCheckBusy: StateFlow<Set<String>> = _seatCheckBusy.asStateFlow()

    /** Per-train stop lists, keyed "$number|$departIso". Loaded on tap only. */
    private val _stops = MutableStateFlow<Map<String, List<TrainStop>?>>(emptyMap())
    val stops: StateFlow<Map<String, List<TrainStop>?>> = _stops.asStateFlow()
    private val _stopsBusy = MutableStateFlow<Set<String>>(emptySet())
    val stopsBusy: StateFlow<Set<String>> = _stopsBusy.asStateFlow()

    /** Confirmed crowd reports per train, keyed "$number|$date". */
    private val _crowd = MutableStateFlow<Map<String, List<CrowdReport>>>(emptyMap())
    val crowd: StateFlow<Map<String, List<CrowdReport>>> = _crowd.asStateFlow()

    fun setRoute(from: EnrStation?, to: EnrStation?, date: LocalDate) {
        _from.value = from
        _to.value = to
        _date.value = date
        _selectedClass.value = ""
        _classesPresent.value = emptyList()
        loadBoard()
    }

    /**
     * Fills the route without searching (item 6): tapping a recent trip puts the two stations and the day back in
     * the search card and stops there - the person presses «اعرض القطارات» when they mean it. [setRoute] loads.
     */
    fun fillRoute(from: EnrStation?, to: EnrStation?, date: LocalDate) {
        invalidateJourneyReads()
        _from.value = from
        _to.value = to
        _date.value = date
        _selectedClass.value = ""
        _classesPresent.value = emptyList()
        _uiState.value = TrainsUiState.Idle
    }

    fun swapStations() {
        val f = _from.value
        _from.value = _to.value
        _to.value = f
        // Swapping is a new search, so the per-search state goes with it (build review, 25 Dec): setRoute has always
        // cleared these three and this path did not, so a class filter, the seat ticks and the stop lists of the
        // previous direction survived into the new one.
        _selectedClass.value = ""
        _classesPresent.value = emptyList()
        loadBoard()
    }

    fun setClassFilter(code: String) {
        _selectedClass.value = code
    }

    fun setAvailableOnly(value: Boolean) {
        _availableOnly.value = value
    }

    /** The board request in flight, if any: a newer route or date must not be overwritten by an older answer. */
    private var boardJob: kotlinx.coroutines.Job? = null
    private val journeyReads = TrainJourneyReadGuard()

    private fun invalidateJourneyReads(): Long {
        val token = journeyReads.invalidate()
        boardJob?.cancel()
        _seatChecks.value = emptyMap()
        _seatCheckBusy.value = emptySet()
        _stops.value = emptyMap()
        _stopsBusy.value = emptySet()
        return token
    }

    private fun isCurrentTrain(train: Train): Boolean =
        train.from.id == _from.value?.id && train.to.id == _to.value?.id && train.date == _date.value

    fun loadBoard() {
        val token = invalidateJourneyReads()
        val from = _from.value
        val to = _to.value
        val date = _date.value
        if (from == null || to == null || from.id == to.id) {
            _uiState.value = TrainsUiState.Idle
            return
        }
        _uiState.value = TrainsUiState.Loading
        boardJob = viewModelScope.launch {
            val state = repository.dayBoard(from, to, date)
            if (!journeyReads.accepts(token)) return@launch
            if (state is TrainsUiState.Live) {
                _classesPresent.value = state.board.onSale
                    .flatMap { it.classes.map { c -> c.code } }
                    .distinct()
                    .sortedWith(
                        compareBy(
                            { EnrStations.CLASS_ORDER.indexOf(it).takeIf { i -> i >= 0 } ?: EnrStations.CLASS_ORDER.size },
                            { it },
                        ),
                    )
            }
            _uiState.value = state
        }
    }

    /**
     * "Check seats now" for one train card. Asks the live API once; never
     * cached. A [SeatAvailability.NotFound] answer is Uncertain ("غير مؤكد"),
     * never sold out — «نفدت» needs ENR's own noSeats flag; a zero count alone is «العداد رجع صفر»
     * (rendered distinctly in TrainsScreens.kt).
     */
    fun checkSeats(train: Train) {
        val key = trainRequestKey(train)
        if (!isCurrentTrain(train) || _seatCheckBusy.value.contains(key)) return
        val token = journeyReads.snapshot()
        _seatCheckBusy.value = _seatCheckBusy.value + key
        viewModelScope.launch {
            try {
                val answer = repository.seatAvailability(train.from, train.to, train.number, train.date)
                if (journeyReads.accepts(token)) _seatChecks.value = _seatChecks.value + (key to answer)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (journeyReads.accepts(token))
                    _seatChecks.value = _seatChecks.value + (key to SeatAvailability.Unknown(java.time.Instant.now(), "request failed"))
            } finally {
                if (journeyReads.accepts(token)) _seatCheckBusy.value = _seatCheckBusy.value - key
            }
        }
    }

    /** "Stations & times" for one train card. Timetable match, unique-match-only. */
    fun loadStops(train: Train) {
        val key = trainRequestKey(train)
        if (!isCurrentTrain(train) || _stopsBusy.value.contains(key) || !_stops.value[key].isNullOrEmpty()) return
        val token = journeyReads.snapshot()
        _stopsBusy.value = _stopsBusy.value + key
        viewModelScope.launch {
            try {
                val answer = repository.trainStops(train)
                if (journeyReads.accepts(token)) _stops.value = _stops.value + (key to answer)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (journeyReads.accepts(token)) _stops.value = _stops.value + (key to null)
            } finally {
                if (journeyReads.accepts(token)) _stopsBusy.value = _stopsBusy.value - key
            }
        }
    }

    fun loadCrowd(train: Train) {
        val key = "${train.number}|${train.date}"
        if (_crowd.value.containsKey(key)) return
        viewModelScope.launch {
            _crowd.value = _crowd.value + (key to crowdReports.confirmedFor(train.number, train.date.toString()))
        }
    }

    /** Follow this trip: log it, GPS tracking + an exact-time reminder. Both are opt-in, per trip. */
    fun followTrip(train: Train, context: android.content.Context) {
        viewModelScope.launch {
            repository.setFollowedTrip(SavedRoute(train.from, train.to))
            repository.saveRoute(SavedRoute(train.from, train.to))
            // The trip log is what the weekly summary reads: a followed trip is
            // logged here, and GPS arrival at the destination (TrainTrackingService)
            // upserts the same entry instead of counting it twice.
            runCatching { repository.logTrip(train) }
            val departMs = runCatching {
                java.time.OffsetDateTime.parse(train.departIso).toInstant().toEpochMilli()
            }.getOrNull() ?: return@launch
            // Exact first: AlarmManager fires on time where the platform allows
            // it (SCHEDULE_EXACT_ALARM, already in the manifest). The WorkManager
            // nudge stays scheduled as the reboot safety net — exact alarms do
            // not survive a reboot, WorkManager one-time work does — and the
            // fired-guard in TrainsAutomations.kt makes sure only the first of
            // the two ever notifies. When the exact grant is missing, the
            // WorkManager nudge is the whole reminder (never a crash, never
            // a silent exact-alarm throw).
            runCatching { TrainsGraph.reminderScheduler(context).scheduleExactReminder(train, minutesBefore = 60) }
            TrainsAutomations.scheduleTripReminder(
                context, train.from, train.to, train.date, train.number, departMs, minutesBefore = 60,
            )
            // The tracking service is a foreground location service: it must
            // never start without fine location (its own header rule). No
            // permission means schedule view only — the reminder above still
            // fires, tracking simply never starts.
            val granted = context.checkSelfPermission(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (granted) TrainTrackingService.start(context, train)
        }
    }

    fun unfollowTrip(context: android.content.Context) {
        viewModelScope.launch { repository.setFollowedTrip(null) }
        TrainTrackingService.stop(context)
        // The reminder belongs to the followed trip: cancel the exact alarm and
        // the WorkManager nudge together, or the user keeps being reminded
        // about a trip they unfollowed. Never throws.
        runCatching { TrainsAutomations.cancelTripReminder(context) }
    }
}

/** 19:00 in Cairo: same-day rail sale has closed, so the tab opens on tomorrow. */
internal fun defaultTravelDate(now: java.time.ZonedDateTime = java.time.ZonedDateTime.now(CAIRO_ZONE)): java.time.LocalDate =
    if (now.hour >= 19) now.toLocalDate().plusDays(1) else now.toLocalDate()
