package eg.rafeeq.app.transit.bus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.rafeeq.trains.CAIRO_ZONE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Bus board ViewModel — owns the search (one operator + one route +
 * one day for the whole board) and the [BusBoardState] machine.
 *
 * State rules:
 * - Places load on mount and on operator switch: station lists are
 *   the pickers' content, so the board cannot work without them. They
 *   are reference lists, not counts — re-reading them is not "caching
 *   a count".
 * - The board itself loads ONLY when the user asks ("اعرض الرحلات"
 *   or a route/date change after a board exists): no auto-load with
 *   an invented default route, no polling, no timer.
 * - Seat maps are per-trip, on tap only, never on mount and never on
 *   a timer: a seat that was free can be gone minutes later.
 * - A handoff operator never hits the network: selecting one shows
 *   its handoff card straight from the descriptor.
 * - No source line or source date is ever put into a UI state:
 *   provenance travels in the repository for the Sources tab only
 *   (Ahmed's rule).
 * - Availability states (Instinct, 2026-12-09, applied as-is): 0 =
 *   sold out; a trip missing from the answer = uncertain, never sold
 *   out; SuperJet "available" carries no count, ever.
 */
class BusViewModel(
    private val repository: BusRepository,
) : ViewModel() {

    val operators: List<BusOperatorDescriptor> = BusOperators.ALL.map { it.descriptor }

    private val _operatorId = MutableStateFlow(BusOperatorIds.GOBUS)
    val operatorId: StateFlow<String> = _operatorId.asStateFlow()

    sealed interface PlacesState {
        data object Idle : PlacesState
        data object Loading : PlacesState
        data class Ready(val places: List<BusPlace>, val routes: List<BusRoute>) : PlacesState
        data class Failed(val reasonAr: String) : PlacesState
    }

    private val _places = MutableStateFlow<PlacesState>(PlacesState.Idle)
    val places: StateFlow<PlacesState> = _places.asStateFlow()

    private val _from = MutableStateFlow<BusPlace?>(null)
    val from: StateFlow<BusPlace?> = _from.asStateFlow()

    private val _to = MutableStateFlow<BusPlace?>(null)
    val to: StateFlow<BusPlace?> = _to.asStateFlow()

    private val _date = MutableStateFlow(LocalDate.now(CAIRO_ZONE))
    val date: StateFlow<LocalDate> = _date.asStateFlow()

    private val _board = MutableStateFlow<BusBoardState>(BusBoardState.Idle)
    val board: StateFlow<BusBoardState> = _board.asStateFlow()

    /** Per-trip seat maps, keyed by trip id. One open at a time per trip. */
    private val _seatMaps = MutableStateFlow<Map<String, BusSeatMapResult>>(emptyMap())
    val seatMaps: StateFlow<Map<String, BusSeatMapResult>> = _seatMaps.asStateFlow()

    private val _seatMapBusy = MutableStateFlow<Set<String>>(emptySet())
    val seatMapBusy: StateFlow<Set<String>> = _seatMapBusy.asStateFlow()

    init {
        loadPlaces()
    }

    /** The next 7 days from today (Cairo), for the date chips. */
    fun nextDays(count: Int = 7): List<LocalDate> {
        val today = LocalDate.now(CAIRO_ZONE)
        return (0 until count).map { today.plusDays(it.toLong()) }
    }

    fun selectOperator(id: String) {
        if (id == _operatorId.value) return
        val provider = BusOperators.byId(id) ?: return
        _operatorId.value = id
        _from.value = null
        _to.value = null
        _seatMaps.value = emptyMap()
        if (provider.descriptor.kind == BusOperatorKind.HANDOFF) {
            _places.value = PlacesState.Idle
            _board.value = BusBoardState.Handoff(provider.descriptor, provider.descriptor.handoffReasonAr ?: "")
        } else {
            _board.value = BusBoardState.Idle
            loadPlaces()
        }
    }

    fun loadPlaces() {
        val id = _operatorId.value
        if (BusOperators.byId(id)?.descriptor?.kind == BusOperatorKind.HANDOFF) return
        viewModelScope.launch {
            _places.value = PlacesState.Loading
            _places.value = when (val result = repository.places(id)) {
                is BusPlacesResult.Ok -> PlacesState.Ready(result.places, result.routes)
                is BusPlacesResult.Failed -> PlacesState.Failed(
                    when (result.error) {
                        BusError.Gated -> "الواجهة العامة اتقفلت مؤقتًا — جرّب تاني أو احجز من موقع الشركة."
                        else -> "قائمة المحطات ما اتحمّلتش — جرّب تاني."
                    },
                )
            }
        }
    }

    /** Pickers filter per direction: a GoBus station sells from here only when the operator says so. */
    fun fromOptions(places: List<BusPlace>): List<BusPlace> = places.filter { it.sellsFrom }
    fun toOptions(places: List<BusPlace>): List<BusPlace> = places.filter { it.sellsTo }

    fun selectFrom(place: BusPlace?) {
        _from.value = place
        _board.value = BusBoardState.Idle
    }

    fun selectTo(place: BusPlace?) {
        _to.value = place
        _board.value = BusBoardState.Idle
    }

    fun setDate(date: LocalDate) {
        _date.value = date
        _board.value = BusBoardState.Idle
    }

    fun canSearch(): Boolean {
        val from = _from.value
        val to = _to.value
        return from != null && to != null && from.id != to.id
    }

    fun loadBoard() {
        val from = _from.value ?: return
        val to = _to.value ?: return
        if (from.id == to.id) return
        val operatorId = _operatorId.value
        val date = _date.value
        viewModelScope.launch {
            _board.value = BusBoardState.Loading
            _board.value = repository.board(operatorId, from, to, date)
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
