package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.MetroFare
import eg.rafeeq.app.transit.liveseats.LiveFreshness
import eg.rafeeq.app.transit.liveseats.LiveSeatsResult
import eg.rafeeq.app.transit.liveseats.LiveTrip
import eg.rafeeq.app.transit.liveseats.SeatsState
import eg.rafeeq.app.transit.trainfares.TrainFareLookup
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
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
            Toast.makeText(context, "مش قادر أفتح الحجز. اتأكد إن فيه متصفح متاح.", Toast.LENGTH_LONG).show()
        }
    }
}

internal fun boardSeatsLine(trip: LiveTrip, freshness: LiveFreshness): String =
    if (freshness == LiveFreshness.LIVE) seatsLineAr(trip)
    else "المقاعد غير مؤكدة — اتأكد وقت الحجز"

/** Arabic seats line for one live trip; Western digits. */
fun seatsLineAr(trip: LiveTrip): String = when (trip.seatsState) {
    SeatsState.SOLD_OUT -> "نفدت المقاعد"
    SeatsState.UNCERTAIN -> "المقاعد غير مؤكدة — اتأكد وقت الحجز"
    SeatsState.KNOWN -> "متبقي ${trip.seatsLeft} مقعد"
}

/** Departure clock "HH:mm" from an ISO wall-clock string, or null. */
fun departClockAr(departAt: String?): String? {
    val t = departAt?.substringAfter('T', "")?.take(5) ?: return null
    return t.takeIf { it.length == 5 && it[2] == ':' && it.all { c -> c.isDigit() || c == ':' } }
}

/**
 * One operator's live board (trains / SuperJet): trips with seats,
 * stale age label, and the booking link always present. An empty live
 * answer says so plainly — it never claims the route does not run
 * (asymmetric station pairs, past dates).
 */
@Composable
fun LiveSeatsBoardCard(
    titleAr: String,
    result: LiveSeatsResult,
    now: Instant = Instant.now(),
) {
    val openBooking = rememberBookingAction(LocalUriHandler.current)
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MutedText(titleAr, size = 14)
            result.staleLabelAr(now)?.let { MutedText(it) }
            when {
                result.freshness == LiveFreshness.UNAVAILABLE ->
                    MutedText("المقاعد الحية مش متاحة دلوقتي — الحجز من موقع المشغل.")
                result.trips.isEmpty() ->
                    MutedText("مفيش رحلات راجعة للخط والتاريخ ده. جرّب محطة تانية أو تاريخ تاني.")
                else -> result.trips.forEach { trip ->
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        val clock = departClockAr(trip.departAt)
                        MutedText(
                            listOfNotNull(clock, trip.className).joinToString(" · ")
                                .ifEmpty { trip.fromName },
                            size = 13,
                        )
                        MutedText(boardSeatsLine(trip, result.freshness), size = 13)
                    }
                }
            }
            val booking = result.bookingUrl
            if (!booking.isNullOrBlank()) {
                RfButtonSecondary("الحجز من موقع المشغل", onClick = { openBooking(booking) })
            }
        }
    }
}

/**
 * Verified train fare beside its data date; a reversed-direction fare
 * carries «أجرة الاتجاه العكسي» beside the price itself. A null
 * lookup renders nothing — no row, no price, never computed.
 */
@Composable
fun TrainFareLine(lookup: TrainFareLookup?) {
    if (lookup == null) return
    MutedText(lookup.labelAr(), size = 13)
}

/**
 * Metro published tiers line, with the confirm-at-the-station caution
 * whenever the route touches line 1 or 2 (no operator document behind
 * those tiers; line 3 tiers are the documented ones).
 */
@Composable
fun MetroFareTiersLine(legLines: List<String?>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MutedText(MetroFare.TIERS_LINE)
        if (MetroFare.needsFareCaution(legLines)) {
            MutedText("الأجرة دي بالشرائح المنشورة — اتأكد من المحطة قبل الركوب.")
        }
    }
}
