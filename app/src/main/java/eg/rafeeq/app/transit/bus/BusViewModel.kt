package eg.rafeeq.app.transit.bus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.rafeeq.trains.CAIRO_ZONE
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Bus board ViewModel — owns the search (company filter + one unified
 * route + one day for the whole board) and the board state machine.
 *
 * All-companies search (Ahmed 2026-12-11): the company filter defaults
 * to «الكل». Places from every live operator are merged into unified
 * picker entries by normalised name ([mergeBusPlaces]); a search asks
 * each selected company about its OWN places for the route
 * ([busPlacePairs]) through the unchanged [BusRepository] seam, and the
 * answers come back grouped and labelled by company. A company with no
 * matching place is reported as exactly that — never as no-service,
 * never silently dropped. Handoff companies keep their honest cards;
 * in «الكل» they are listed under the live results.
 *
 * State rules (unchanged from the single-operator board):
 * - Places load on mount: station lists are the pickers' content.
 *   They are reference lists, not counts.
 * - The board loads ONLY when the user asks ("اعرض الرحلات"): no
 *   auto-load with an invented default route, no polling, no timer.
 * - Seat maps are per-trip, on tap only, never cached.
 * - A handoff operator never hits the network.
 * - No source line or source date is ever put into a UI state:
 *   provenance travels in the repository for the Sources tab only.
 * - Availability: 0 = sold out; missing = uncertain; SuperJet
 *   "available" carries no count, ever.
 */
