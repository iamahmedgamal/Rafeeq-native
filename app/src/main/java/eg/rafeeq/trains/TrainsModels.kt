package eg.rafeeq.trains

/**
 * Trains module — data models.
 *
 * Drop-in note: the package `eg.rafeeq.trains` is a PLACEHOLDER. Rename it to the
 * real application package of Rafeeq-native on merge (the coordinator owns that).
 *
 * Honesty rules baked into these models (ported from the React implementation,
 * `~/workspace/rafeeq-phase1/src/utils/enrDay.js` + `enrSeats.js`):
 * - A seat count is only ever a count the ENR booking API returned for THIS train,
 *   THIS segment (from→to) and THIS date. Anything else is [SeatAvailability.Unknown].
 * - A fare is only ever a fare the API returned for that class on that segment
 *   (piastres / 100). A class whose fare cannot be read carries `fareEgp = null`
 *   and the UI must print "السعر على الموقع", never a guessed number.
 * - An empty API answer is NOT "no trains" and NOT "sold out". It is [DayBoard.Empty].
 * - Every value the app shows still carries its [SourceAttribution] IN THE DATA
 *   LAYER (for audit + for the Profile > «مصادر المعلومات» tab), but trains
 *   screens NEVER render a source NAME or URL (Ahmed's rule, 2026-12-09 19:40
 *   EET): no "المصدر: …" with a name or link on any trains/transit screen.
 *   All attribution lives only in the Sources tab (see TrainsSources.kt).
 *   The ONE exception, decided by Instinct 2026-12-09 (answer 4, closing the
 *   open D1 in TRAINS_PLAN.md §8): the price-date line under a price card —
 *   the SOURCE date + OUR reading date, or "غير مذكور" when the source states
 *   no date. A stale-data warning on a trains screen stays date-free
 *   ("نسخة محفوظة — قد تكون قديمة").
 *
 * Availability truth (Instinct, 2026-12-09, applied as-is — see the
 * [SeatAvailability] / [ClassAvailability] states below):
 * - NO live GPS and NO GTFS-Realtime on ENR's side either. Seat availability
 *   is read directly from the ENR booking API, with no token, counted per
 *   class separately and per exact sector asked about (from→to). A count of
 *   0 for a class/sector means really sold out; a train MISSING from the
 *   answer means "uncertain", NEVER sold out.
 * - No map and no vehicle location on a map, ever.
 * - No live seat map (per-coach / per-seat). ENR only publishes seats-remaining
 *   per class per segment.
 * - [LivePosition] below is the PHONE's own GPS during a trip the user is
 *   riding (see TripTracker), plus a schedule-derived estimate that is always
 *   labelled as an estimate. That is the rider's own location, not a vehicle
 *   location, and it is untouched by the Instinct trains answer.
 */

import eg.rafeeq.app.util.HamzaFix
import java.time.Instant
import java.time.LocalDate

// ── Stations ──────────────────────────────────────────────────────────────────

