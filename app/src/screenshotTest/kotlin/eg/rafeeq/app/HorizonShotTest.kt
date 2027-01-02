package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.ui.home.HomeScreen
import eg.rafeeq.app.ui.home.NextTrip
import eg.rafeeq.app.ui.home.TodayRows
import eg.rafeeq.app.ui.home.homeCards
import eg.rafeeq.app.ui.theme.RafeeqTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import eg.rafeeq.app.ui.kit.horizonCard
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.ZonedDateTime
import java.util.Date

/**
 * «الأفق» (30 Dec 2026): the redesigned home with a live day (times built around the clock the render runs at, so
 * the arc shows real progress), the «النهارده» rows, light and dark, at 411dp and 320dp.
 */
class HorizonShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 822, screenHeight = 3400, density = Density.XHIGH))

    private fun liveDay(): eg.rafeeq.app.worship.WorshipHelpers.DatedState {
        val now = ZonedDateTime.now(eg.rafeeq.app.worship.PrayerCalendar.EGYPT).withSecond(0).withNano(0)
        fun hm(minutesFromNow: Long) = now.plusMinutes(minutesFromNow).let { "%02d:%02d".format(it.hour, it.minute) }
        val key = "%04d-%02d-%02d".format(now.year, now.monthValue, now.dayOfMonth)
        return eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(
            eg.rafeeq.app.worship.PrayerDay(key, "Africa/Cairo", mapOf(
                "Fajr" to hm(-600), "Sunrise" to hm(-520), "Dhuhr" to hm(-300), "Asr" to hm(-120), "Maghrib" to hm(53), "Isha" to hm(140))),
            null, Instant.now(),
        )
    }

    private fun home(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            HomeScreen(
                homeCards(true), prayer = liveDay(), prayerPlace = "القاهرة", healthFeatures = true,
                expensesToday = "4,350 ج.م", now = Date(),
                todayRows = TodayRows(trip = NextTrip("تجديد جواز السفر"), expiring = "رخصة القيادة" to 12L),
            )
        }
    }

    private fun prayers(name: String, dark: Boolean) {
        val now = ZonedDateTime.now(eg.rafeeq.app.worship.PrayerCalendar.EGYPT).withSecond(0).withNano(0)
        fun hm(m: Long) = now.plusMinutes(m).let { "%02d:%02d".format(it.hour, it.minute) }
        val key = "%04d-%02d-%02d".format(now.year, now.monthValue, now.dayOfMonth)
        val snap = "{\"dateKey\":\"2026-12-30\",\"timezone\":\"Africa/Cairo\",\"timings\":{\"Fajr\":\"05:16\",\"Sunrise\":\"06:48\"," +
            "\"Dhuhr\":\"11:56\",\"Asr\":\"14:45\",\"Maghrib\":\"17:05\",\"Isha\":\"18:27\"}," +
            "\"hijri\":\"21-07-1448\",\"dateReadable\":\"30 ديسمبر 2026\",\"gov\":\"القاهرة\",\"method\":{\"id\":5,\"name\":\"الهيئة المصرية العامة للمساحة\"}}"
        val log = "{\"2026-12-30\":{\"Fajr\":true,\"Dhuhr\":true,\"Asr\":true}}"
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) { eg.rafeeq.app.worship.ui.PrayersScreen(
                        eg.rafeeq.app.core.AppServices(clock = { java.time.Instant.parse("2026-12-30T14:12:00Z") }, store = eg.rafeeq.app.storage.MemoryStore(mapOf(
                            eg.rafeeq.app.worship.ui.WorshipCache.SNAPSHOT_KEY to snap,
                            eg.rafeeq.app.worship.ui.WorshipCache.PRAYER_LOG_KEY to log)))) }
                }
            }
        }
    }

    @Test fun prayersLight() = prayers("hz_prayers", false)
    @Test fun prayersDark() = prayers("hz_prayers_dark", true)

    private fun ticket(name: String, dark: Boolean) {
        val trip = eg.rafeeq.app.transit.bus.BusTrip(id = "snapshot:1", operator = "gobus", className = "إيليت",
            fromName = "القاهرة - التحرير", toName = "الإسكندرية - سيدي جابر", bookable = true, fareEgp = 285.0)
        val dep = eg.rafeeq.app.transit.unified.UnifiedDeparture(
            id = "1", operatorId = "gobus", operatorNameAr = "جو باص", mode = eg.rafeeq.app.transit.unified.UnifiedMode.BUS,
            fromName = "القاهرة - التحرير", toName = "الإسكندرية - سيدي جابر",
            departure = java.time.LocalDateTime.of(2026, 12, 30, 14, 30), arrival = java.time.LocalDateTime.of(2026, 12, 30, 17, 15),
            durationMinutes = 165, fareEgp = 285.0, fareIsStartingPrice = false,
            seats = eg.rafeeq.app.transit.unified.UnifiedSeats.Count(12),
            booking = eg.rafeeq.app.transit.unified.UnifiedBooking("https://example.com", eg.rafeeq.app.transit.unified.UnifiedBooking.Kind.BOOK),
            origin = eg.rafeeq.app.transit.unified.DepartureOrigin.LIVE,
            payload = eg.rafeeq.app.transit.unified.UnifiedTripPayload.Coach(trip, "a", "b"),
            readAt = null, sourceUrl = null,
        )
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
                        eg.rafeeq.app.transit.ui.UnifiedDepartureCard(dep, commercialExpired = false)
                    }
                }
            }
        }
    }

    @Test fun ticketLight() = ticket("hz_ticket", false)
    @Test fun ticketDark() = ticket("hz_ticket_dark", true)

    private fun parts(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    eg.rafeeq.app.ui.kit.HorizonSectionTitle("مستنداتك")
                    eg.rafeeq.app.vault.ui.VaultWalletFace("جواز سفر أحمد", "جواز السفر", 2, java.time.LocalDate.now().plusDays(12).toString(), null)
                    eg.rafeeq.app.vault.ui.VaultWalletFace("رخصة القيادة", "رخصة القيادة", 2, "2028-04-01", "01/04/2028")
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth().horizonCard()) {
                        eg.rafeeq.app.ui.kit.HorizonGauge(0.5f, steps = 4, doneSteps = 2, height = 120.dp, modifier = androidx.compose.ui.Modifier.padding(24.dp)) {
                            androidx.compose.material3.Text("جهّزت 2 من 4", fontSize = eg.rafeeq.app.ui.theme.RafeeqType.heading)
                            androidx.compose.material3.Text("فاضل 2 وتروح", fontSize = eg.rafeeq.app.ui.theme.RafeeqType.label)
                        }
                    }
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        eg.rafeeq.app.ui.kit.HorizonIconTile(eg.rafeeq.app.R.drawable.rf_services_landmark, "خلّص ورقك", {}, androidx.compose.ui.Modifier.weight(1f))
                        eg.rafeeq.app.ui.kit.HorizonIconTile(eg.rafeeq.app.R.drawable.rf_account_wallet, "مصروفاتك", {}, androidx.compose.ui.Modifier.weight(1f), selected = true)
                        eg.rafeeq.app.ui.kit.HorizonIconTile(eg.rafeeq.app.R.drawable.rf_account_lock, "الخزنة", {}, androidx.compose.ui.Modifier.weight(1f))
                    }
                }
            }
        }
    }

    @Test fun partsLight() = parts("hz_parts", false)
    @Test fun partsDark() = parts("hz_parts_dark", true)

    @Test fun homeLight() = home("hz_home", false)
    @Test fun homeDark() = home("hz_home_dark", true)
}

