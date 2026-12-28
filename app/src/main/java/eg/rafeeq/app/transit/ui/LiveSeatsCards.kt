package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.bus.BusClassNames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.transit.MetroFare
import eg.rafeeq.app.transit.liveseats.LiveFreshness
import eg.rafeeq.app.transit.liveseats.LiveSeatsResult
import eg.rafeeq.app.transit.liveseats.LiveTrip
import eg.rafeeq.app.transit.liveseats.SeatsState
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.fusion.FusionTripCard
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.fusion.TripMode
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.failureBorder
import eg.rafeeq.app.ui.theme.failureSurface
import eg.rafeeq.app.ui.theme.failureText
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import java.time.Instant

/**
 * Shared live-seats / fare display for transport batch 1
 * (metro / trains / SuperJet). Identity colours come from the kit;
 * digits are Western everywhere; no count or price is invented:
 * 0 = sold out, missing = uncertain, stale is labelled with its age,
 * unavailable degrades to the booking link alone.
 */

@Composable
internal fun rememberBookingAction(handler: UriHandler): (String) -> Unit {
    val context = LocalContext.current
    return { url ->
        try {
            handler.openUri(url)
        } catch (_: Exception) {
            Toast.makeText(context, TransitServicesChrome.tr("مش قادر أفتح الحجز. اتأكد إن فيه متصفح متاح."), Toast.LENGTH_LONG).show()
        }
    }
}

internal fun boardSeatsLine(trip: LiveTrip, freshness: LiveFreshness): String =
    if (freshness == LiveFreshness.LIVE) seatsLineAr(trip)
    else TransitServicesChrome.tr("راجع المحطة — المقاعد تتأكد وقت الحجز")

/**
 * The board's chip label at display time: a count only while the read
 * is still inside its live window. An aged board — labelled stale at
 * fetch, or fetched live and left open past the window — shows no
 * count at all; the row falls back to [boardSeatsLine]'s honest
 * «غير مؤكدة» instead of an old number dressed as live.
 */
internal fun boardChipLabel(trip: LiveTrip, result: LiveSeatsResult, now: Instant): String? =
    if (result.effectiveFreshness(now) == LiveFreshness.LIVE) seatsChipLabel(trip.seatsLeft, trip.standingLeft) else null

/** Arabic seats line for one live trip; Western digits. */
fun seatsLineAr(trip: LiveTrip): String = when (trip.seatsState) {
    SeatsState.STANDING_ONLY -> TransitServicesChrome.tr("مفيش مقاعد — فيه وقوف ({n})", mapOf("n" to (trip.standingLeft ?: 0)))
    SeatsState.SOLD_OUT -> TransitServicesChrome.tr("نفدت المقاعد")
    SeatsState.UNCERTAIN -> TransitServicesChrome.tr("راجع المحطة — المقاعد تتأكد وقت الحجز")
    SeatsState.KNOWN -> TransitServicesChrome.tr("متبقي {n} مقعد", mapOf("n" to (trip.seatsLeft)))
}

/**
 * Seat-count chip label beside the price (Muse, 2026-12-18): the count
 * itself at 10+, «آخر مقاعد» under 10, «نفدت» at a real 0, and null —
 * chip hidden — when the source carried no count. Missing is never
 * dressed as zero.
 *
 * The zero rule reversed on 22 Dec with the live-seats rule. While a
 * count could come from last night's file, a zero was not evidence of
 * anything and printed nothing (a stale zero cost Ahmed a trip to the
 * operator). Now every count in the app is read at the moment of the
 * search, so a live zero means the seats are gone: it says «نفدت» in the
 * rose, and only an unknown count stays silent.
 */
fun seatsChipLabel(seats: Int?, standing: Int? = null): String? = when {
    seats == null || seats < 0 -> null
    // Zero seats with standing left is a train you can still board, and the chip says so instead of «مفيش مقاعد».
    seats == 0 && (standing ?: 0) > 0 -> TransitServicesChrome.tr("وقوف متاح · {n}", mapOf("n" to (standing ?: 0)))
    // A live zero is a fact about now (Ahmed, 22 Dec, after the live-only rule): the row says «نفدت» instead of
    // hiding, because a hidden zero is indistinguishable from a row nobody could read.
    seats == 0 -> TransitServicesChrome.tr("نفدت")
    seats < 10 -> TransitServicesChrome.tr("آخر مقاعد · {n}", mapOf("n" to seats))
    else -> TransitServicesChrome.tr("متبقي {n} مقعد", mapOf("n" to seats))
}

/**
 * The chip itself; renders nothing when [seats] is null.
 *
 * Four states, four colours (Muse, 20 Dec): ten or more is the neutral repeated badge, under ten is gold,
 * a real zero is the failure rose, and zero seats with standing left is the neutral badge again - a train you
 * can still board must not wear the colour that means "nothing here".
 *
 * The rose was unused for a day while a zero printed nothing; it is the colour «نفدت» wears now.
 */