/** One station the ENR booking engine knows. `id` is ENR's own 18-digit id. */
data class EnrStation(
    val ar: String,      // ENR's own Arabic spelling (unaccented colloquial, e.g. "القاهره")
    val en: String,      // ENR's English name, e.g. "CAIRO"
    val id: String,      // ENR station id — never parse as a number: ids are 18-digit
    val code: String,    // ENR station code
    /** True when we have a verified lat/lng for this station. False = no map pin, no GPS distance. */
    val hasVerifiedCoordinates: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/** Standard Arabic spelling the app shows everywhere (ENR spells some names its own way). */
fun EnrStation.displayAr(): String = HamzaFix.fixHamza(EnrArabicNames.displayName(ar)) ?: EnrArabicNames.displayName(ar)

/**
 * Station name in the chosen language. English uses ENR's own [EnrStation.en]
 * ("CAIRO", "EL-GIZA") title-cased for display — never a transliteration we
 * invent. Arabic is [displayAr]. Stored labels (trip log, notifications
 * already posted) keep the Arabic name; only display goes through here.
 */
fun EnrStation.displayName(): String =
    if (eg.rafeeq.app.i18n.Strings.lang == "en" && en.isNotBlank()) en.lowercase().replace(Regex("(^|[\\s-])(\\p{L})")) { m ->
        m.groupValues[1] + m.groupValues[2].uppercase()
    } else displayAr()

// ── Trains ────────────────────────────────────────────────────────────────────

/** One class (coach type) on one train, for one segment on one date. */
data class TrainClassAvailability(
    /** ENR's own class code, e.g. "AC 1", "AC 2", "AC 3", "GA 2", "PRIMUM VIP". */
    val code: String,
    /** Seats remaining on THIS segment (from→to), as ENR counts them. 0 is a real zero. */
    val seatsRemaining: Int,
    /** Fare in EGP for this class on this segment, or null when the API did not carry one. */
    val fareEgp: Double?,
    /**
     * ENR's own `noSeats` flag for the journey this class sits on. It has never been observed true - 22,369 steps
     * over two days, including 3,375 where the count was zero - so it cannot be what the screen relies on. It is
     * carried anyway: if ENR ever does say sold out, that is the only thing that may print «نفدت».
     */
    val soldOutFlag: Boolean = false,
    /** Arabic class label supplied by ENR, not inferred from the train number. */
    val sourceClassAr: String? = null,
    /** Available seats for each service-point/coach entry, not capacity or a seat map. Null for old cache. */
    val coachAvailableSeats: List<Int>? = null,
)

/** One train on one route on one date, as sold by the ENR booking engine. */
data class Train(
    val number: String,                 // 1–5 digits, e.g. "981"
    val typeAr: String?,                // e.g. "تالجو" — only when ENR publishes it
    val from: EnrStation,
    val to: EnrStation,
    val date: LocalDate,
    val departIso: String,              // ISO-8601 with ENR's +02:00 offset
    val arriveIso: String,
    val durationMin: Int,
    val classes: List<TrainClassAvailability>,
    /** Sum of seats across classes; must equal the total ENR itself prints, else the train is dropped. */
    val totalSeats: Int,
    /** True when this train is on sale right now. False = timetable-only row (no price, no seats). */
    val onSale: Boolean,
    val stops: List<TrainStop> = emptyList(),
    val source: SourceAttribution,
    // Exact route/date total directly printed by ENR, when class breakdown is unavailable.
    // Null is absence, not zero. A contradictory count/flag is never stored here.
    val aggregateSeats: Int? = null,
    val aggregateSoldOut: Boolean = false,
)

/** Per-journey UI and async state key, not just the schedule's train/departure pair. */
internal fun trainRequestKey(train: Train): String =
    trainJourneyKey(train.from.id, train.to.id, train.date.toString(), train.number, train.departIso)

/** One stop of one train, with scheduled times. Times come from the ENR day timetable. */
data class TrainStop(
    val stationId: String,
    val station: EnrStation?,           // null when the timetable names an id we have no name for
    val orderIndex: Int,
    val arriveIso: String?,
    val departIso: String?,
    /** Metres from the previous stop, as the timetable publishes (`dist`). 0 for the first stop. */
    val distanceFromPreviousMetres: Int,
    /** Minutes the train stands here (`st`). */
    val standMin: Int,
)

/** A whole day of trains between two stations: what the day board shows. */
data class DayBoard(
    val from: EnrStation,
    val to: EnrStation,
    val date: LocalDate,
    val onSale: List<Train>,            // trains the booking engine is selling right now
    val timetableOnly: List<Train>,     // trains running today but not on sale (no price, no seats)
    val skippedUnreconciled: Int,       // trains the API returned that failed validation — counted, never shown
    val readAt: Instant,
    val timetableReadAt: Instant?,
)

// ── Seats ─────────────────────────────────────────────────────────────────────

/** Cached booking rows may still tell us a timetable, never current prices or seats. */
internal fun TrainsUiState.withCachedSchedule(): TrainsUiState {
    if (this !is TrainsUiState.Failed) return this
    val cached = cachedBoard ?: return this
    val rows = (cached.onSale + cached.timetableOnly)
        .distinctBy { it.number to it.departIso }
        .map { it.copy(classes = emptyList(), totalSeats = 0, onSale = false, aggregateSeats = null, aggregateSoldOut = false) }
    if (rows.isEmpty()) return this
    return TrainsUiState.Live(
        board = cached.copy(onSale = emptyList(), timetableOnly = rows, skippedUnreconciled = 0),
        cachedNote = messageAr,
    )
}

/** Compares the full departure instant, including day rollover; source times that cannot parse remain unknown. */
internal fun trainHasDeparted(train: Train, now: Instant): Boolean =
    runCatching { !java.time.OffsetDateTime.parse(train.departIso).toInstant().isAfter(now) }.getOrDefault(false)

/** Result of one live seat check for one train / segment / date. */
sealed interface SeatAvailability {
    data class Known(
        val classes: List<TrainClassAvailability>,
        val totalSeats: Int,
        val readAt: Instant,
        val source: SourceAttribution,
    ) : SeatAvailability

    /** An independent official route/date total, without a verified per-class breakdown. */
    data class Aggregate(
        val totalSeats: Int?,
        val soldOut: Boolean,
        val readAt: Instant,
        val source: SourceAttribution,
    ) : SeatAvailability

    /**
     * The API answered, but this train is not in it for this sector/date.
     * This IS the Uncertain state: NOT "sold out", NOT "no trains". The UI
     * must render it as "غير مؤكد" (see [SeatAvailability.toAvailabilityState]).
     */
    data class NotFound(val readAt: Instant, val source: SourceAttribution) : SeatAvailability

    /** A station outside the 39 the booking engine knows — the check cannot even be asked. */
    data class UnlinkedStation(val readAt: Instant) : SeatAvailability

    /** Network error, HTTP error, or an answer whose shape failed validation. No number is shown. */
    data class Unknown(val readAt: Instant, val reason: String) : SeatAvailability
}

// ── Availability states (Instinct, 2026-12-09 — applied as-is) ───────────────

/**
 * The three availability states. They are DISTINCT by construction and must
 * never be conflated anywhere in logic or UI:
 * - [ClassAvailability.AVAILABLE]: the API returned this class for this
 *   train/sector/date with a count > 0.
 * - [ClassAvailability.SOLD_OUT]: the API returned this class for this
 *   train/sector/date with a count of exactly 0. Zero means really sold out.
 * - [ClassAvailability.UNCERTAIN]: the train (or this class) is MISSING from
 *   the API answer, or the check failed. Missing is NEVER sold out.
 */
enum class ClassAvailability {
    AVAILABLE,

    /** ENR said sold out in its own flag. The only state that may print «نفدت». */
    SOLD_OUT,

    /**
     * A returned row whose counter reads zero, with no sold-out flag behind it. A zero counter is not a claim that
     * tickets are gone - it can be a stale count - so the screen says the counter returned zero instead.
     */
    COUNTER_ZERO,

    /** No row in the answer at all: we do not know. */
    UNCERTAIN,
}

/**
 * Per-class state of a row the API actually returned. Seats over zero is available. Zero seats is sold out ONLY
 * when ENR's own flag says so; otherwise the counter simply returned zero (main, 20 Dec - «نفدت» is a claim, and
 * a zero counter is not the evidence for it).
 */
fun TrainClassAvailability.availability(): ClassAvailability = when {
    seatsRemaining > 0 -> ClassAvailability.AVAILABLE
    soldOutFlag -> ClassAvailability.SOLD_OUT
    else -> ClassAvailability.COUNTER_ZERO
}

/** State of one class on one train. A class with no row in the answer is UNCERTAIN. */
fun Train.classAvailability(code: String): ClassAvailability =
    classes.find { it.code == code }?.availability() ?: ClassAvailability.UNCERTAIN

/** Whole-train availability state: Available / SoldOut / Uncertain. */
sealed interface AvailabilityState {
    data class Available(val classes: List<TrainClassAvailability>) : AvailabilityState
    data object SoldOut : AvailabilityState
    data object Uncertain : AvailabilityState
}

/**
 * Whole-train state. A timetable-only train (not on sale, no class rows) is
 * Uncertain — its absence from the sales answer says nothing about sell-out.
 */
fun Train.availabilityState(): AvailabilityState {
    if (!onSale || classes.isEmpty()) return AvailabilityState.Uncertain
    // Sold out only when ENR's own flag says so on every class; a zero counter is not that claim.
    if (classes.all { it.availability() == ClassAvailability.SOLD_OUT }) return AvailabilityState.SoldOut
    return AvailabilityState.Available(classes)
}

/**
 * A seat-check answer as a whole-train state. NotFound / Unknown /
 * UnlinkedStation are ALL Uncertain — never SoldOut.
 */
fun SeatAvailability.toAvailabilityState(): AvailabilityState = when (this) {
    is SeatAvailability.Known ->
        if (classes.isNotEmpty() && classes.all { it.availability() == ClassAvailability.SOLD_OUT }) AvailabilityState.SoldOut
        else if (classes.isNotEmpty()) AvailabilityState.Available(classes)
        else AvailabilityState.Uncertain
    is SeatAvailability.Aggregate -> if (soldOut) AvailabilityState.SoldOut else AvailabilityState.Uncertain
    else -> AvailabilityState.Uncertain
}

fun ClassAvailability.labelAr(): String = when (this) {
    ClassAvailability.AVAILABLE -> "متاح"
    ClassAvailability.SOLD_OUT -> "نفدت"
    ClassAvailability.COUNTER_ZERO -> "العداد رجع صفر — اتأكد في الحجز"
    ClassAvailability.UNCERTAIN -> "راجع المحطة"
}

// ── Intercity buses ───────────────────────────────────────────────────────────

/**
 * Availability of one intercity-bus trip, read direct from the operator —
 * GoBus and HighJet from their own public APIs, SuperJet and BlueBus from
 * the Distribusion white-label search API (no key, public retailer numbers);
 * no relay anywhere (the relay existed only because GoBus/HighJet send no
 * CORS header, which is fatal for a WebView and irrelevant for native
 * OkHttp). Same three states as trains: a missing / failed answer is
 * Uncertain, never sold out. White Bus has no API and the public-sector
 * companies are a handoff, not a live check.
 */
sealed interface BusAvailability {
    data class Available(val seatsRemaining: Int?) : BusAvailability
    data object SoldOut : BusAvailability
    data class Uncertain(val reason: String) : BusAvailability
}

// ── Live position (PHONE GPS + schedule estimate — never presented as ENR data) ─

/**
 * Where the rider's phone is on a trip they are riding, or where the schedule says
 * the train should be. [kind] MUST be shown on screen: an estimate is never
 * presented as a live position.
 */
data class LivePosition(
    val kind: Kind,
    val trainNumber: String,
    val date: LocalDate,
    /** Nearest stop ahead, if one can be determined. */
    val nextStop: TrainStop?,
    /** Metres from the phone to [nextStop]'s station, when coordinates exist. Null otherwise. */
    val distanceToNextStopMetres: Int?,
    /** Minutes to [nextStop] by schedule, when computable. Null otherwise. */
    val etaToNextStopMin: Int?,
    /** Schedule-derived progress 0.0–1.0 along the whole trip, or null when unknowable. */
    val scheduleProgress: Double?,
    val updatedAt: Instant,
) {
    enum class Kind {
        /** Phone GPS fix, matched against the trip's stops. */
        GPS,
        /** No GPS (denied / off / no fix): position interpolated from the timetable clock. */
        SCHEDULE_ESTIMATE,
    }
}

/** One event the tracker can raise while a trip is being followed. */
sealed interface TripUpdate {
    data class Approaching(val station: TrainStop, val distanceMetres: Int, val etaMin: Int?) : TripUpdate
    data class Arrived(val station: TrainStop) : TripUpdate
    data class Departed(val station: TrainStop) : TripUpdate
    /** The train is running late by at least this much vs. the timetable. Computed from GPS, labelled as such. */
    data class Delayed(val delayMin: Int, val atStation: TrainStop?) : TripUpdate
    data class TripEnded(val atStation: TrainStop?) : TripUpdate
}

// ── Fares: station-count zones (metro / LRT / BRT) ────────────────────────────

/**
 * One fare band. Values are NEVER hard-coded in the bundle: a [FareBandSet] is
 * published by the Rafeeq dashboard (or Remote Config / Firestore), cached in Room,
 * and recorded with its source + date. The price-date line (source date + read
 * date) IS rendered under the fare card per Instinct 2026-12-09 answer 4, while
 * source names/URLs stay in the Sources tab only.
 * When no band set is cached, the fare section shows "fare unavailable", never a
 * stale or invented number.
 *
 * Last verified values for the dashboard to publish first (see TRAINS_PLAN.md §5):
 * Cairo metro 9/16/23/39 stations → 10/12/15/20 EGP (cairo.gov.eg, June 2026,
 * checked 2026-12-09). Those numbers live in the dashboard, not in this file.
 */
data class FareBand(
    /** Inclusive upper bound of the band in stations, e.g. 9. */
    val maxStations: Int,
    val priceEgp: Double,
    /** e.g. "تذكرة صفراء" — shown beside the price so the rider can buy the right ticket. */
    val ticketLabelAr: String?,
)

data class FareBandSet(
    val network: String,                // e.g. "metro", "lrt", "brt"
    val bands: List<FareBand>,
    val source: SourceAttribution,      // source URL + checked date — the URL stays in the Sources tab; the dates render under price cards per Instinct answer 4
    val version: Int,
)

/**
 * Provenance, recorded in the data layer for audit and for the Profile >
 * «مصادر المعلومات» tab. Trains/transit screens must never render the source
 * NAME or URL (Ahmed's rule 2026-12-09); the price-date line (source date +
 * read date) IS rendered under price cards per Instinct 2026-12-09 answer 4.
 * See TrainsSources.kt.
 */
data class SourceAttribution(
    /** Short label, e.g. "الحجز الرسمي — السكة الحديد". */
    val labelAr: String,
    /** Where to verify, e.g. the ENR booking page for this exact route + date. */
    val url: String?,
    /** When this value was read (Africa/Cairo). Shown ONLY in the Sources tab. */
    val readAt: Instant,
    /** When the underlying dataset was checked, when known (e.g. fare-page update month). */
    val datasetCheckedAt: String? = null,
)

// ── UI state machine ──────────────────────────────────────────────────────────

/**
 * The trains screen has exactly four states, rendered as bordered cards in the
 * native kit style (loading shimmer / empty / error cards — see TrainsScreens.kt).
 * `Live` may still carry a `cachedNote` when the rows on screen are from the Room
 * cache because the network just failed: cached rows are shown WITH a date-free
 * staleness chip ("نسخة محفوظة"), never silently as fresh. (The chip itself
 * stays date-free; price-date lines under price cards are separate — Instinct
 * answer 4.)
 */
sealed interface TrainsUiState {
    data object Idle : TrainsUiState
    data object Loading : TrainsUiState
    data class Live(
        val board: DayBoard,
        val cachedNote: String? = null, // e.g. "نسخة محفوظة — قد تكون قديمة" (date-free; dates live in Sources tab)
    ) : TrainsUiState

    data class Empty(
        val messageAr: String,          // explains WHY empty (not selling yet / day over / …)
        val readAt: Instant?,
        val bookingUrl: String,
    ) : TrainsUiState

    data class Failed(
        val messageAr: String,          // "مش عارف دلوقتي" + what happened, in words
        val readAt: Instant?,
        val bookingUrl: String,
        val cachedBoard: DayBoard? = null, // last good board, if any — shown under the error
    ) : TrainsUiState
}
