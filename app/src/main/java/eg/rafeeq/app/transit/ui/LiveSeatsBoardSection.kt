package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.liveseats.LiveSeatsEngine
import eg.rafeeq.app.transit.liveseats.LiveSeatsResult
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import java.time.LocalDate

/**
 * Fetches one operator board and renders [LiveSeatsBoardCard].
 * This is the caller the engines were missing: results reach the user
 * under the trip search, per operator, each failing alone.
 */
@Composable
fun LiveSeatsBoardSection(
    titleAr: String,
    engine: LiveSeatsEngine,
    operator: String,
    fromId: String,
    toId: String,
    date: LocalDate = LocalDate.now(java.time.ZoneId.of("Africa/Cairo")), // device zone abroad must not shift the travel day
    bookingUrl: String? = null,
    /** What the card says while the operator answers. A city sweep takes a few seconds, so it says what it is doing. */
    loadingAr: String? = null,
    availableOnly: Boolean = false,
) {
    // No concrete route (blank or «الكل») = no board, no request.
    if (fromId.isBlank() || toId.isBlank() || fromId == "الكل" || toId == "الكل") return
    var result by remember(operator, fromId, toId, date) {
        mutableStateOf<LiveSeatsResult?>(null)
    }
    LaunchedEffect(operator, fromId, toId, date) {
        result = engine.board(operator, fromId, toId, date)
    }
    val current = result
    if (current != null) {
        LiveSeatsBoardCard(titleAr, if (current.bookingUrl.isNullOrBlank()) current.copy(bookingUrl = bookingUrl) else current, availableOnly = availableOnly)
    } else {
        // While the operator answers, the board and its booking link are
        // already on screen — a slow or hanging source never hides the way
        // to book.
        val openBooking = rememberBookingAction(LocalUriHandler.current)
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText(titleAr, size = 14)
                MutedText(loadingAr ?: TransitServicesChrome.tr("جارٍ قراءة المقاعد…"))
                if (!bookingUrl.isNullOrBlank()) {
                    RfButtonSecondary(TransitServicesChrome.tr("الحجز من موقع المشغل"), onClick = { openBooking(bookingUrl) })
                }
            }
        }
    }
}