class BusViewModel(
    private val repository: BusRepository,
) : ViewModel() {

    val operators: List<BusOperatorDescriptor> = BusOperators.ALL.map { it.descriptor }
    private val liveOperatorIds: List<String> = BusOperators.live().map { it.descriptor.id }

    /**
     * Every live company's own station list, as loaded for the pickers. Kept so a CITY pick can be expanded
     * to that company's stations inside the city (Muse, 2026-12-15) before the board says there are no trips.
     */
    private var placesByOperator: Map<String, List<BusPlace>> = emptyMap()

    /** Selected company filter; null = «الكل» (every live company, handoffs listed below). */
    private val _operatorFilter = MutableStateFlow<String?>(null)
    val operatorFilter: StateFlow<String?> = _operatorFilter.asStateFlow()

    sealed interface PlacesState {
        data object Idle : PlacesState
        data object Loading : PlacesState
        /**
         * Unified picker entries plus the live companies whose station list is missing, split by WHY it is
         * missing: [failedOperatorIds] never answered, [emptyOperatorIds] answered with no stations at all.
         * Both are named on screen — a company that returns an empty list is not a company with no stations,
         * and a picker that shows the rest as if it were everything is the one thing the owner ruled out.
         */
        data class Ready(
            val places: List<UnifiedBusPlace>,
            val failedOperatorIds: List<String>,
            val emptyOperatorIds: List<String> = emptyList(),
        ) : PlacesState
        data class Failed(val reasonAr: String) : PlacesState
    }

    private val _places = MutableStateFlow<PlacesState>(PlacesState.Idle)
    val places: StateFlow<PlacesState> = _places.asStateFlow()

    private val _from = MutableStateFlow<UnifiedBusPlace?>(null)
    val from: StateFlow<UnifiedBusPlace?> = _from.asStateFlow()

    private val _to = MutableStateFlow<UnifiedBusPlace?>(null)
    val to: StateFlow<UnifiedBusPlace?> = _to.asStateFlow()

    private val _date = MutableStateFlow(LocalDate.now(CAIRO_ZONE))
    val date: StateFlow<LocalDate> = _date.asStateFlow()

    /** One company's answer inside an all-companies (or single-company) search. */
    data class OperatorGroup(
        val operatorId: String,
        val nameAr: String,
        /** The merged board for this company; null exactly when [noMatch] is true. */
        val state: BusBoardState?,
        /** This company publishes no place under the chosen names — not "no service". */
        val noMatch: Boolean = false,
    )

    sealed interface BoardUiState {
        data object Idle : BoardUiState
        data object Loading : BoardUiState
        data class Results(val groups: List<OperatorGroup>) : BoardUiState
        /** A handoff company was picked in the filter: its card, straight from the descriptor. */
        data class Handoff(val descriptor: BusOperatorDescriptor, val reasonAr: String) : BoardUiState
    }

    private val _board = MutableStateFlow<BoardUiState>(BoardUiState.Idle)
    val board: StateFlow<BoardUiState> = _board.asStateFlow()

    /** Per-trip seat maps, keyed by trip id. One open at a time per trip. */
    private val _seatMaps = MutableStateFlow<Map<String, BusSeatMapResult>>(emptyMap())
    val seatMaps: StateFlow<Map<String, BusSeatMapResult>> = _seatMaps.asStateFlow()

    private val _seatMapBusy = MutableStateFlow<Set<String>>(emptySet())
    val seatMapBusy: StateFlow<Set<String>> = _seatMapBusy.asStateFlow()

    init {
        loadPlaces()
    }

    fun operatorNameAr(operatorId: String): String =
        operators.firstOrNull { it.id == operatorId }?.nameAr ?: operatorId

    fun selectOperatorFilter(id: String?) {
        if (id == _operatorFilter.value) return
        _operatorFilter.value = id
        _seatMaps.value = emptyMap()
        val descriptor = id?.let { BusOperators.byId(it)?.descriptor }
        _board.value = if (descriptor != null && descriptor.kind == BusOperatorKind.HANDOFF) {
            BoardUiState.Handoff(descriptor, descriptor.handoffReasonAr ?: "")
        } else {
            BoardUiState.Idle
        }
    }

    /** Loads every live company's station list once and merges them for the pickers. */
    fun loadPlaces() {
        viewModelScope.launch {
            _places.value = PlacesState.Loading
            val results = coroutineScope {
                liveOperatorIds.map { id -> async { id to repository.places(id) } }.awaitAll()
            }
            val split = partitionPlacesResults(results)
            val byOperator = split.byOperator
            _places.value = if (byOperator.isEmpty()) {
                PlacesState.Failed("قوائم المحطات ما اتحمّلتش — جرّب تاني.")
            } else {
                placesByOperator = byOperator
                PlacesState.Ready(mergeBusPlaces(byOperator), split.failed, split.empty)
            }
        }
    }

    /**
     * Picker options for one direction. In single-company mode only the
     * places that company serves; in «الكل» every merged entry. Direction
     * flags are respected per company, never assumed.
     */
    fun placeOptions(places: List<UnifiedBusPlace>, departure: Boolean): List<UnifiedBusPlace> {
        val filter = _operatorFilter.value
        return places.filter { place ->
            val serving = if (filter == null) place.byOperator.values.flatten()
            else place.placesFor(filter)
            serving.any { if (departure) it.sellsFrom else it.sellsTo }
        }
    }

    fun selectFrom(place: UnifiedBusPlace?) {
        _from.value = place
        if (_board.value is BoardUiState.Results) _board.value = BoardUiState.Idle
    }

    fun selectTo(place: UnifiedBusPlace?) {
        _to.value = place
        if (_board.value is BoardUiState.Results) _board.value = BoardUiState.Idle
    }

    fun swapPlaces() {
        val from = _from.value
        _from.value = _to.value
        _to.value = from
        if (_board.value is BoardUiState.Results) _board.value = BoardUiState.Idle
    }

    fun setDate(date: LocalDate) {
        _date.value = date
        if (_board.value is BoardUiState.Results) _board.value = BoardUiState.Idle
    }

    fun canSearch(): Boolean {
        val from = _from.value
        val to = _to.value
        return from != null && to != null && from.key != to.key
    }

    /**
     * One search across the selected companies. Each company is asked
     * about its own station pairs for the unified route (capped, see
     * [busPlacePairs]); answers merge per company and come back grouped
     * in BusOperators.ALL order. Companies run concurrently — the rider
     * asked once, so nobody waits on the slowest site serially.
     */
    fun loadBoard() {
        val from = _from.value ?: return
        val to = _to.value ?: return
        if (from.key == to.key) return
        val filter = _operatorFilter.value
        if (filter != null && BusOperators.byId(filter)?.descriptor?.kind == BusOperatorKind.HANDOFF) return
        val operatorIds = if (filter != null) listOf(filter) else liveOperatorIds
        val date = _date.value
        viewModelScope.launch {
            _board.value = BoardUiState.Loading
            val groups = coroutineScope {
                operatorIds.map { operatorId ->
                    async {
                        val pairs = busPlacePairs(from, to, operatorId).ifEmpty {
                            // A city pick carries no company station, so the company's own stations inside
                            // that city are tried before this company is reported as no-match (Muse, 2026-12-15).
                            BusStationExpansion.pairs(
                                from = from,
                                to = to,
                                operatorId = operatorId,
                                operatorPlaces = placesByOperator[operatorId].orEmpty(),
                            )
                        }
                        if (pairs.isEmpty()) {
                            OperatorGroup(operatorId, operatorNameAr(operatorId), state = null, noMatch = true)
                        } else {
                            val boards = pairs.map { (f, t) ->
                                async { repository.board(operatorId, f, t, date) }
                            }.awaitAll()
                            OperatorGroup(
                                operatorId,
                                operatorNameAr(operatorId),
                                state = mergeOperatorBoards(operatorId, boards),
                            )
                        }
                    }
                }.awaitAll()
            }
            _board.value = BoardUiState.Results(groups)
        }
    }

    /**
     * "خريطة المقاعد" for one GoBus trip card. Asks the live API once;
     * never cached. Only GoBus trips have a seat map — High Jet and
     * the Distribusion operators publish none, and the screen offers
     * no button for them.
     */
    fun loadSeatMap(trip: BusTrip) {
        if (trip.operator != BusOperatorIds.GOBUS || trip.tripDataId == null || trip.tripSubDataId == null) return
        val key = trip.id
        if (_seatMapBusy.value.contains(key)) return
        viewModelScope.launch {
            _seatMapBusy.value = _seatMapBusy.value + key
            val answer = repository.seatMap(trip)
            _seatMaps.value = _seatMaps.value + (key to answer)
            _seatMapBusy.value = _seatMapBusy.value - key
        }
    }
}

/**
 * Splits the per-company station-list answers three ways: the lists that arrived with stations, the companies
 * that did not answer, and the companies that answered with NOTHING.
 *
 * The third case is the one that hurt: GoBus and High Jet answered 200 with an empty list on the runner
 * (2026-12-16), which read as success, so the picker showed the two Distribusion cities and said nothing — a
 * partial list that looked complete. An empty answer is not a company without stations; it is a list we do not
 * have, and the screen has to say so.
 */
data class PlacesResultsSplit(
    val byOperator: LinkedHashMap<String, List<BusPlace>>,
    val failed: List<String>,
    val empty: List<String>,
)

fun partitionPlacesResults(results: List<Pair<String, BusPlacesResult>>): PlacesResultsSplit {
    val byOperator = LinkedHashMap<String, List<BusPlace>>()
    val failed = ArrayList<String>()
    val empty = ArrayList<String>()
    for ((id, result) in results) {
        when (result) {
            is BusPlacesResult.Ok -> if (result.places.isEmpty()) empty += id else byOperator[id] = result.places
            is BusPlacesResult.Failed -> failed += id
        }
    }
    return PlacesResultsSplit(byOperator, failed, empty)
}
