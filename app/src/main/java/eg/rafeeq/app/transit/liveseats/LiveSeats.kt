package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.i18n.TransitServicesChrome
import java.time.Instant
import java.time.LocalDate

/**
 * Unified live-seats layer (batch 1: ENR + GoBus; HighJet / White Bus /
 * SuperJet-own join behind the same interface in batch 2 — SuperJet's
 * count already lands via SuperJetOwnApi and merges onto its board).
 *
 * One screen reads from here; every source fails ALONE: a blocked or
 * broken operator degrades to its last cached board labelled with its
 * age, or to nothing + its booking link — never to a fabricated count
 * and never taking the other operators down with it.
 *
 * Truth rules (all sources): seatsLeft == 0 = really sold out; a trip
 * missing from an answer = uncertain, never sold out; empty answers
 * are never cached as "no route" (asymmetric pairs, past dates);
 * stale cache is labelled with its age, never dressed as live.
 * Politeness (aggregator design): one request per route/date per
 * cycle, >=5s between requests to the same host, single-flight per
 * source, circuit breaker on explicit block (403/429/captcha shape)
 * with NO automatic retry after a block — manual reset only.
 */

enum class LiveFreshness { LIVE, STALE, UNAVAILABLE }
enum class SeatsState { KNOWN, SOLD_OUT, UNCERTAIN, STANDING_ONLY }

data class LiveTrip(
    val id: String,
    val operator: String,
    /** "yyyy-MM-ddTHH:mm:ss" wall clock; null when the source publishes none. */
    val departAt: String? = null,
    val arriveAt: String? = null,
    val className: String? = null,
    val fromName: String,
    val toName: String,
    /** Operator's exact fare; null when the answer carries none. Never invented. */
    val fareEgp: Double? = null,
    val seatsLeft: Int? = null,
    val seatsTotal: Int? = null,
    /** Standing places the source still offers. 0 seats with standing left is NOT a sold-out train. */
    val standingLeft: Int? = null,
    val bookingUrl: String? = null,
    /**
     * True when this row came out of a sweep that could not cover the whole route (review, 22 Dec): a station
     * pair the source never asked because the pair cap bit, or a pair that failed while the rest answered. The
     * row itself is real — what it is not is whole, and a board that is not whole must not read as whole
     * (Ahmed: the data is complete, or it does not look complete). The engine keeps the flag with the trips it
     * caches, so an aged partial board stays partial.
     */
    val partial: Boolean = false,
) {
    val seatsState: SeatsState
        get() = when {
            seatsLeft == null || seatsLeft < 0 -> SeatsState.UNCERTAIN
            // Zero seats is only sold out when there is no standing left either (Ahmed, 19 Dec: trains with 0
            // seats and standing available were reading as «نفدت»).
            seatsLeft == 0 && (standingLeft ?: 0) > 0 -> SeatsState.STANDING_ONLY
            seatsLeft == 0 -> SeatsState.SOLD_OUT
            else -> SeatsState.KNOWN
        }
}

data class LiveSeatsResult(
    val operator: String,
    val freshness: LiveFreshness,
    val trips: List<LiveTrip>,
    val fetchedAt: Instant,
    val bookingUrl: String?,
    /** How long this read may call itself live; the engine passes the source's own window. */
    val liveWindowMs: Long = LiveSeatsEngine.LIVE_WINDOW_MS,
) {
    /**
     * True when any row on this board came from an incomplete sweep (see [LiveTrip.partial]): the board shows
     * that it is part of the route, not all of it.
     */
    val partial: Boolean get() = trips.any { it.partial }

    /**
     * Freshness at display time, not fetch time: a board fetched live and
     * left open past its live window is stale, however it was labelled
     * when it arrived. Its counts must stop reading as live with it.
     */
    fun effectiveFreshness(now: Instant): LiveFreshness =
        if (freshness == LiveFreshness.LIVE &&
            (fetchedAt.isAfter(now) || now.toEpochMilli() - fetchedAt.toEpochMilli() > liveWindowMs)
        ) LiveFreshness.STALE else freshness

    /** Arabic stale label with its age, Western digits; null while truly live. */
    fun staleLabelAr(now: Instant): String? = when (effectiveFreshness(now)) {
        LiveFreshness.LIVE -> null
        LiveFreshness.UNAVAILABLE -> TransitServicesChrome.tr("المقاعد مش متاحة دلوقتي")
        LiveFreshness.STALE -> staleAgeLabelAr(fetchedAt, now) + " · " +
            TransitServicesChrome.tr("راجع المحطة — المقاعد تتأكد وقت الحجز")
    }
}

