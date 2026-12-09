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
 *   screens NEVER render a source line or a source date (Ahmed's rule,
 *   2026-12-09 19:40 EET): no "المصدر: …", no "آخر قراءة …", no "آخر تحديث …"
 *   on any trains/transit screen. All attribution lives only in the Sources tab
 *   (see TrainsSources.kt). A stale-data warning on a trains screen is date-free
 *   ("نسخة محفوظة — قد تكون قديمة") — whether even a bare freshness date may
 *   appear on the fare card is an OPEN DECISION for Ahmed, recorded in
 *   TRAINS_PLAN.md §8 (decision D1), not decided here.
 *
 * What this module does NOT have (no free source exists — see TRAINS_PLAN.md §3):
 * - No real-time GPS position of the train from ENR. There is no public ENR
 *   GTFS-Realtime feed. [LivePosition] below is the PHONE's own GPS during a trip
 *   the user is riding (see TripTracker), plus a schedule-derived estimate that is
 *   always labelled as an estimate.
 * - No live seat map (per-coach / per-seat). ENR only publishes seats-remaining
 *   per class per segment.
 */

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
fun EnrStation.displayAr(): String = EnrArabicNames.displayName(ar)

// ── Trains ────────────────────────────────────────────────────────────────────

/** One class (coach type) on one train, for one segment on one date. */
data class TrainClassAvailability(
    /** ENR's own class code, e.g. "AC 1", "AC 2", "AC 3", "GA 2", "PRIMUM VIP". */
    val code: String,
    /** Seats remaining on THIS segment (from→to), as ENR counts them. 0 is a real zero. */
    val seatsRemaining: Int,
    /** Fare in EGP for this class on this segment, or null when the API did not carry one. */
    val fareEgp: Double?,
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
)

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

/** Result of one live seat check for one train / segment / date. */
sealed interface SeatAvailability {
    data class Known(
        val classes: List<TrainClassAvailability>,
        val totalSeats: Int,
        val readAt: Instant,
        val source: SourceAttribution,
    ) : SeatAvailability

    /** The API answered, but this train is not in it. NOT "sold out". */
    data class NotFound(val readAt: Instant, val source: SourceAttribution) : SeatAvailability

    /** A station outside the 39 the booking engine knows — the check cannot even be asked. */
    data class UnlinkedStation(val readAt: Instant) : SeatAvailability

    /** Network error, HTTP error, or an answer whose shape failed validation. No number is shown. */
    data class Unknown(val readAt: Instant, val reason: String) : SeatAvailability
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
 * and recorded with its source + date FOR THE SOURCES TAB ONLY (Ahmed's rule:
 * no source line or source date on trains screens — see TrainsModels.kt header).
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
    val source: SourceAttribution,      // source URL + checked date — recorded for the Sources tab, never rendered here
    val version: Int,
)

/**
 * Provenance, recorded in the data layer for audit and for the Profile >
 * «مصادر المعلومات» tab ONLY. Trains/transit screens must never render this
 * (no source line, no read date — Ahmed's rule 2026-12-09). See TrainsSources.kt.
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
 * staleness chip ("نسخة محفوظة"), never silently as fresh — and never with a date
 * on this screen (dates live in the Sources tab only).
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
        val messageAr: String,          // "التوافر مش متأكد" + what happened, in words
        val readAt: Instant?,
        val bookingUrl: String,
        val cachedBoard: DayBoard? = null, // last good board, if any — shown under the error
    ) : TrainsUiState
}
