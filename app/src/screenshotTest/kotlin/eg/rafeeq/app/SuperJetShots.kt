package eg.rafeeq.app

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.transit.liveseats.LiveFreshness
import eg.rafeeq.app.transit.liveseats.LiveSeatsResult
import eg.rafeeq.app.transit.liveseats.LiveTrip
import eg.rafeeq.app.transit.ui.LiveSeatsBoardCard
import eg.rafeeq.app.ui.theme.RafeeqTheme
import java.time.Instant
import org.junit.Rule
import org.junit.Test

/**
 * سوبر جيت على بطاقة المقاعد الحية — the third live operator had no shot, so the merged-trip card could not be
 * reviewed at all. The fixture is the shape the 2026-12-12 reads returned: one bus that answers from three boarding
 * stations, one sold out, one whose count is unknown because two stations disagreed.
 *
 * What the picture has to prove: the same trip appears once, the boarding stations are listed under it, zero reads
 * «نفدت المقاعد», no count reads «التوافر مش متأكد», and a stale board says how old it is instead of looking live.
 */
class SuperJetShots {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1400)
    )

    private val readAt = Instant.parse("2026-12-12T13:35:00Z")

    private fun trip(
        id: String,
        departAt: String?,
        seats: Int?,
        className: String = "Five stars",
        fare: Double = 420.0,
    ) = LiveTrip(
        id = "superjet:$id",
        operator = "superjet",
        departAt = departAt,
        arriveAt = null,
        className = className,
        fromName = "عبدالمنعم رياض",
        toName = "الغردقة",
        fareEgp = fare,
        seatsLeft = seats,
        seatsTotal = null,
        bookingUrl = "https://superjet-eg.com",
    )

    private fun board(freshness: LiveFreshness, fetchedAt: Instant = readAt) = LiveSeatsResult(
        operator = "superjet",
        freshness = freshness,
        trips = listOf(
            trip("201662", "2026-12-14T00:40:00", 41),
            trip("201602", "2026-12-14T08:15:00", 0),
            trip("201724", "2026-12-14T15:30:00", null),
        ),
        fetchedAt = fetchedAt,
        bookingUrl = "https://superjet-eg.com",
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { c() } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { c() } }
    }

    @Test
    fun liveBoard() = both("superjet_live") {
        LiveSeatsBoardCard("المقاعد الحية — سوبر جيت", board(LiveFreshness.LIVE))
    }

    @Test
    fun staleBoard() = both("superjet_stale") {
        // An hour old: the card must say so, not dress it as live.
        LiveSeatsBoardCard(
            "المقاعد الحية — سوبر جيت",
            board(LiveFreshness.STALE, fetchedAt = readAt.minusSeconds(3600)),
            now = readAt,
        )
    }
}