/** «آخر تحديث من N دقيقة/ساعة/يوم» — the age in the unit a person reads, never 10080 minutes. */
internal fun staleAgeLabelAr(fetchedAt: Instant, now: Instant): String {
    val mins = ((now.toEpochMilli() - fetchedAt.toEpochMilli()) / 60_000).coerceAtLeast(1)
    return when {
        mins < 120 -> TransitServicesChrome.tr("آخر تحديث من {n} دقيقة", mapOf("n" to mins))
        mins < 48 * 60 -> TransitServicesChrome.tr("آخر تحديث من {n} ساعة", mapOf("n" to mins / 60))
        else -> TransitServicesChrome.tr("آخر تحديث من {n} يوم", mapOf("n" to mins / (24 * 60)))
    }
}

/** Explicit block signal from a source fetch (403/429/captcha shape). Opens the breaker. */
class LiveSeatsBlockedException(operator: String) : Exception("blocked: $operator")

/**
 * One operator source. [fetch] returns null on failure/block (throw
 * [LiveSeatsBlockedException] for an explicit block), empty list when
 * the source answered with no trips for that pair/date.
 * Ids are the operator's own station codes, resolved by its mapping.
 */
interface LiveSeatsSource {
    val operator: String
    val bookingUrl: String?
    suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>?
    /** Actual read time of a returned cached list, when a provider has its own rate-limit cache. */
    fun dataReadAt(fromId: String, toId: String, date: LocalDate): Instant? = null

    /**
     * How long a cached board for [date] stays live. Fifteen minutes for every source except the one that was
     * measured otherwise: SuperJet answers a screen in several station-pair calls, and its own rules read today
     * and tomorrow again after ten minutes and the rest of its window after an hour.
     */
    fun liveWindowMs(date: LocalDate, now: Instant): Long = LiveSeatsEngine.LIVE_WINDOW_MS
}

/**
 * Cache + polite gate + circuit breaker, per source. The fetch itself
 * lives in the source; HTTP injection happens in wiring.
 */