@Composable
fun SeatsChip(seats: Int?, standing: Int? = null) {
    val label = seatsChipLabel(seats, standing) ?: return
    val p = LocalRafeeq.current
    val standingOnly = seats == 0 && (standing ?: 0) > 0
    val soldOut = seats == 0 && !standingOnly
    val low = seats != null && seats in 1..9
    val fill = when {
        soldOut -> p.failureSurface
        low -> p.goldSurface
        else -> p.statusBadgeFill
    }
    val edge = when {
        soldOut -> p.failureBorder
        low -> p.goldText
        else -> p.statusBadgeBorder
    }
    val ink = when {
        soldOut -> p.failureText
        low -> p.goldText
        else -> p.statusBadgeText
    }
    // Muse's measurements (20 Dec): 24dp tall, 999 radius, 10dp sides, 12sp at weight 800.
    Box(
        Modifier.heightIn(min = 24.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(fill)
            .border(1.dp, edge, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            fontWeight = FontWeight.ExtraBold,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Trip clock from an ISO wall-clock string, 12-hour with no leading zero
 * and the app's meridiem («8:00 ص», «12:30 ظهرًا», «7:45 م»; AM/PM in
 * English) — never the source's raw 24h «08:00» / «19:45». When
 * [referenceIso] (the departure) falls on an earlier date than this
 * clock, «(اليوم التالي)» is appended so an overnight arrival never
 * reads as earlier than its departure. Null when the source carried no
 * parseable clock.
 */
fun tripClockAr(iso: String?, referenceIso: String? = null): String? {
    val raw = iso ?: return null
    val time = raw.substringAfter('T', "").take(5)
    if (time.length != 5 || time[2] != ':' || !time.all { c -> c.isDigit() || c == ':' }) return null
    val hour = time.substring(0, 2).toInt()
    val minute = time.substring(3, 5).toInt()
    if (hour > 23 || minute > 59) return null
    val h12 = if (hour % 12 == 0) 12 else hour % 12
    val meridiem = when {
        hour == 12 -> TransitServicesChrome.tr("ظهرًا")
        hour < 12 -> TransitServicesChrome.tr("ص")
        else -> TransitServicesChrome.tr("م")
    }
    val clock = "$h12:${time.substring(3, 5)} $meridiem"
    val date = raw.substringBefore('T', "")
    val refDate = referenceIso?.substringBefore('T', "").orEmpty()
    val nextDay = date.length == 10 && refDate.length == 10 && date > refDate
    return if (nextDay) clock + " " + TransitServicesChrome.tr("(اليوم التالي)") else clock
}

/** Departure clock, 12-hour (see [tripClockAr]), or null. */
fun departClockAr(departAt: String?): String? = tripClockAr(departAt)

/** The operator's exact fare in EGP, Western digits, no invented decimals (390, not 390.00). Null when absent. */
fun fareEgpAr(fare: Double?): String? {
    if (fare == null || !fare.isFinite() || fare <= 0) return null
    val rounded = Math.round(fare * 100) / 100.0
    val text = if (rounded == Math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
    return TransitServicesChrome.tr("{fare} ج.م", mapOf("fare" to (text)))
}

/**
 * One operator's live board (trains / SuperJet): trips with seats,
 * stale age label, and the booking link always present. An empty live
 * answer says so plainly — it never claims the route does not run
 * (asymmetric station pairs, past dates).
 *
 * Fusion: each trip is a [FusionTripCard] ticket (radius 16, 16dp inside,
 * 12dp between tickets) instead of a muted line inside one big card.
 * Every value is the source's own: a missing clock prints «الوقت مش منشور», a
 * missing fare prints «السعر غير مذكور» — never an example price — and the seat
 * status is [boardSeatsLine], so a count appears only when the source
 * carried one and a stale board says «غير مؤكدة» instead of dressing an
 * old number as live. Tapping a ticket opens the same operator booking
 * link as the explicit button under the board; with no booking link the
 * ticket is not clickable at all rather than a dead button.
 */
@Composable
fun LiveSeatsBoardCard(
    titleAr: String,
    result: LiveSeatsResult,
    now: Instant = Instant.now(),
    availableOnly: Boolean = false,
) {
    val openBooking = rememberBookingAction(LocalUriHandler.current)
    val p = LocalRafeeq.current
    var shownNow by remember(now) { mutableStateOf(now) }
    LaunchedEffect(now) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            shownNow = Instant.now()
        }
    }
    val effective = result.effectiveFreshness(shownNow)
    val shown = if (!availableOnly) result.trips else if (effective == LiveFreshness.LIVE && !result.fetchedAt.isAfter(shownNow)) result.trips.filter {
            // One rule with the unified screen (review, 25 Dec): the filter below is the same question the
            // unified search asks, so the same trip cannot be «متاح» on one screen and missing on the other.
            eg.rafeeq.app.transit.SeatAvailabilityRule.confirmed(it.seatsLeft, it.standingLeft)
        } else emptyList()
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(FusionTokens.gap),
    ) {
        MutedText(titleAr, size = 14)
        // A board that could not cover the whole route says so above its rows (review, 22 Dec): the rows are real,
        // the board is not whole, and a board that reads as whole when it is not is the lie Ahmed ruled out.
        if (result.partial) {
            Text(
                TransitServicesChrome.tr("مش كل المحطات اتسألت — يمكن فيه رحلات ناقصة."),
                fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = FontWeight.Bold,
                color = p.goldText,
            )
        }
        if (effective == LiveFreshness.STALE) {
            result.staleLabelAr(shownNow)?.let { label ->
                Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.goldText)
            }
        }
        when {
            effective == LiveFreshness.UNAVAILABLE -> eg.rafeeq.app.ui.kit.RfCard {
                MutedText(TransitServicesChrome.tr("المقاعد الحية مش متاحة دلوقتي — الحجز من موقع المشغل."))
            }
            shown.isEmpty() -> eg.rafeeq.app.ui.kit.RfCard {
                MutedText(TransitServicesChrome.tr(if (availableOnly) "نتيجة فاضية متحققة لليوم ده؛ بعض المصادر مش متاحة." else "مفيش رحلات راجعة للخط والتاريخ ده. جرّب محطة تانية أو تاريخ تاني."))
            }
            else -> shown.forEach { trip ->
                val booking = trip.bookingUrl?.takeIf { it.isNotBlank() }
                    ?: result.bookingUrl?.takeIf { it.isNotBlank() }
                FusionTripCard(
                    title = BusClassNames.display(trip.operator, trip.className)?.takeIf { it.isNotBlank() } ?: titleAr,
                    startTime = tripClockAr(trip.departAt)
                        ?: TransitServicesChrome.tr("الوقت مش منشور"),
                    endTime = tripClockAr(trip.arriveAt, referenceIso = trip.departAt)
                        ?: TransitServicesChrome.tr("الوقت مش منشور"),
                    fromPlace = trip.fromName,
                    toPlace = trip.toName,
                    priceLabel = fareEgpAr(trip.fareEgp)
                        ?: TransitServicesChrome.tr("السعر غير مذكور"),
                    statusLabel = boardSeatsLine(trip, effective),
                    durationLabel = tripDurationAr(trip.departAt, trip.arriveAt),
                    mode = tripModeOf(result.operator),
                    onClick = booking?.let { url -> { openBooking(url) } },
                )
            }
        }
        val booking = result.bookingUrl
        if (!booking.isNullOrBlank()) {
            RfButtonSecondary(
                TransitServicesChrome.tr("الحجز من موقع المشغل"),
                onClick = { openBooking(booking) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// TrainFareLine was removed with the train-fare table (20 Dec): the 1,845 prices had no source and no date, so the
// row that printed them is gone rather than left rendering nothing. No caller remains.

/**
 * Metro published tiers line, with the confirm-at-the-station caution
 * whenever the route touches line 1 or 2 (no operator document behind
 * those tiers; line 3 tiers are the documented ones).
 */
@Composable
fun MetroFareTiersLine(legLines: List<String?>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MutedText(TransitServicesChrome.tr(MetroFare.TIERS_LINE))
        if (MetroFare.needsFareCaution(legLines)) {
            MutedText(TransitServicesChrome.tr("الأجرة دي بالشرائح المنشورة — اتأكد من المحطة قبل الركوب."))
        }
    }
}

/**
 * «2س 25د» between the two published times, or null when either is missing — the card leaves the line bare rather
 * than printing a guess. A trip that lands after midnight is measured across the day, not read as negative.
 */
internal fun tripDurationAr(departAt: String?, arriveAt: String?): String? {
    val start = departAt?.let { runCatching { java.time.LocalDateTime.parse(it) }.getOrNull() } ?: return null
    val end = arriveAt?.let { runCatching { java.time.LocalDateTime.parse(it) }.getOrNull() } ?: return null
    var minutes = java.time.Duration.between(start, end).toMinutes()
    if (minutes < 0) minutes += 24 * 60
    if (minutes <= 0) return null
    val hours = minutes / 60
    val rest = minutes % 60
    // Looked up, not built (review, 22 Dec): the dictionary carries these three shapes, and the duration used to be
    // assembled here in Arabic, so an English screen printed «2س 25د» beside English labels.
    return when {
        hours > 0 && rest > 0 -> TransitServicesChrome.tr("{hours}س {rest}د", mapOf("hours" to hours, "rest" to rest))
        hours > 0 -> TransitServicesChrome.tr("{hours}س", mapOf("hours" to hours))
        else -> TransitServicesChrome.tr("{rest}د", mapOf("rest" to rest))
    }
}

/** The icon follows the vehicle type, never the company (Ahmed, 19 Dec): every coach operator is one coach icon. */
internal fun tripModeOf(operator: String): TripMode = when (operator) {
    "enr" -> TripMode.TRAIN
    eg.rafeeq.app.transit.bus.BusOperatorIds.SUPERJET,
    eg.rafeeq.app.transit.bus.BusOperatorIds.GOBUS,
    eg.rafeeq.app.transit.bus.BusOperatorIds.HIGHJET,
    eg.rafeeq.app.transit.bus.BusOperatorIds.WHITEBUS,
    eg.rafeeq.app.transit.bus.BusOperatorIds.BLUEBUS -> TripMode.COACH
    else -> TripMode.CITY_BUS
}