class LiveSeatsEngine(
    private val sources: List<LiveSeatsSource>,
    private val now: () -> Instant = { Instant.now() },
) {
    private data class Entry(val trips: List<LiveTrip>, val fetchedAt: Instant)

    private val cache = HashMap<String, Entry>()
    private val lastRequestAt = HashMap<String, Instant>()
    private val inFlight = HashSet<String>()
    private val breakerOpen = HashSet<String>()
    private val backoffUntil = HashMap<String, Instant>()
    private val consecutiveFailures = HashMap<String, Int>()

    /** Manual reset after a block (dashboard kill-switch counterpart). */
    fun resetBreaker(operator: String) {
        breakerOpen.remove(operator)
        backoffUntil.remove(operator)
        consecutiveFailures.remove(operator)
    }

    fun isBreakerOpen(operator: String): Boolean = operator in breakerOpen

    suspend fun board(operator: String, fromId: String, toId: String, date: LocalDate): LiveSeatsResult {
        val source = sources.firstOrNull { it.operator == operator }
            ?: return LiveSeatsResult(operator, LiveFreshness.UNAVAILABLE, emptyList(), now(), null)
        val key = "$operator|$fromId>$toId@$date"
        val cached = cache[key]
        val t = now()
        val window = source.liveWindowMs(date, t)
        fun staleOrUnavailable(): LiveSeatsResult =
            cached?.let { LiveSeatsResult(operator, LiveFreshness.STALE, it.trips, it.fetchedAt, source.bookingUrl, window) }
                ?: LiveSeatsResult(operator, LiveFreshness.UNAVAILABLE, emptyList(), t, source.bookingUrl, window)
        if (cached != null && !cached.fetchedAt.isAfter(t) && t.toEpochMilli() - cached.fetchedAt.toEpochMilli() <= window) {
            return LiveSeatsResult(operator, LiveFreshness.LIVE, cached.trips, cached.fetchedAt, source.bookingUrl, window)
        }
        if (operator in breakerOpen) return staleOrUnavailable()
        backoffUntil[operator]?.let { if (t.isBefore(it)) return staleOrUnavailable() }
        val last = lastRequestAt[operator]
        if (operator in inFlight ||
            (last != null && t.toEpochMilli() - last.toEpochMilli() < MIN_INTERVAL_MS)
        ) return staleOrUnavailable()

        inFlight += operator
        lastRequestAt[operator] = t
        val fresh = try {
            source.fetch(fromId, toId, date)
        } catch (e: LiveSeatsBlockedException) {
            breakerOpen += operator // explicit block: stop, no auto-retry
            null
        } catch (e: Exception) {
            null
        } finally {
            inFlight -= operator
        }
        return when {
            fresh == null -> {
                val fails = (consecutiveFailures[operator] ?: 0) + 1
                consecutiveFailures[operator] = fails
                // Exponential backoff 1m/5m/15m/60m, then breaker until manual reset.
                val backoffMin = BACKOFF_MINUTES.getOrNull(fails - 1)
                if (backoffMin == null) breakerOpen += operator
                else backoffUntil[operator] = t.plusSeconds(backoffMin * 60L)
                staleOrUnavailable()
            }
            fresh.isEmpty() -> {
                consecutiveFailures.remove(operator)
                // Answered empty: never stored (empty != no route).
                cached?.let { LiveSeatsResult(operator, LiveFreshness.STALE, it.trips, it.fetchedAt, source.bookingUrl, window) }
                    ?: LiveSeatsResult(operator, LiveFreshness.LIVE, emptyList(), t, source.bookingUrl, window)
            }
            else -> {
                consecutiveFailures.remove(operator)
                // A source may rate-limit itself by returning the same previously read list. Preserve that
                // provenance; reusing it is not a fresh seat query.
                val completedAt = now()
                val actualRead = source.dataReadAt(fromId, toId, date) ?: t
                cache[key] = Entry(fresh, actualRead)
                val freshness = if (!actualRead.isAfter(completedAt) && completedAt.toEpochMilli() - actualRead.toEpochMilli() <= window) LiveFreshness.LIVE else LiveFreshness.STALE
                LiveSeatsResult(operator, freshness, fresh, actualRead, source.bookingUrl, window)
            }
        }
    }

    companion object {
        const val LIVE_WINDOW_MS = 15 * 60 * 1000L
        const val MIN_INTERVAL_MS = 5_000L
        val BACKOFF_MINUTES = listOf(1L, 5L, 15L, 60L)
    }
}

// ── Shared defensive JSON helpers (MiniJson values: Map/List/Double/String/Boolean) ──

internal fun lsMap(value: Any?): Map<*, *>? = value as? Map<*, *>
internal fun lsList(value: Any?): List<*>? = value as? List<*>
internal fun lsText(value: Any?): String = when (value) {
    null -> ""
    is Double -> if (value == kotlin.math.floor(value) && kotlin.math.abs(value) < 1e15)
        value.toLong().toString() else value.toString()
    else -> value.toString()
}.trim()

/** Seat count or null: only a non-negative integral number counts; anything else is "no count". */
internal fun lsSeats(value: Any?): Int? {
    val n = (value as? Number)?.toDouble() ?: lsText(value).toDoubleOrNull() ?: return null
    if (n < 0 || n != kotlin.math.floor(n) || n > 100_000) return null
    return n.toInt()
}

/** Positive fare or null. */
internal fun lsFare(value: Any?): Double? {
    val n = (value as? Number)?.toDouble() ?: lsText(value).toDoubleOrNull() ?: return null
    return if (n.isFinite() && n > 0) n else null
}
